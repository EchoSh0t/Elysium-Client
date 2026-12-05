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
import java.util.List;
import org.junit.Assert;
import org.junit.Test;

public class ElysiumMessagesTest
{
	@Test
	public void testNoMessageNamesAUrlOrAFile()
	{
		for (String message : ElysiumMessages.all())
		{
			Assert.assertFalse("A message names a URL: " + message, message.contains("http"));
			Assert.assertFalse("A message names a path: " + message, message.contains("/"));
			Assert.assertFalse("A message names a file: " + message, message.contains(".jar"));
			Assert.assertFalse("A message names a file: " + message, message.contains(".ws"));
			Assert.assertFalse("A message names a file: " + message, message.contains(".png"));
		}
	}

	/**
	 * The guard finds the messages by reflection, so this proves that every
	 * message the class holds is one the guard looks at.
	 */
	@Test
	public void testEveryMessageIsCovered() throws IllegalAccessException
	{
		List<String> all = ElysiumMessages.all();
		for (Field field : ElysiumMessages.class.getDeclaredFields())
		{
			if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class)
			{
				continue;
			}
			field.setAccessible(true);
			String message = (String) field.get(null);
			Assert.assertTrue("The message " + field.getName() + " is not covered by the guard",
				all.contains(message));
		}
	}

	@Test
	public void testConnectedNamesTheWorld()
	{
		Assert.assertEquals("Connected to Elysium (world 255)", ElysiumMessages.connected(255));
		Assert.assertEquals("Connected to Elysium", ElysiumMessages.connected(-1));
	}

	@Test
	public void testTheStepsSayWhatTheyAre()
	{
		Assert.assertEquals("Ready", ElysiumMessages.READY);
		Assert.assertEquals("Connecting to Elysium", ElysiumMessages.CONNECTING);
		Assert.assertEquals("Downloading the client", ElysiumMessages.DOWNLOADING);
		Assert.assertEquals("Preparing the client", ElysiumMessages.PREPARING);
		Assert.assertEquals("Starting the game", ElysiumMessages.STARTING);
		Assert.assertEquals("The game is running", ElysiumMessages.RUNNING);
	}
}
