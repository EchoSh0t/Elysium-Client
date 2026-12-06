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
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.util.CheckClassAdapter;

/**
 * Checks that the client a player runs says Elysium everywhere.
 *
 * <p>The test patches the real client jar, the same one the launcher downloads,
 * and then looks at what came out. That way the patch is checked against the
 * client as it is rather than against a copy of it.
 */
public class ClientBrandingTest
{
	private static final String SITE = "https://elysiumrs.com";
	private static final String TITLE = "Elysium";
	private static final String JAV_CONFIG = "https://play.elysiumrs.com/jav_config.ws";

	private static final String INFO_PANEL = "net/runelite/client/plugins/info/InfoPanel.class";
	private static final String CONFIG_PANEL = "net/runelite/client/plugins/config/TopLevelConfigPanel.class";
	private static final String ACCOUNT_PLUGIN = "net/runelite/client/plugins/account/AccountPlugin.class";
	private static final String CLIENT_PROPERTIES = "net/runelite/client/runelite.properties";

	private static Path clientJar;
	private static Map<String, byte[]> original;
	private static Map<String, byte[]> patched;

	@BeforeClass
	public static void patchTheClient() throws Exception
	{
		clientJar = findClientJar();
		Path work = Files.createTempDirectory("elysium-branding");
		Path patchedJar = work.resolve("client-patched.jar");
		ClientPatcher.patchRuneLiteClient(clientJar, patchedJar, TITLE, JAV_CONFIG, SITE);

		original = read(clientJar);
		patched = read(patchedJar);
	}

	/**
	 * The jar the launcher downloads and the jar the build downloads have to be
	 * the same one, or the test would be checking a client no player runs.
	 */
	@Test
	public void patchesTheClientTheLauncherDownloads() throws Exception
	{
		Assert.assertEquals("a1384091c034f14b74a1ac7a22261b03ae9915f95b75f21071236f27c55fb3fe",
			sha256(clientJar));
	}

	@Test
	public void theClientWindowDrawsTheElysiumArtwork() throws Exception
	{
		assertSameArtwork("net/runelite/client/ui/runelite_16.png", "elysium_16.png");
		assertSameArtwork("net/runelite/client/ui/runelite_128.png", "elysium_128.png");
		assertSameArtwork("net/runelite/client/ui/runelite_splash.png", "elysium_splash.png");
	}

	@Test
	public void theClientWindowIsNamedElysium() throws Exception
	{
		Map<String, String> properties = properties();
		Assert.assertEquals(TITLE, properties.get("runelite.title"));
		Assert.assertEquals(JAV_CONFIG, properties.get("runelite.jav_config"));
		Assert.assertEquals(JAV_CONFIG, properties.get("runelite.jav_config_backup"));
	}

	@Test
	public void theClientNeverOffersRuneLite() throws Exception
	{
		Map<String, String> properties = properties();
		Assert.assertEquals("false", properties.get("runelite.discord.enable"));
		Assert.assertEquals(SITE, properties.get("runelite.discord.invite"));
		Assert.assertEquals(SITE + "/play", properties.get("runelite.github.link"));
		Assert.assertEquals(SITE + "/store", properties.get("runelite.patreon.link"));
		Assert.assertEquals(SITE + "/changelog", properties.get("runelite.wiki.link"));
		Assert.assertEquals(SITE + "/play", properties.get("runelite.wiki.troubleshooting.link"));
		Assert.assertEquals(SITE, properties.get("runelite.wiki.building.link"));
		Assert.assertEquals(SITE + "/news", properties.get("runelite.osrstwitter.link"));
		Assert.assertEquals(SITE, properties.get("runelite.oauth.redirect"));
		Assert.assertEquals(SITE, properties.get("runelite.pluginhub.url"));

		// The keys the client uses for its own settings are not ours to change.
		Assert.assertEquals("1.13.6", properties.get("runelite.version"));
	}

	@Test
	public void theNamesAPlayerReadsSayElysium() throws Exception
	{
		for (String gone : new String[]{
			"RuneLite Launcher",
			"Fatal error starting RuneLite",
			"There was a fatal error starting RuneLite",
			"RuneLite Shutdown",
			"RuneLite version: ",
			"RuneLite client settings",
			"RuneLite configuration",
			"RuneLite properties",
			"RuneLite Setup",
			"Sign in to RuneLite",
			"Sign out of RuneLite",
			"Are you sure you want to sign out of RuneLite?",
			"Sync RuneLite config settings with your Google account",
			"Get help on Discord",
			"Use RuneLite's custom window title and borders.",
			"RuneLite Color Picker - \001",
			"RuneLite and plugins",
			"help support RuneLite",
		})
		{
			Assert.assertFalse("The client still shows \"" + gone + "\"",
				contains(patched, gone));
		}

		for (String kept : new String[]{
			"Elysium",
			"Client version: ",
			"Elysium client settings",
			"Get help on our website",
			"Elysium Color Picker - \001",
		})
		{
			Assert.assertTrue("The client no longer shows \"" + kept + "\"",
				contains(patched, kept));
		}
	}

	/**
	 * The client holds the name RuneLite in places that are not text, such as
	 * the name of its own package. Those must not be touched, or the client
	 * would not start.
	 */
	@Test
	public void theNamesTheClientNeedsAreLeftAlone() throws Exception
	{
		for (String kept : new String[]{
			"net/runelite/client/RuneLite",
			"dotRuneLite",
			"RuneLite.exe",
			"RuneLitePing",
			"getRuneLiteConfig",
		})
		{
			Assert.assertTrue("The client lost \"" + kept + "\"",
				contains(patched, kept));
		}
	}

	@Test
	public void theAboutPanelHasNoRuneLiteLinks() throws Exception
	{
		int before = instructions(original.get(INFO_PANEL), "init");
		int after = instructions(patched.get(INFO_PANEL), "init");
		Assert.assertEquals("The About panel was not changed as expected", before - 5, after);

		// The panel itself still puts its version and sign in state on screen.
		Assert.assertTrue(containsIn(patched, INFO_PANEL, "North"));
	}

	@Test
	public void theSettingsHaveNoPluginHubTab() throws Exception
	{
		int before = instructions(original.get(CONFIG_PANEL), "<init>");
		int after = instructions(patched.get(CONFIG_PANEL), "<init>");
		Assert.assertEquals("The Plugin Hub tab was not removed", before - 6, after);

		Assert.assertFalse("The settings still offer the Plugin Hub",
			containsIn(patched, CONFIG_PANEL, "Plugin Hub"));
		Assert.assertTrue("The settings lost their other tabs",
			containsIn(patched, CONFIG_PANEL, "Configuration"));
		Assert.assertTrue("The settings lost their other tabs",
			containsIn(patched, CONFIG_PANEL, "Profiles"));
	}

	@Test
	public void theAccountPluginIsOffByDefault() throws Exception
	{
		Assert.assertEquals("The account plugin is still on by default",
			Boolean.FALSE, annotationMember(patched.get(ACCOUNT_PLUGIN),
				"Lnet/runelite/client/plugins/PluginDescriptor;", "enabledByDefault"));
	}

	/**
	 * Every class the patch changed has to still be a valid class file, or the
	 * client would fail to start with a VerifyError.
	 */
	@Test
	public void thePatchedClientIsStillValid() throws Exception
	{
		int changed = 0;
		for (Map.Entry<String, byte[]> entry : patched.entrySet())
		{
			if (!entry.getKey().endsWith(".class"))
			{
				continue;
			}
			byte[] before = original.get(entry.getKey());
			if (before == null || Arrays.equals(before, entry.getValue()))
			{
				continue;
			}
			changed++;
			String problems = verify(entry.getValue());
			String alreadyBroken = verify(before);
			Assert.assertEquals("The client changed " + entry.getKey()
				+ " in a way that breaks it:\n" + problems, alreadyBroken, problems);
		}
		Assert.assertTrue("The patch changed too few classes to be worth anything", changed > 5);
	}

	private void assertSameArtwork(String target, String artwork) throws Exception
	{
		byte[] expected;
		try (InputStream in = ClientBrandingTest.class
			.getResourceAsStream("/net/runelite/launcher/" + artwork))
		{
			Assert.assertNotNull("The launcher is missing " + artwork, in);
			expected = readAll(in);
		}
		byte[] actual = patched.get(target);
		Assert.assertNotNull("The client no longer has " + target, actual);
		Assert.assertArrayEquals("The client draws the wrong " + artwork, expected, actual);
	}

	private Map<String, String> properties() throws Exception
	{
		byte[] data = patched.get(CLIENT_PROPERTIES);
		Assert.assertNotNull("The client no longer has its settings", data);
		Map<String, String> values = new LinkedHashMap<>();
		for (String line : new String(data, StandardCharsets.ISO_8859_1).split("\n"))
		{
			int equals = line.indexOf('=');
			if (equals > 0)
			{
				values.put(line.substring(0, equals), line.substring(equals + 1));
			}
		}
		return values;
	}

	/**
	 * Whether any class in the jar holds the given text.
	 */
	private static boolean contains(Map<String, byte[]> entries, String text)
	{
		for (Map.Entry<String, byte[]> entry : entries.entrySet())
		{
			if (!entry.getKey().endsWith(".class"))
			{
				continue;
			}
			if (new String(entry.getValue(), StandardCharsets.ISO_8859_1).contains(text))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether one class holds the given text.
	 */
	private static boolean containsIn(Map<String, byte[]> entries, String name, String text)
	{
		byte[] data = entries.get(name);
		Assert.assertNotNull("The client no longer has " + name, data);
		return new String(data, StandardCharsets.ISO_8859_1).contains(text);
	}

	/**
	 * How many instructions a method holds.
	 *
	 * <p>Only the instructions are counted. A class file also holds labels,
	 * line numbers and stack map frames, and how many of those there are
	 * changes when the class is written out again.
	 */
	private static int instructions(byte[] data, String method)
	{
		Assert.assertNotNull("The class is missing", data);
		ClassNode node = new ClassNode();
		new ClassReader(data).accept(node, 0);
		for (MethodNode m : node.methods)
		{
			if (m.name.equals(method))
			{
				int count = 0;
				for (AbstractInsnNode insn : m.instructions)
				{
					if (insn instanceof LabelNode || insn instanceof LineNumberNode
						|| insn instanceof FrameNode)
					{
						continue;
					}
					count++;
				}
				return count;
			}
		}
		Assert.fail("The class has no method called " + method);
		return -1;
	}

	/**
	 * The value of a member of a class annotation.
	 */
	private static Object annotationMember(byte[] data, String descriptor, String member)
	{
		Assert.assertNotNull("The class is missing", data);
		ClassNode node = new ClassNode();
		new ClassReader(data).accept(node, 0);
		if (node.visibleAnnotations == null)
		{
			return null;
		}
		for (AnnotationNode annotation : node.visibleAnnotations)
		{
			if (!descriptor.equals(annotation.desc) || annotation.values == null)
			{
				continue;
			}
			for (int i = 0; i + 1 < annotation.values.size(); i += 2)
			{
				if (member.equals(annotation.values.get(i)))
				{
					return annotation.values.get(i + 1);
				}
			}
		}
		return null;
	}

	/**
	 * What is wrong with a class file, if anything is.
	 *
	 * <p>A class whose own dependencies are not on the test classpath cannot be
	 * checked at all. That is reported like any other problem, so the same
	 * class is checked before and after the patch and only a new problem counts.
	 *
	 * <p>The place a problem was found is left out, because moving the code
	 * about moves the problem with it.
	 */
	private static String verify(byte[] data)
	{
		StringWriter messages = new StringWriter();
		PrintWriter out = new PrintWriter(messages);
		try
		{
			CheckClassAdapter.verify(new ClassReader(data), ClientBrandingTest.class.getClassLoader(),
				false, out);
		}
		catch (Throwable e)
		{
			out.println(e.getClass().getName() + ": " + e.getMessage());
		}
		out.flush();
		return normalise(messages.toString());
	}

	/**
	 * Strips the parts of a report that say where the checker was rather than
	 * what was wrong.
	 */
	private static String normalise(String report)
	{
		StringBuilder kept = new StringBuilder();
		for (String line : report.split("\n"))
		{
			String trimmed = line.trim();
			if (trimmed.startsWith("at ") || trimmed.startsWith("... "))
			{
				continue;
			}
			kept.append(trimmed).append('\n');
		}
		return kept.toString().replaceAll("instruction [0-9]+", "instruction");
	}

	/**
	 * The client jar on the test classpath.
	 */
	private static Path findClientJar()
	{
		for (String entry : System.getProperty("java.class.path").split(File.pathSeparator))
		{
			String name = entry.substring(entry.lastIndexOf(File.separatorChar) + 1);
			if (name.startsWith("client-") && name.endsWith(".jar"))
			{
				return Paths.get(entry);
			}
		}
		Assert.fail("The client jar is not on the test classpath");
		return null;
	}

	private static String sha256(Path file) throws Exception
	{
		MessageDigest digest = MessageDigest.getInstance("SHA-256");
		byte[] hash = digest.digest(Files.readAllBytes(file));
		StringBuilder out = new StringBuilder();
		for (byte b : hash)
		{
			out.append(String.format("%02x", b));
		}
		return out.toString();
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
