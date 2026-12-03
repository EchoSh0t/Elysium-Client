/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The pinned list of files the launcher downloads, and the cache that keeps them.
 *
 * <p>Every artifact is pinned by sha256, so a download that does not match the
 * manifest is rejected instead of being used.
 */
public final class ArtifactStore
{
	private static final String MANIFEST = "/net/runelite/launcher/elysium/artifacts.json";
	private static final int CONNECT_TIMEOUT_MS = 20_000;
	private static final int READ_TIMEOUT_MS = 120_000;

	private final String clientVersion;
	private final List<Artifact> artifacts;

	private ArtifactStore(String clientVersion, List<Artifact> artifacts)
	{
		this.clientVersion = clientVersion;
		this.artifacts = artifacts;
	}

	public String getClientVersion()
	{
		return clientVersion;
	}

	public List<Artifact> getArtifacts()
	{
		return artifacts;
	}

	public List<Artifact> forPlatform(String platform)
	{
		List<Artifact> selected = new ArrayList<>();
		for (Artifact artifact : artifacts)
		{
			if (artifact.appliesTo(platform))
			{
				selected.add(artifact);
			}
		}
		return selected;
	}

	public static ArtifactStore load() throws IOException
	{
		try (InputStream in = ArtifactStore.class.getResourceAsStream(MANIFEST))
		{
			if (in == null)
			{
				throw new IOException("The launcher is missing its artifact manifest (" + MANIFEST + ")");
			}
			Gson gson = new Gson();
			Manifest parsed = gson.fromJson(
				new InputStreamReader(in, StandardCharsets.UTF_8),
				new TypeToken<Manifest>()
				{
				}.getType());
			if (parsed == null || parsed.artifacts == null || parsed.artifacts.isEmpty())
			{
				throw new IOException("The artifact manifest is empty");
			}
			return new ArtifactStore(parsed.clientVersion, parsed.artifacts);
		}
	}

	/**
	 * Downloads an artifact unless a verified copy is already cached.
	 *
	 * @return the path of the file to use
	 */
	public Path materialize(Artifact artifact, Path cacheDir) throws IOException
	{
		Path target = cacheDir.resolve(artifact.getName());
		if (Files.isRegularFile(target) && matches(target, artifact.getSha256()))
		{
			return target;
		}

		Files.createDirectories(cacheDir);
		Path partial = cacheDir.resolve(artifact.getName() + ".part");
		HttpURLConnection con = (HttpURLConnection) new URL(artifact.getUrl()).openConnection();
		con.setRequestMethod("GET");
		con.setConnectTimeout(CONNECT_TIMEOUT_MS);
		con.setReadTimeout(READ_TIMEOUT_MS);
		con.setRequestProperty("User-Agent", "Elysium-Launcher");
		try (InputStream in = con.getInputStream(); OutputStream out = Files.newOutputStream(partial))
		{
			byte[] buffer = new byte[65536];
			int read;
			while ((read = in.read(buffer)) > 0)
			{
				out.write(buffer, 0, read);
			}
		}
		finally
		{
			con.disconnect();
		}

		if (!matches(partial, artifact.getSha256()))
		{
			Files.deleteIfExists(partial);
			throw new IOException("The download of " + artifact.getName() + " did not match its"
				+ " expected checksum - refusing to use it");
		}
		Files.move(partial, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		return target;
	}

	private static boolean matches(Path file, String expected) throws IOException
	{
		if (expected == null || expected.isEmpty())
		{
			return false;
		}
		return sha256(file).equalsIgnoreCase(expected);
	}

	static String sha256(Path file) throws IOException
	{
		try
		{
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			try (InputStream in = Files.newInputStream(file))
			{
				byte[] buffer = new byte[65536];
				int read;
				while ((read = in.read(buffer)) > 0)
				{
					digest.update(buffer, 0, read);
				}
			}
			StringBuilder hex = new StringBuilder(64);
			for (byte b : digest.digest())
			{
				hex.append(String.format("%02x", b));
			}
			return hex.toString();
		}
		catch (NoSuchAlgorithmException e)
		{
			throw new IOException("SHA-256 is not available", e);
		}
	}

	/**
	 * The platform id used to pick the native artifacts, for example {@code macos-arm64}.
	 */
	public static String currentPlatform()
	{
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);

		boolean arm64 = arch.contains("aarch64") || arch.contains("arm64");
		String family;
		if (os.contains("mac") || os.contains("darwin"))
		{
			family = "macos";
		}
		else if (os.contains("win"))
		{
			family = "windows";
		}
		else
		{
			family = "linux";
		}
		return family + "-" + (arm64 ? "arm64" : "x64");
	}

	private static final class Manifest
	{
		private String clientVersion;
		private List<Artifact> artifacts;
	}
}
