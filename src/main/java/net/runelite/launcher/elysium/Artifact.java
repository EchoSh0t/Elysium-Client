/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import java.util.List;

/**
 * One downloadable file the launcher needs, as listed in {@code artifacts.json}.
 */
public final class Artifact
{
	private String name;
	private String url;
	private String sha256;
	private long size;
	private String role;
	private List<String> platforms;

	public String getName()
	{
		return name;
	}

	public String getUrl()
	{
		return url;
	}

	public String getSha256()
	{
		return sha256;
	}

	public long getSize()
	{
		return size;
	}

	/** One of {@code client}, {@code injected}, {@code api} or {@code dependency}. */
	public String getRole()
	{
		return role;
	}

	public List<String> getPlatforms()
	{
		return platforms;
	}

	public boolean appliesTo(String platform)
	{
		return platforms == null || platforms.isEmpty() || platforms.contains(platform);
	}

	@Override
	public String toString()
	{
		return name;
	}
}
