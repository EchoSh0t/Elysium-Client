/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package net.runelite.launcher.elysium;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Rewrites the official RuneLite client so it can talk to an Elysium server,
 * and so that it says Elysium rather than RuneLite.
 *
 * <p>Three things stand between the stock client and a private server:
 *
 * <ol>
 * <li>The login RSA modulus is a constant inside one obfuscated class, so it has to
 * be swapped for the server's. The constant is found by content, not by class name,
 * because the name changes with every game revision.
 * <li>The game refuses to initialise when the jav_config's codebase host is not a
 * Jagex one ({@code invalidhost}). The check lives in one obfuscated class and is
 * reached from a handful of entry points, so every call to it is neutralised.
 * <li>RuneLite refuses to fetch a jav_config whose host is not a Jagex one
 * ({@code invalid jav_config host}). The check is a throw inside
 * {@code ClientLoader.downloadConfig()}, so it is removed.
 * </ol>
 *
 * <p>On top of that the client is branded: its artwork is replaced, the names it
 * shows a player are rewritten, the links that point at RuneLite are taken out,
 * and its Discord is turned off.
 *
 * <p>Every rewrite keeps the class files structurally valid: the modulus is an
 * equal-length byte swap, the guard call is swapped for a sequence with the same
 * stack effect, and the RuneLite edit only drops instructions that no branch
 * targets. None of them changes a stack map frame or a maximum stack depth.
 */
public final class ClientPatcher
{
	private static final Pattern HEX_256 = Pattern.compile("[0-9a-f]{256}");

	private static final String CLIENT_LOADER = "net/runelite/client/rs/ClientLoader.class";
	private static final String CLIENT_PROPERTIES = "net/runelite/client/runelite.properties";
	private static final String INFO_PANEL = "net/runelite/client/plugins/info/InfoPanel.class";
	private static final String CONFIG_PANEL = "net/runelite/client/plugins/config/TopLevelConfigPanel.class";
	private static final String ACCOUNT_PLUGIN = "net/runelite/client/plugins/account/AccountPlugin.class";
	private static final String PLUGIN_DESCRIPTOR = "Lnet/runelite/client/plugins/PluginDescriptor;";
	private static final String JAVEX_HOSTS = ".jagex.com";
	private static final String RUNESCAPE_HOSTS = ".runescape.com";
	private static final String INVALID_HOST = "invalidhost";
	private static final String RUNELITE_DIR = ".runelite";
	private static final String ELYSIUM_DIR = ".elysium";

	// The artwork the client draws its window and its splash with.
	private static final String CLIENT_ICON_16 = "net/runelite/client/ui/runelite_16.png";
	private static final String CLIENT_ICON_128 = "net/runelite/client/ui/runelite_128.png";
	private static final String CLIENT_SPLASH = "net/runelite/client/ui/runelite_splash.png";

	/**
	 * The names a player reads in the client, and what they become.
	 *
	 * <p>Only these exact strings are rewritten. The client also holds the name
	 * RuneLite in places that are not text, such as the name of its own package
	 * and the keys of its settings, and those are left alone.
	 */
	private static final Map<String, String> NAMES = new LinkedHashMap<>();

	static
	{
		NAMES.put("RuneLite Launcher", "Elysium");
		NAMES.put("Fatal error starting RuneLite", "Fatal error starting Elysium");
		NAMES.put("There was a fatal error starting RuneLite", "There was a fatal error starting Elysium");
		NAMES.put("RuneLite encountered a fatal error while \001.",
			"Elysium encountered a fatal error while \001.");
		NAMES.put("RuneLite is unable to connect to a required server while \001. Please check your internet connection",
			"Elysium is unable to connect to a required server while \001. Please check your internet connection");
		NAMES.put("RuneLite is unable to resolve the address of a required server while \001."
			+ " Your DNS resolver may be misconfigured, pointing to an inaccurate resolver,"
			+ " or your internet connection may be down. ",
			"Elysium is unable to resolve the address of a required server while \001."
			+ " Your DNS resolver may be misconfigured, pointing to an inaccurate resolver,"
			+ " or your internet connection may be down. ");
		NAMES.put("RuneLite was unable to verify the security of its connection to the internet while \001."
			+ " You may have a misbehaving antivirus, internet service provider, a proxy,"
			+ " or an incomplete java installation.",
			"Elysium was unable to verify the security of its connection to the internet while \001."
			+ " You may have a misbehaving antivirus, internet service provider, a proxy,"
			+ " or an incomplete java installation.");
		NAMES.put("RuneLite has encountered an unexpected error during startup.",
			"Elysium has encountered an unexpected error during startup.");
		NAMES.put("Get help on Discord", "Get help on our website");
		NAMES.put("RuneLite Shutdown", "Elysium");
		NAMES.put("RuneLite version: ", "Client version: ");
		NAMES.put("RuneLite client settings", "Elysium client settings");
		NAMES.put("RuneLite configuration", "Elysium configuration");
		NAMES.put("RuneLite properties", "Elysium properties");
		NAMES.put("RuneLite Setup", "Elysium Setup");
		NAMES.put("Use RuneLite's custom window title and borders.",
			"Use Elysium's custom window title and borders.");
		NAMES.put("RuneLite Color Picker - \001", "Elysium Color Picker - \001");
		NAMES.put("RuneLite Inventory Inspector", "Elysium Inventory Inspector");
		NAMES.put("RuneLite Script Inspector", "Elysium Script Inspector");
		NAMES.put("RuneLite Shell", "Elysium Shell");
		NAMES.put("RuneLite Var Inspector", "Elysium Var Inspector");
		NAMES.put("RuneLite Widget Inspector", "Elysium Widget Inspector");
		NAMES.put("Sign in to RuneLite", "Sign in to Elysium");
		NAMES.put("Sign out of RuneLite", "Sign out of Elysium");
		NAMES.put("Are you sure you want to sign out of RuneLite?",
			"Are you sure you want to sign out of Elysium?");
		NAMES.put("Sync RuneLite config settings with your Google account",
			"Sync Elysium config settings with your Google account");
		NAMES.put("RuneLite and plugins", "Elysium and plugins");
		NAMES.put("help support RuneLite", "help support Elysium");
		NAMES.put("<html>Plugin Hub plugins are provided by third parties not affiliated with RuneLite."
			+ " <u>Click here to learn more.</u></html>",
			"<html>Plugin Hub plugins are provided by third parties not affiliated with Elysium."
			+ " <u>Click here to learn more.</u></html>");
		NAMES.put("Overrides the overlay so it doesn't conflict with other RuneLite plugins.",
			"Overrides the overlay so it doesn't conflict with other Elysium plugins.");
		NAMES.put("<html>Notification settings can be customized for each type of notification."
			+ " Notifications without custom settings use the default settings found in the"
			+ " 'RuneLite' configuration under 'Notification Settings'.</html>",
			"<html>Notification settings can be customized for each type of notification."
			+ " Notifications without custom settings use the default settings found in the"
			+ " 'Elysium' configuration under 'Notification Settings'.</html>");
		NAMES.put("RuneLite is unable to connect to the RuneScape update server. RuneScape might"
			+ " be offline for an update, check the game status page. If the game is online, then"
			+ " either a firewall is blocking RuneLite, or you don't have internet access.",
			"Elysium is unable to connect to the RuneScape update server. RuneScape might"
			+ " be offline for an update, check the game status page. If the game is online, then"
			+ " either a firewall is blocking Elysium, or you don't have internet access.");
		NAMES.put("OldSchool RuneScape has crashed. Crashes are most commonly caused by plugin hub"
			+ " plugins, but can also be caused by RuneLite or Jagex client bugs. If you receive this"
			+ " message commonly, try playing in safe mode to eliminate the potential of plugins"
			+ " causing the crash. The client log file will contain additional information about the crash.",
			"OldSchool RuneScape has crashed. Crashes are most commonly caused by plugin hub"
			+ " plugins, but can also be caused by Elysium or Jagex client bugs. If you receive this"
			+ " message commonly, try playing in safe mode to eliminate the potential of plugins"
			+ " causing the crash. The client log file will contain additional information about the crash.");
		NAMES.put("RuneLite\u00a0{} (launcher version {}) starting up, args: {}",
			"Elysium\u00a0{} (launcher version {}) starting up, args: {}");
	}

	/**
	 * The links the client hard codes, and the page of the site each one becomes.
	 *
	 * <p>These are the links that are written into the client rather than read
	 * from its settings, so they cannot be changed through the settings file.
	 */
	private static final Map<String, String> LINKS = new LinkedHashMap<>();

	static
	{
		LINKS.put("https://secure.runescape.com/m=news/game-status-information-centre?oldschool=1",
			"/status");
	}

	private static final byte[] MANIFEST = (
		"Manifest-Version: 1.0\r\n"
			+ "Created-By: Elysium\r\n"
			+ "\r\n"
	).getBytes(StandardCharsets.UTF_8);

	private ClientPatcher()
	{
	}

	/**
	 * Patches the obfuscated game client: the RSA modulus and the codebase host guard.
	 */
	public static Path patchInjectedClient(Path input, Path output, String modulus) throws IOException
	{
		if (modulus == null || modulus.length() != 256)
		{
			throw new IOException("The modulus must be 256 hex chars, got "
				+ (modulus == null ? 0 : modulus.length()));
		}

		Map<String, byte[]> entries = read(input);
		replaceModulus(entries, modulus);
		neutralizeCodebaseHostGuard(entries);
		write(entries, output);
		return output;
	}

	/**
	 * Patches the RuneLite client: the jav_config host policy, the branding and the
	 * state directory.
	 */
	public static Path patchRuneLiteClient(Path input, Path output, String title, String javConfigUrl,
		String site)
		throws IOException
	{
		Map<String, byte[]> entries = read(input);
		removeJavConfigHostPolicy(entries);
		rewriteProperties(entries, title, javConfigUrl, site);
		isolateStateDirectory(entries);
		brandClient(entries, site);
		write(entries, output);
		return output;
	}

	private static Map<String, byte[]> read(Path jar) throws IOException
	{
		Map<String, byte[]> entries = new LinkedHashMap<>();
		try (ZipFile zip = new ZipFile(jar.toFile()))
		{
			Enumeration<? extends ZipEntry> enumeration = zip.entries();
			while (enumeration.hasMoreElements())
			{
				ZipEntry entry = enumeration.nextElement();
				if (entry.isDirectory())
				{
					continue;
				}
				try (InputStream in = zip.getInputStream(entry))
				{
					entries.put(entry.getName(), readAll(in));
				}
			}
		}
		return entries;
	}

	private static void write(Map<String, byte[]> entries, Path output) throws IOException
	{
		Files.createDirectories(output.getParent());
		try (OutputStream fileOut = Files.newOutputStream(output);
			ZipOutputStream zip = new ZipOutputStream(fileOut))
		{
			for (Map.Entry<String, byte[]> entry : entries.entrySet())
			{
				if (isSignatureFile(entry.getKey()))
				{
					continue;
				}
				ZipEntry zipEntry = new ZipEntry(entry.getKey());
				zipEntry.setTime(0L);
				zip.putNextEntry(zipEntry);
				if ("META-INF/MANIFEST.MF".equals(entry.getKey()))
				{
					zip.write(MANIFEST);
				}
				else
				{
					zip.write(entry.getValue());
				}
				zip.closeEntry();
			}
		}
	}

	private static boolean isSignatureFile(String name)
	{
		String upper = name.toUpperCase();
		if (!upper.startsWith("META-INF/"))
		{
			return false;
		}
		return upper.endsWith(".SF") || upper.endsWith(".DSA") || upper.endsWith(".RSA")
			|| upper.startsWith("META-INF/SIG-");
	}

	/**
	 * Swaps the login RSA modulus for the server's.
	 *
	 * <p>The modulus is a 256 character lowercase hex string literal. It is found by
	 * scanning the raw class bytes, which finds exactly one match, and replaced in
	 * place - the replacement has the same length, so the class file stays valid.
	 */
	private static void replaceModulus(Map<String, byte[]> entries, String modulus) throws IOException
	{
		List<String> hits = new ArrayList<>();
		for (Map.Entry<String, byte[]> entry : entries.entrySet())
		{
			if (!entry.getKey().endsWith(".class"))
			{
				continue;
			}
			Matcher matcher = HEX_256.matcher(new String(entry.getValue(), StandardCharsets.ISO_8859_1));
			if (matcher.find())
			{
				hits.add(entry.getKey());
			}
		}
		if (hits.size() != 1)
		{
			throw new IOException("Expected exactly one 256 character hex constant in the client,"
				+ " found " + hits.size() + ": " + hits);
		}

		String target = hits.get(0);
		byte[] data = entries.get(target);
		Matcher matcher = HEX_256.matcher(new String(data, StandardCharsets.ISO_8859_1));
		if (!matcher.find())
		{
			throw new IOException("The modulus constant disappeared from " + target);
		}
		int offset = matcher.start();
		byte[] replacement = modulus.getBytes(StandardCharsets.US_ASCII);
		System.arraycopy(replacement, 0, data, offset, replacement.length);
	}

	/**
	 * Neutralises the game's codebase host guard.
	 *
	 * <p>{@code ud.ahv(int)} checks the jav_config's codebase host against a Jagex
	 * allowlist and reports {@code invalidhost} for anything else, so a server on
	 * its own domain would never start. The guard is reached from a few entry
	 * points, so every call to it is rewritten.
	 *
	 * <p>A call is rewritten into a sequence with the same stack effect that always
	 * yields "the host is allowed": the arguments and the receiver are popped and
	 * {@code true} is pushed in their place. Nothing else moves, so the stack map
	 * frames and the maximum stack depth of the method stay exactly as they were.
	 *
	 * <p>The guard is found by content rather than by name: the class that mentions
	 * the {@code invalidhost} error is the one that enforces the policy, and the
	 * methods in it that mention the error are the guards.
	 */
	private static void neutralizeCodebaseHostGuard(Map<String, byte[]> entries) throws IOException
	{
		Map<String, ClassNode> classes = new LinkedHashMap<>();
		Map<String, String> parents = new LinkedHashMap<>();
		for (Map.Entry<String, byte[]> entry : entries.entrySet())
		{
			if (!entry.getKey().endsWith(".class"))
			{
				continue;
			}
			ClassNode node = new ClassNode();
			new ClassReader(entry.getValue()).accept(node, 0);
			classes.put(entry.getKey(), node);
			parents.put(node.name, node.superName);
		}

		String guardClass = null;
		for (ClassNode node : classes.values())
		{
			for (MethodNode method : node.methods)
			{
				if (referencesConstant(method, INVALID_HOST))
				{
					guardClass = node.name;
					break;
				}
			}
			if (guardClass != null)
			{
				break;
			}
		}
		if (guardClass == null)
		{
			throw new IOException("Could not find the game's " + INVALID_HOST + " host policy");
		}

		List<String> guards = new ArrayList<>();
		for (ClassNode node : classes.values())
		{
			if (!guardClass.equals(node.name))
			{
				continue;
			}
			for (MethodNode method : node.methods)
			{
				if (!"Z".equals(returnType(method.desc)) || !referencesConstant(method, INVALID_HOST))
				{
					continue;
				}
				guards.add(method.name + method.desc);
			}
		}
		if (guards.isEmpty())
		{
			throw new IOException("The " + INVALID_HOST + " host policy in " + guardClass
				+ " has no guard methods");
		}

		int patched = 0;
		for (Map.Entry<String, ClassNode> entry : classes.entrySet())
		{
			ClassNode node = entry.getValue();
			boolean changed = false;
			for (MethodNode method : node.methods)
			{
				for (AbstractInsnNode insn : method.instructions)
				{
					if (!(insn instanceof MethodInsnNode))
					{
						continue;
					}
					MethodInsnNode call = (MethodInsnNode) insn;
					if (!guards.contains(call.name + call.desc))
					{
						continue;
					}
					if (!isSubclassOf(parents, call.owner, guardClass))
					{
						continue;
					}
					replaceWithAlwaysTrue(method.instructions, call);
					changed = true;
					patched++;
				}
			}
			if (changed)
			{
				entries.put(entry.getKey(), write(node));
			}
		}
		if (patched == 0)
		{
			throw new IOException("The " + INVALID_HOST + " host policy in " + guardClass
				+ " is never called, so the client shape changed");
		}
	}

	/**
	 * Replaces a call with a sequence that pops its arguments and pushes
	 * {@code true}, so the call's boolean result is always true.
	 *
	 * <p>The arguments are popped in reverse order because the last one is on top
	 * of the stack, and the receiver is popped last of all.
	 */
	private static void replaceWithAlwaysTrue(InsnList insns, MethodInsnNode call)
	{
		Type[] arguments = Type.getArgumentTypes(call.desc);
		InsnList replacement = new InsnList();
		for (int i = arguments.length - 1; i >= 0; i--)
		{
			replacement.add(new InsnNode(arguments[i].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
		}
		if (call.getOpcode() != Opcodes.INVOKESTATIC)
		{
			replacement.add(new InsnNode(Opcodes.POP));
		}
		replacement.add(new InsnNode(Opcodes.ICONST_1));
		insns.insertBefore(call, replacement);
		insns.remove(call);
	}

	private static boolean referencesConstant(MethodNode method, String constant)
	{
		for (AbstractInsnNode insn : method.instructions)
		{
			if (insn instanceof LdcInsnNode && constant.equals(((LdcInsnNode) insn).cst))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean isSubclassOf(Map<String, String> parents, String owner, String ancestor)
	{
		String current = owner;
		for (int depth = 0; current != null && depth < 64; depth++)
		{
			if (ancestor.equals(current))
			{
				return true;
			}
			current = parents.get(current);
		}
		return false;
	}

	private static String returnType(String descriptor)
	{
		return descriptor.substring(descriptor.indexOf(')') + 1);
	}

	/**
	 * Removes RuneLite's jav_config host policy.
	 *
	 * <p>{@code ClientLoader.downloadConfig()} rejects any jav_config whose host does
	 * not end with a Jagex domain. The exception it builds and throws is dropped, so
	 * the host checks fall through to the code that follows them.
	 */
	private static void removeJavConfigHostPolicy(Map<String, byte[]> entries) throws IOException
	{
		byte[] data = entries.get(CLIENT_LOADER);
		if (data == null)
		{
			throw new IOException("Missing " + CLIENT_LOADER + " in the RuneLite client");
		}

		ClassNode node = new ClassNode();
		new ClassReader(data).accept(node, 0);

		for (MethodNode method : node.methods)
		{
			if (!"downloadConfig".equals(method.name))
			{
				continue;
			}
			if (!referencesConstant(method, JAVEX_HOSTS) && !referencesConstant(method, RUNESCAPE_HOSTS))
			{
				continue;
			}

			AbstractInsnNode throwInsn = null;
			for (AbstractInsnNode insn : method.instructions)
			{
				if (insn instanceof InsnNode && ((InsnNode) insn).getOpcode() == Opcodes.ATHROW)
				{
					throwInsn = insn;
					break;
				}
			}
			if (throwInsn == null)
			{
				continue;
			}

			AbstractInsnNode newInsn = null;
			for (AbstractInsnNode insn = throwInsn.getPrevious(); insn != null; insn = insn.getPrevious())
			{
				if (insn instanceof TypeInsnNode && ((TypeInsnNode) insn).getOpcode() == Opcodes.NEW
					&& "java/lang/IllegalArgumentException".equals(((TypeInsnNode) insn).desc))
				{
					newInsn = insn;
					break;
				}
			}
			if (newInsn == null)
			{
				continue;
			}

			AbstractInsnNode current = newInsn;
			while (current != null)
			{
				AbstractInsnNode next = current.getNext();
				method.instructions.remove(current);
				if (current == throwInsn)
				{
					break;
				}
				current = next;
			}

			entries.put(CLIENT_LOADER, write(node));
			return;
		}
		throw new IOException("The jav_config host policy in " + CLIENT_LOADER + " was not found");
	}

	private static byte[] write(ClassNode node)
	{
		ClassWriter writer = new ClassWriter(0);
		node.accept(writer);
		return writer.toByteArray();
	}

	/**
	 * Writes a class whose instructions were removed.
	 *
	 * <p>Removing instructions can lower the stack a method needs, so the sizes
	 * are worked out again rather than left at the old ones. The stack map
	 * frames are left alone, which is safe because the removed instructions
	 * leave the stack exactly as they found it.
	 */
	private static byte[] writeResized(ClassNode node)
	{
		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	/**
	 * Points the client at the Elysium jav_config and renames its window.
	 */
	static void rewriteProperties(Map<String, byte[]> entries, String title, String javConfigUrl,
		String site)
		throws IOException
	{
		byte[] data = entries.get(CLIENT_PROPERTIES);
		if (data == null)
		{
			throw new IOException("Missing " + CLIENT_PROPERTIES + " in the RuneLite client");
		}

		Map<String, String> values = new LinkedHashMap<>();
		values.put("runelite.title", title);
		values.put("runelite.jav_config", javConfigUrl);
		values.put("runelite.jav_config_backup", javConfigUrl);
		// The client would otherwise put RuneLite's Discord application on screen
		// while a player is in the game, and would send them to RuneLite's
		// Discord, Patreon, GitHub and wiki. Elysium has none of those, so the
		// Discord is off and every link points at a page of the site.
		values.put("runelite.discord.enable", "false");
		values.put("runelite.discord.invite", site);
		values.put("runelite.github.link", site + "/play");
		values.put("runelite.patreon.link", site + "/store");
		values.put("runelite.wiki.link", site + "/changelog");
		values.put("runelite.wiki.troubleshooting.link", site + "/play");
		values.put("runelite.wiki.building.link", site);
		values.put("runelite.osrstwitter.link", site + "/news");
		values.put("runelite.oauth.redirect", site);
		values.put("runelite.pluginhub.url", site);

		String text = new String(data, StandardCharsets.ISO_8859_1);
		StringBuilder out = new StringBuilder();
		for (String line : text.split("\n", -1))
		{
			int equals = line.indexOf('=');
			if (equals < 0)
			{
				out.append(line).append('\n');
				continue;
			}
			String key = line.substring(0, equals);
			String value = values.get(key);
			if (value == null)
			{
				out.append(line).append('\n');
			}
			else
			{
				out.append(key).append('=').append(value).append('\n');
			}
		}
		entries.put(CLIENT_PROPERTIES, out.toString().getBytes(StandardCharsets.ISO_8859_1));
	}

	/**
	 * Brands the client: its artwork, the names it shows and the links it offers.
	 */
	static void brandClient(Map<String, byte[]> entries, String site) throws IOException
	{
		replaceArtwork(entries);
		rewriteNames(entries);
		rewriteLinks(entries, site);
		removeAboutLinks(entries);
		removePluginHubTab(entries);
		disableAccountPlugin(entries);
	}

	/**
	 * Points the links the client hard codes at the Elysium site.
	 */
	private static void rewriteLinks(Map<String, byte[]> entries, String site)
	{
		for (Map.Entry<String, byte[]> entry : entries.entrySet())
		{
			if (!entry.getKey().endsWith(".class"))
			{
				continue;
			}
			ClassNode node = new ClassNode();
			new ClassReader(entry.getValue()).accept(node, 0);
			boolean changed = false;
			for (MethodNode method : node.methods)
			{
				for (AbstractInsnNode insn : method.instructions)
				{
					if (!(insn instanceof LdcInsnNode))
					{
						continue;
					}
					String page = LINKS.get(((LdcInsnNode) insn).cst);
					if (page == null)
					{
						continue;
					}
					((LdcInsnNode) insn).cst = site + page;
					changed = true;
				}
			}
			if (changed)
			{
				entries.put(entry.getKey(), write(node));
			}
		}
	}

	/**
	 * Puts the Elysium artwork where the client draws its icon and its splash.
	 *
	 * <p>The client asks for a 16 pixel icon for its toolbelt, a 128 pixel one for
	 * its window and a 200 pixel one for its splash, and the launcher holds all
	 * three at that size.
	 */
	private static void replaceArtwork(Map<String, byte[]> entries) throws IOException
	{
		replaceResource(entries, CLIENT_ICON_16, "elysium_16.png");
		replaceResource(entries, CLIENT_ICON_128, "elysium_128.png");
		replaceResource(entries, CLIENT_SPLASH, "elysium_splash.png");
	}

	private static void replaceResource(Map<String, byte[]> entries, String target, String artwork)
		throws IOException
	{
		if (!entries.containsKey(target))
		{
			// The client moved the file, so there is nothing to brand. The game
			// still runs, it just keeps the old picture.
			return;
		}
		entries.put(target, launcherResource(artwork));
	}

	private static byte[] launcherResource(String name) throws IOException
	{
		try (InputStream in = ClientPatcher.class.getResourceAsStream("/net/runelite/launcher/" + name))
		{
			if (in == null)
			{
				throw new IOException("The launcher is missing " + name);
			}
			return readAll(in);
		}
	}

	/**
	 * Rewrites the names a player reads.
	 *
	 * <p>Only the strings on the list are rewritten, so the identifiers inside the
	 * client, such as the name of its own package or the keys of its settings,
	 * are left exactly as they were.
	 */
	private static void rewriteNames(Map<String, byte[]> entries)
	{
		for (Map.Entry<String, byte[]> entry : entries.entrySet())
		{
			if (!entry.getKey().endsWith(".class"))
			{
				continue;
			}
			ClassNode node = new ClassNode();
			new ClassReader(entry.getValue()).accept(node, 0);
			boolean changed = false;
			for (MethodNode method : node.methods)
			{
				for (AbstractInsnNode insn : method.instructions)
				{
					if (insn instanceof LdcInsnNode)
					{
						String replacement = NAMES.get(((LdcInsnNode) insn).cst);
						if (replacement != null)
						{
							((LdcInsnNode) insn).cst = replacement;
							changed = true;
						}
					}
					else if (insn instanceof InvokeDynamicInsnNode)
					{
						// A text that is put together at runtime is held in the
						// recipe of the call that puts it together.
						changed |= rewriteRecipe((InvokeDynamicInsnNode) insn);
					}
				}
			}
			if (rewriteAnnotations(node))
			{
				changed = true;
			}
			if (changed)
			{
				entries.put(entry.getKey(), write(node));
			}
		}
	}

	/**
	 * Rewrites the recipe of a call that puts a text together at runtime.
	 *
	 * <p>The recipe holds the text and the places where the parts of it go, so
	 * it is rewritten as it stands.
	 */
	private static boolean rewriteRecipe(InvokeDynamicInsnNode insn)
	{
		Object[] arguments = insn.bsmArgs;
		if (arguments == null)
		{
			return false;
		}
		boolean changed = false;
		for (int i = 0; i < arguments.length; i++)
		{
			if (!(arguments[i] instanceof String))
			{
				continue;
			}
			String replacement = NAMES.get(arguments[i]);
			if (replacement != null)
			{
				arguments[i] = replacement;
				changed = true;
			}
		}
		return changed;
	}

	/**
	 * Rewrites the names held in annotations.
	 *
	 * <p>A plugin describes itself in an annotation, and a setting describes
	 * itself in one, and both are shown to a player, so they have to be branded
	 * as well.
	 */
	private static boolean rewriteAnnotations(ClassNode node)
	{
		boolean changed = false;
		if (node.visibleAnnotations != null)
		{
			for (AnnotationNode annotation : node.visibleAnnotations)
			{
				changed |= rewriteAnnotation(annotation);
			}
		}
		if (node.invisibleAnnotations != null)
		{
			for (AnnotationNode annotation : node.invisibleAnnotations)
			{
				changed |= rewriteAnnotation(annotation);
			}
		}
		for (FieldNode field : node.fields)
		{
			changed |= rewriteAnnotations(field.visibleAnnotations, field.invisibleAnnotations);
		}
		for (MethodNode method : node.methods)
		{
			changed |= rewriteAnnotations(method.visibleAnnotations, method.invisibleAnnotations);
		}
		return changed;
	}

	private static boolean rewriteAnnotations(List<AnnotationNode> visible, List<AnnotationNode> invisible)
	{
		boolean changed = false;
		if (visible != null)
		{
			for (AnnotationNode annotation : visible)
			{
				changed |= rewriteAnnotation(annotation);
			}
		}
		if (invisible != null)
		{
			for (AnnotationNode annotation : invisible)
			{
				changed |= rewriteAnnotation(annotation);
			}
		}
		return changed;
	}

	private static boolean rewriteAnnotation(AnnotationNode annotation)
	{
		if (annotation.values == null)
		{
			return false;
		}
		boolean changed = false;
		for (int i = 0; i + 1 < annotation.values.size(); i += 2)
		{
			Object value = annotation.values.get(i + 1);
			if (value instanceof String)
			{
				String replacement = NAMES.get(value);
				if (replacement != null)
				{
					annotation.values.set(i + 1, replacement);
					changed = true;
				}
			}
			else if (value instanceof List)
			{
				@SuppressWarnings("unchecked")
				List<Object> members = (List<Object>) value;
				for (int j = 0; j < members.size(); j++)
				{
					Object member = members.get(j);
					if (!(member instanceof String))
					{
						continue;
					}
					String replacement = NAMES.get(member);
					if (replacement != null)
					{
						members.set(j, replacement);
						changed = true;
					}
				}
			}
		}
		return changed;
	}

	/**
	 * Takes the RuneLite links out of the About panel.
	 *
	 * <p>The panel offers a GitHub, a Discord, a Patreon and a wiki, and every one
	 * of them belongs to RuneLite. Elysium has none of them, so the panel that
	 * holds them is never put on screen and the panel keeps only the version and
	 * the sign in state.
	 *
	 * <p>The panel is added by one call, and that call is removed. It leaves
	 * nothing on the stack, so the class stays valid, and the method it is in has
	 * no branches, so nothing can jump into the middle of what is removed.
	 */
	private static void removeAboutLinks(Map<String, byte[]> entries) throws IOException
	{
		byte[] data = entries.get(INFO_PANEL);
		if (data == null)
		{
			throw new IOException("Missing " + INFO_PANEL + " in the RuneLite client");
		}
		ClassNode node = new ClassNode();
		new ClassReader(data).accept(node, 0);

		int removed = 0;
		for (MethodNode method : node.methods)
		{
			if (!"init".equals(method.name))
			{
				continue;
			}
			AbstractInsnNode insn = method.instructions.getFirst();
			while (insn != null)
			{
				AbstractInsnNode next = insn.getNext();
				if (isCall(insn, "add", "(Ljava/awt/Component;Ljava/lang/Object;)"))
				{
					List<AbstractInsnNode> block = aboutLinkBlock(insn);
					if (block != null)
					{
						for (AbstractInsnNode instruction : block)
						{
							method.instructions.remove(instruction);
						}
						removed++;
					}
				}
				insn = next;
			}
		}
		if (removed == 0)
		{
			throw new IOException("The RuneLite links in " + INFO_PANEL + " were not found");
		}
		entries.put(INFO_PANEL, writeResized(node));
	}

	/**
	 * Matches the instructions that put the About panel's link panel on screen:
	 * load this, load this again, take the panel, name the side, and add it.
	 *
	 * <p>Returns null when the instructions around the call are not that.
	 */
	private static List<AbstractInsnNode> aboutLinkBlock(AbstractInsnNode call)
	{
		AbstractInsnNode side = call.getPrevious();
		AbstractInsnNode field = side == null ? null : side.getPrevious();
		AbstractInsnNode panel = field == null ? null : field.getPrevious();
		AbstractInsnNode self = panel == null ? null : panel.getPrevious();
		if (!isString(side) || !isField(field, "actionsContainer")
			|| !isLoad(panel) || !isLoad(self))
		{
			return null;
		}
		List<AbstractInsnNode> block = new ArrayList<>();
		block.add(self);
		block.add(panel);
		block.add(field);
		block.add(side);
		block.add(call);
		return block;
	}

	/**
	 * Takes the Plugin Hub tab out of the client's settings.
	 *
	 * <p>The tab lists the plugins the RuneLite community publishes and offers
	 * them for download. None of them are meant for an Elysium client, so the
	 * tab is never added.
	 *
	 * <p>The call that adds it is removed together with the instruction that
	 * throws its result away, so nothing is left on the stack.
	 */
	private static void removePluginHubTab(Map<String, byte[]> entries) throws IOException
	{
		byte[] data = entries.get(CONFIG_PANEL);
		if (data == null)
		{
			throw new IOException("Missing " + CONFIG_PANEL + " in the RuneLite client");
		}
		ClassNode node = new ClassNode();
		new ClassReader(data).accept(node, 0);

		int removed = 0;
		for (MethodNode method : node.methods)
		{
			if (!"<init>".equals(method.name))
			{
				continue;
			}
			AbstractInsnNode insn = method.instructions.getFirst();
			while (insn != null)
			{
				AbstractInsnNode next = insn.getNext();
				if (isCall(insn, "addTab", "(Ljavax/inject/Provider;Ljava/lang/String;Ljava/lang/String;)"))
				{
					List<AbstractInsnNode> block = pluginHubBlock(insn);
					if (block != null)
					{
						for (AbstractInsnNode instruction : block)
						{
							method.instructions.remove(instruction);
						}
						removed++;
					}
				}
				insn = next;
			}
		}
		if (removed == 0)
		{
			throw new IOException("The Plugin Hub tab in " + CONFIG_PANEL + " was not found");
		}
		entries.put(CONFIG_PANEL, writeResized(node));
	}

	/**
	 * Matches the instructions that add the Plugin Hub tab: load this, load the
	 * provider, name the icon, name the tab, add it, and throw the result away.
	 *
	 * <p>Returns null when the instructions around the call are not that.
	 */
	private static List<AbstractInsnNode> pluginHubBlock(AbstractInsnNode call)
	{
		AbstractInsnNode title = call.getPrevious();
		AbstractInsnNode icon = title == null ? null : title.getPrevious();
		AbstractInsnNode provider = icon == null ? null : icon.getPrevious();
		AbstractInsnNode self = provider == null ? null : provider.getPrevious();
		AbstractInsnNode after = call.getNext();
		if (!isString(title) || !isString(icon) || !isLoad(provider) || !isLoad(self))
		{
			return null;
		}
		List<AbstractInsnNode> block = new ArrayList<>();
		block.add(self);
		block.add(provider);
		block.add(icon);
		block.add(title);
		block.add(call);
		if (after instanceof InsnNode && ((InsnNode) after).getOpcode() == Opcodes.POP)
		{
			block.add(after);
		}
		return block;
	}

	/**
	 * Turns the client's account plugin off.
	 *
	 * <p>The plugin signs a player in to RuneLite and syncs their settings with
	 * a Google account. Elysium has no account of its own, so the plugin is
	 * marked as off by default and a player never sees it in the sidebar. It
	 * stays in the client, so a player who wants it can still turn it on.
	 */
	private static void disableAccountPlugin(Map<String, byte[]> entries) throws IOException
	{
		byte[] data = entries.get(ACCOUNT_PLUGIN);
		if (data == null)
		{
			throw new IOException("Missing " + ACCOUNT_PLUGIN + " in the RuneLite client");
		}
		ClassNode node = new ClassNode();
		new ClassReader(data).accept(node, 0);

		boolean changed = false;
		if (node.visibleAnnotations != null)
		{
			for (AnnotationNode annotation : node.visibleAnnotations)
			{
				if (!PLUGIN_DESCRIPTOR.equals(annotation.desc) || annotation.values == null)
				{
					continue;
				}
				for (int i = annotation.values.size() - 2; i >= 0; i -= 2)
				{
					if ("enabledByDefault".equals(annotation.values.get(i)))
					{
						annotation.values.remove(i);
						annotation.values.remove(i);
					}
				}
				annotation.values.add("enabledByDefault");
				annotation.values.add(Boolean.FALSE);
				changed = true;
			}
		}
		if (!changed)
		{
			throw new IOException("The account plugin in " + ACCOUNT_PLUGIN + " was not found");
		}
		entries.put(ACCOUNT_PLUGIN, write(node));
	}

	/**
	 * Whether an instruction is a call with the given name and parameters.
	 *
	 * <p>Only the parameters are compared, so the patch does not care what the
	 * call returns or which class it is made on.
	 */
	private static boolean isCall(AbstractInsnNode insn, String name, String parameters)
	{
		if (!(insn instanceof MethodInsnNode))
		{
			return false;
		}
		MethodInsnNode call = (MethodInsnNode) insn;
		if (!name.equals(call.name))
		{
			return false;
		}
		String descriptor = call.desc;
		int close = descriptor.indexOf(')');
		return close > 0 && descriptor.substring(0, close + 1).equals(parameters);
	}

	private static boolean isString(AbstractInsnNode insn)
	{
		return insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof String;
	}

	private static boolean isField(AbstractInsnNode insn, String name)
	{
		return insn instanceof FieldInsnNode
			&& ((FieldInsnNode) insn).getOpcode() == Opcodes.GETFIELD
			&& name.equals(((FieldInsnNode) insn).name);
	}

	private static boolean isLoad(AbstractInsnNode insn)
	{
		return insn instanceof VarInsnNode && ((VarInsnNode) insn).getOpcode() == Opcodes.ALOAD;
	}

	/**
	 * Moves the client's state directory from {@code ~/.runelite} to {@code ~/.elysium}
	 * so the launcher never touches a RuneLite installation the player already has.
	 *
	 * <p>Only the string constant is rewritten, and both names are the same length, so
	 * the class files keep their shape.
	 */
	private static void isolateStateDirectory(Map<String, byte[]> entries) throws IOException
	{
		int patched = 0;
		for (Map.Entry<String, byte[]> entry : entries.entrySet())
		{
			if (!entry.getKey().endsWith(".class"))
			{
				continue;
			}
			byte[] data = entry.getValue();
			if (!containsAscii(data, RUNELITE_DIR))
			{
				continue;
			}

			ClassNode node = new ClassNode();
			new ClassReader(data).accept(node, 0);
			boolean changed = false;
			for (MethodNode method : node.methods)
			{
				for (AbstractInsnNode insn : method.instructions)
				{
					if (insn instanceof LdcInsnNode && RUNELITE_DIR.equals(((LdcInsnNode) insn).cst))
					{
						((LdcInsnNode) insn).cst = ELYSIUM_DIR;
						changed = true;
					}
				}
			}
			if (changed)
			{
				entries.put(entry.getKey(), write(node));
				patched++;
			}
		}
		if (patched == 0)
		{
			throw new IOException("Could not move the client state directory to " + ELYSIUM_DIR);
		}
	}

	private static boolean containsAscii(byte[] data, String ascii)
	{
		byte[] needle = ascii.getBytes(StandardCharsets.US_ASCII);
		outer:
		for (int i = 0; i <= data.length - needle.length; i++)
		{
			for (int j = 0; j < needle.length; j++)
			{
				if (data[i + j] != needle[j])
				{
					continue outer;
				}
			}
			return true;
		}
		return false;
	}

	private static byte[] readAll(InputStream in) throws IOException
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		int read;
		while ((read = in.read(buffer)) > 0)
		{
			out.write(buffer, 0, read);
		}
		return out.toByteArray();
	}
}
