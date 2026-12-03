/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Elysium server a launcher instance plays on.
 *
 * <p>The RSA modulus is deliberately not baked into the launcher. The server
 * publishes it in its own {@code jav_config.ws}, so a single launcher build works
 * against every Elysium server instead of needing a rebuild per server install.
 */
public final class ElysiumServer
{
	/** jav_config key holding the server's RSA modulus, 256 lowercase hex chars. */
	public static final String MODULUS_KEY = "elysium_modulus";

	private static final int MODULUS_HEX_CHARS = 256;
	private static final int HTTP_TIMEOUT_MS = 20_000;

	private final String baseUrl;
	private final String javConfigUrl;
	private final String modulus;
	private final int worldId;
	private final String gameHost;

	ElysiumServer(String baseUrl, String javConfigUrl, String modulus, int worldId, String gameHost)
	{
		this.baseUrl = baseUrl;
		this.javConfigUrl = javConfigUrl;
		this.modulus = modulus;
		this.worldId = worldId;
		this.gameHost = gameHost;
	}

	public String getBaseUrl()
	{
		return baseUrl;
	}

	public String getJavConfigUrl()
	{
		return javConfigUrl;
	}

	public String getModulus()
	{
		return modulus;
	}

	public int getWorldId()
	{
		return worldId;
	}

	public String getGameHost()
	{
		return gameHost;
	}

	/**
	 * Reads a server's jav_config and extracts everything the launcher needs.
	 *
	 * @param baseUrl the server root, for example {@code http://127.0.0.1:8080}
	 */
	public static ElysiumServer discover(String baseUrl) throws IOException
	{
		String root = normalise(baseUrl);
		String javConfigUrl = root + "/jav_config.ws";

		Map<String, String> config = fetch(javConfigUrl);

		String modulus = config.get(MODULUS_KEY);
		if (modulus == null || modulus.trim().isEmpty())
		{
			throw new IOException("The server at " + root + " does not publish an Elysium modulus"
				+ " (no '" + MODULUS_KEY + "' line in " + javConfigUrl + ")");
		}
		modulus = modulus.trim().toLowerCase();
		if (modulus.length() != MODULUS_HEX_CHARS)
		{
			throw new IOException("The server at " + root + " published a malformed modulus: expected "
				+ MODULUS_HEX_CHARS + " hex chars, got " + modulus.length());
		}

		int worldId = -1;
		String world = config.get("param=12");
		if (world != null)
		{
			try
			{
				worldId = Integer.parseInt(world.trim());
			}
			catch (NumberFormatException ignored)
			{
			}
		}

		return new ElysiumServer(root, javConfigUrl, modulus, worldId,
			config.getOrDefault("codebase", root));
	}

	/**
	 * Turns what a player typed into a server root.
	 *
	 * <p>A bare host is assumed to be plain http, which is what an Elysium server
	 * usually serves.
	 */
	static String normalise(String baseUrl) throws IOException
	{
		String root = baseUrl == null ? "" : baseUrl.trim();
		if (root.isEmpty())
		{
			throw new IOException("No server address was given");
		}
		if (!root.startsWith("http://") && !root.startsWith("https://"))
		{
			root = "http://" + root;
		}
		while (root.endsWith("/"))
		{
			root = root.substring(0, root.length() - 1);
		}
		return root;
	}

	static Map<String, String> fetch(String url) throws IOException
	{
		HttpURLConnection con = (HttpURLConnection) toUrl(url).openConnection();
		con.setRequestMethod("GET");
		con.setConnectTimeout(HTTP_TIMEOUT_MS);
		con.setReadTimeout(HTTP_TIMEOUT_MS);
		con.setRequestProperty("User-Agent", "Elysium-Launcher");

		Map<String, String> config = new LinkedHashMap<>();
		try (BufferedReader reader = new BufferedReader(
			new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8)))
		{
			String line;
			while ((line = reader.readLine()) != null)
			{
				int split = line.indexOf('=');
				if (split <= 0)
				{
					continue;
				}
				config.put(line.substring(0, split), line.substring(split + 1));
			}
		}
		finally
		{
			con.disconnect();
		}
		return config;
	}

	/**
	 * Turns an address into a URL, reporting a bad one as an IOException.
	 */
	static URL toUrl(String url) throws IOException
	{
		try
		{
			return URI.create(url).toURL();
		}
		catch (IllegalArgumentException | MalformedURLException e)
		{
			throw new IOException("Not a usable address: " + url, e);
		}
	}
}
