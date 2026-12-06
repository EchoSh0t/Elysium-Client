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

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.runelite.launcher.LauncherProperties;

/**
 * Prepares and starts the game client.
 *
 * <p>The client runs in its own JVM so a launcher update never interrupts a game, and
 * so the launcher's own dependencies cannot collide with the client's.
 */
public final class ElysiumClient
{
	/** Reports what the launcher is doing, for the status window. */
	public interface Progress
	{
		/**
		 * A step of the launch, named in plain language.
		 */
		void status(String message);

		/**
		 * How far the current step has got. A total of zero or less means the
		 * step has no measurable progress and the bar is indeterminate.
		 */
		default void fraction(int done, int total)
		{
		}
	}

	/**
	 * Counts the artifacts of a download and reports how far along it is.
	 *
	 * <p>The count lives here rather than in the download loop, so that it can
	 * be tested without a network or a disk.
	 */
	public static final class DownloadProgress implements Progress
	{
		private final Progress progress;
		private final int total;
		private int done;

		public DownloadProgress(Progress progress, int total)
		{
			this.progress = progress;
			this.total = total;
		}

		@Override
		public void status(String message)
		{
			progress.status(message);
		}

		@Override
		public void fraction(int done, int total)
		{
			progress.fraction(done, total);
		}

		/**
		 * Records one artifact that has been fetched.
		 */
		public void artifact()
		{
			done++;
			progress.fraction(done, total);
		}
	}

	private static final String CLIENT_MAIN_CLASS = "net.runelite.client.RuneLite";

	private final Path workDir;

	public ElysiumClient(Path workDir)
	{
		this.workDir = workDir;
	}

	/**
	 * The directory the launcher keeps its downloads and patched client in.
	 */
	public static Path defaultWorkDir()
	{
		return Paths.get(System.getProperty("user.home"), ".elysium", "launcher");
	}

	/**
	 * Everything needed to start the client.
	 */
	public static final class Launch
	{
		private final List<Path> classpath;
		private final String javConfigUrl;

		Launch(List<Path> classpath, String javConfigUrl)
		{
			this.classpath = classpath;
			this.javConfigUrl = javConfigUrl;
		}

		public List<Path> getClasspath()
		{
			return classpath;
		}

		public String getJavConfigUrl()
		{
			return javConfigUrl;
		}
	}

	/**
	 * Downloads the client, patches it for the given server and assembles the classpath.
	 */
	public Launch prepare(ElysiumServer server, Progress progress) throws IOException
	{
		ArtifactStore store = ArtifactStore.load();
		String platform = ArtifactStore.currentPlatform();

		Path cacheDir = workDir.resolve("repository");
		Path patchedDir = workDir.resolve("patched");
		Files.createDirectories(patchedDir);

		List<Path> classpath = new ArrayList<>();
		Path clientJar = null;
		Path injectedJar = null;
		Path apiJar = null;
		List<Path> dependencies = new ArrayList<>();

		List<Artifact> selected = store.forPlatform(platform);
		DownloadProgress download = new DownloadProgress(progress, selected.size());
		download.status(ElysiumMessages.DOWNLOADING);
		for (Artifact artifact : selected)
		{
			Path file = store.materialize(artifact, cacheDir);
			switch (artifact.getRole())
			{
				case "client":
					clientJar = file;
					break;
				case "injected":
					injectedJar = file;
					break;
				case "api":
					apiJar = file;
					break;
				default:
					dependencies.add(file);
					break;
			}
			download.artifact();
		}

		if (clientJar == null || injectedJar == null || apiJar == null)
		{
			throw new IOException("The artifact manifest is missing the RuneLite client jars");
		}

		progress.status(ElysiumMessages.PREPARING);
		Path patchedClient = patchedDir.resolve(clientJar.getFileName().toString());
		ClientPatcher.patchRuneLiteClient(clientJar, patchedClient, "Elysium", server.getJavConfigUrl(),
			siteUrl());

		Path patchedInjected = patchedDir.resolve(injectedJar.getFileName().toString());
		ClientPatcher.patchInjectedClient(injectedJar, patchedInjected, server.getModulus());

		classpath.add(patchedClient);
		classpath.add(patchedInjected);
		classpath.add(apiJar);
		classpath.addAll(dependencies);

		return new Launch(classpath, server.getJavConfigUrl());
	}

	/**
	 * Starts the game client and returns the running process.
	 */
	public Process launch(Launch launch, Progress progress) throws IOException
	{
		List<String> command = new ArrayList<>();
		command.add(javaExecutable());
		if (isMac())
		{
			command.add("--add-exports=java.desktop/com.apple.eawt=ALL-UNNAMED");
			command.add("--add-exports=java.desktop/com.apple.eawt.event=ALL-UNNAMED");
			// The menu bar and the app switcher would otherwise take the name
			// from the class the client starts from, which is a RuneLite one.
			command.add("-Dapple.awt.application.name=Elysium");
			Path icon = applicationIcon();
			if (icon != null)
			{
				command.add("-Dapple.awt.application.icon=" + icon);
			}
		}
		command.add("-cp");
		command.add(join(classpath(launch)));
		command.add(CLIENT_MAIN_CLASS);
		command.add("--jav_config");
		command.add(launch.getJavConfigUrl());
		command.add("--noupdate");
		command.add("--profile");
		command.add("elysium");

		ProcessBuilder builder = new ProcessBuilder(command);
		builder.directory(workDir.toFile());
		builder.redirectErrorStream(true);
		Path log = workDir.resolve("client.log");
		Files.createDirectories(log.getParent());
		builder.redirectOutput(log.toFile());

		progress.status(ElysiumMessages.STARTING);
		Process process = builder.start();
		return process;
	}

	/**
	 * Waits for the client to exit and returns its exit code.
	 */
	public static int waitFor(Process process)
	{
		try
		{
			return process.waitFor();
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			return -1;
		}
	}

	private static String join(List<Path> paths)
	{
		StringBuilder sb = new StringBuilder();
		for (Path path : paths)
		{
			if (sb.length() > 0)
			{
				sb.append(java.io.File.pathSeparatorChar);
			}
			sb.append(path.toAbsolutePath());
		}
		return sb.toString();
	}

	private static List<Path> classpath(Launch launch)
	{
		return launch.getClasspath();
	}

	static String javaExecutable()
	{
		String home = System.getProperty("java.home");
		Path java = Paths.get(home, "bin", isMac() ? "java" : "java");
		return java.toString();
	}

	static boolean isMac()
	{
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
	}

	/**
	 * The address of the Elysium site, with a scheme, for the links the client
	 * shows a player.
	 */
	static String siteUrl()
	{
		String website = LauncherProperties.getWebsite();
		if (website == null || website.trim().isEmpty())
		{
			return "";
		}
		String site = website.trim();
		if (!site.startsWith("http://") && !site.startsWith("https://"))
		{
			site = "https://" + site;
		}
		while (site.endsWith("/"))
		{
			site = site.substring(0, site.length() - 1);
		}
		return site;
	}

	/**
	 * The Elysium icon as a file on disk, for the dock and the app switcher.
	 *
	 * <p>Returns null when the icon is not there, which leaves the client with
	 * the icon the system would use anyway.
	 */
	private Path applicationIcon() throws IOException
	{
		try (InputStream in = ElysiumClient.class
			.getResourceAsStream("/net/runelite/launcher/elysium_128.png"))
		{
			if (in == null)
			{
				return null;
			}
			Files.createDirectories(workDir);
			Path icon = workDir.resolve("elysium_128.png");
			Files.copy(in, icon, StandardCopyOption.REPLACE_EXISTING);
			return icon;
		}
	}
}
