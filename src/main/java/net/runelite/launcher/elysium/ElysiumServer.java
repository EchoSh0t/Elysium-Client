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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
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

	/** jav_config key holding the world the player joins. */
	private static final String WORLD_KEY = "param=12";

	/** jav_config key prefix of a numbered parameter. */
	private static final String PARAM_KEY = "param";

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

		int worldId = worldId(config);

		return new ElysiumServer(root, javConfigUrl, modulus, worldId,
			config.getOrDefault("codebase", root));
	}

	/**
	 * The world the player is about to join, or -1 when the server does not
	 * publish one.
	 */
	static int worldId(Map<String, String> config)
	{
		String world = config.get(WORLD_KEY);
		if (world == null)
		{
			return -1;
		}
		try
		{
			return Integer.parseInt(world.trim());
		}
		catch (NumberFormatException ignored)
		{
			return -1;
		}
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

		try (InputStream in = con.getInputStream())
		{
			return parse(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		finally
		{
			con.disconnect();
		}
	}

	/**
	 * Reads a jav_config into its keys and values.
	 *
	 * <p>The config numbers its parameters, so a parameter line reads
	 * {@code param=<n>=<value>} and is keyed by the numbered part. Every other
	 * line is a plain key whose value may itself hold an equals sign, so those
	 * are split on the first one only.
	 */
	static Map<String, String> parse(Reader reader) throws IOException
	{
		Map<String, String> config = new LinkedHashMap<>();
		BufferedReader lines = new BufferedReader(reader);
		String line;
		while ((line = lines.readLine()) != null)
		{
			int split = line.indexOf('=');
			if (split <= 0)
			{
				continue;
			}
			String key = line.substring(0, split);
			String value = line.substring(split + 1);
			if (PARAM_KEY.equals(key))
			{
				int numbered = value.indexOf('=');
				if (numbered >= 0)
				{
					key = key + "=" + value.substring(0, numbered);
					value = value.substring(numbered + 1);
				}
			}
			config.put(key, value);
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
