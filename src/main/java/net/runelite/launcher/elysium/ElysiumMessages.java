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

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Every string the launcher puts in front of a player.
 *
 * <p>They live in one place so that they can be read at a glance, and so that
 * the test can prove that none of them names a server, a file or a URL. A
 * message that is built rather than written out is built from these constants,
 * so the guard still covers it. The name of the launcher itself comes from the
 * build rather than from here. The detail of a failure belongs in the log, not
 * in the window.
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
	public static final String CONNECTED = "Connected to Elysium";
	public static final String CONNECTED_WORLD = "Connected to Elysium (world %d)";
	public static final String WINDOW_TITLE = "Elysium";
	public static final String PLAY = "Play";
	public static final String NEED_ACCOUNT = "Need an account?";
	public static final String REGISTER = "Register";
	public static final String LOADING = "Loading";

	private ElysiumMessages()
	{
	}

	/**
	 * The line shown once the server has answered.
	 */
	public static String connected(int worldId)
	{
		return worldId > 0 ? String.format(CONNECTED_WORLD, worldId) : CONNECTED;
	}

	/**
	 * Every message the launcher can put on screen.
	 *
	 * <p>The messages are found by reflection rather than written out, so that a
	 * message added to this class cannot be left out of the test that proves
	 * that none of them names a server, a file or a URL.
	 */
	public static List<String> all()
	{
		List<Field> fields = new ArrayList<>();
		for (Field field : ElysiumMessages.class.getDeclaredFields())
		{
			if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class)
			{
				fields.add(field);
			}
		}
		fields.sort(Comparator.comparing(Field::getName));

		List<String> messages = new ArrayList<>();
		for (Field field : fields)
		{
			try
			{
				field.setAccessible(true);
				messages.add((String) field.get(null));
			}
			catch (IllegalAccessException e)
			{
				throw new IllegalStateException("The message " + field.getName() + " cannot be read", e);
			}
		}
		messages.add(connected(255));
		messages.add(connected(-1));
		return Collections.unmodifiableList(messages);
	}
}
