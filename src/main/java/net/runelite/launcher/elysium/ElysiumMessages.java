/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Every string the launcher puts in front of a player.
 *
 * <p>They live in one place so that they can be read at a glance, and so that
 * the test can prove that none of them names a server, a file or a URL. The
 * detail of a failure belongs in the log, not in the window.
 */
public final class ElysiumMessages
{
	public static final String READY = "Ready";
	public static final String CONNECTING = "Connecting to Elysium";
	public static final String DOWNLOADING = "Downloading the client";
	public static final String PREPARING = "Preparing the client";
	public static final String STARTING = "Starting the game";
	public static final String RUNNING = "The game is running";
	public static final String CLOSED = "The game has closed";
	public static final String FAILED_SERVER = "Could not start the game: the server could not be reached";
	public static final String FAILED_CLIENT = "Could not start the game: the client could not be prepared";

	private ElysiumMessages()
	{
	}

	/**
	 * The line shown once the server has answered.
	 */
	public static String connected(int worldId)
	{
		return worldId > 0 ? "Connected to Elysium (world " + worldId + ")" : "Connected to Elysium";
	}

	/**
	 * Every message the launcher can put on screen.
	 */
	public static List<String> all()
	{
		return Collections.unmodifiableList(Arrays.asList(
			READY,
			CONNECTING,
			DOWNLOADING,
			PREPARING,
			STARTING,
			RUNNING,
			CLOSED,
			FAILED_SERVER,
			FAILED_CLIENT,
			connected(255),
			connected(-1)
		));
	}
}
