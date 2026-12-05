/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import org.junit.Assert;
import org.junit.Test;

public class ElysiumHubOptionsTest
{
	@Test
	public void testPlayIsRecognised()
	{
		Assert.assertTrue(ElysiumHub.parseArgs(new String[]{"--play"}).play);
	}

	@Test
	public void testHelpIsRecognised()
	{
		Assert.assertTrue(ElysiumHub.parseArgs(new String[]{"--help"}).help);
	}

	@Test
	public void testAShortHelpFlagIsRecognised()
	{
		Assert.assertTrue(ElysiumHub.parseArgs(new String[]{"-h"}).help);
	}

	@Test
	public void testPlaySurvivesAServerArgument()
	{
		ElysiumHub.Options options = ElysiumHub.parseArgs(new String[]{"--play", "--server", "http://127.0.0.1:9"});
		Assert.assertTrue(options.play);
		Assert.assertFalse(options.help);
	}

	@Test
	public void testAServerArgumentIsIgnored()
	{
		ElysiumHub.Options options = ElysiumHub.parseArgs(new String[]{"--server", "http://127.0.0.1:9"});
		Assert.assertFalse(options.play);
		Assert.assertFalse(options.help);
	}

	@Test
	public void testABareAddressIsIgnored()
	{
		ElysiumHub.Options options = ElysiumHub.parseArgs(new String[]{"http://127.0.0.1:9"});
		Assert.assertFalse(options.play);
		Assert.assertFalse(options.help);
	}
}
