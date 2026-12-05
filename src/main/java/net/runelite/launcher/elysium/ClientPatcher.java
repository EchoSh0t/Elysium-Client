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
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Rewrites the official RuneLite client so it can talk to an Elysium server.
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
	private static final String JAVEX_HOSTS = ".jagex.com";
	private static final String RUNESCAPE_HOSTS = ".runescape.com";
	private static final String INVALID_HOST = "invalidhost";
	private static final String RUNELITE_DIR = ".runelite";
	private static final String ELYSIUM_DIR = ".elysium";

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
	public static Path patchRuneLiteClient(Path input, Path output, String title, String javConfigUrl)
		throws IOException
	{
		Map<String, byte[]> entries = read(input);
		removeJavConfigHostPolicy(entries);
		rewriteProperties(entries, title, javConfigUrl);
		isolateStateDirectory(entries);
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
	 * Points the client at the Elysium jav_config and renames its window.
	 */
	private static void rewriteProperties(Map<String, byte[]> entries, String title, String javConfigUrl)
		throws IOException
	{
		byte[] data = entries.get(CLIENT_PROPERTIES);
		if (data == null)
		{
			throw new IOException("Missing " + CLIENT_PROPERTIES + " in the RuneLite client");
		}

		String text = new String(data, StandardCharsets.ISO_8859_1);
		StringBuilder out = new StringBuilder();
		for (String line : text.split("\n", -1))
		{
			if (line.startsWith("runelite.title="))
			{
				out.append("runelite.title=").append(title).append('\n');
			}
			else if (line.startsWith("runelite.jav_config="))
			{
				out.append("runelite.jav_config=").append(javConfigUrl).append('\n');
			}
			else if (line.startsWith("runelite.jav_config_backup="))
			{
				out.append("runelite.jav_config_backup=").append(javConfigUrl).append('\n');
			}
			else
			{
				out.append(line).append('\n');
			}
		}
		entries.put(CLIENT_PROPERTIES, out.toString().getBytes(StandardCharsets.ISO_8859_1));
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
