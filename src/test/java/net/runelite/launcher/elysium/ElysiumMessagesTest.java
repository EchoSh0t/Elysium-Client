/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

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
