/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher;

import org.junit.Assert;
import org.junit.Test;

public class LauncherPropertiesTest
{
	@Test
	public void testServerIsCompiledIn()
	{
		String server = LauncherProperties.getServer();
		Assert.assertNotNull("The launcher has no server address", server);
		Assert.assertFalse("The launcher has an empty server address", server.trim().isEmpty());
		Assert.assertTrue("The server address is not a URL: " + server,
			server.startsWith("http://") || server.startsWith("https://"));
	}

	@Test
	public void testRegisterLinkIsCompiledIn()
	{
		String link = LauncherProperties.getRegisterLink();
		Assert.assertNotNull("The launcher has no registration link", link);
		Assert.assertTrue("The registration link is not a URL: " + link,
			link.startsWith("https://"));
		Assert.assertTrue("The registration link does not point at the register page: " + link,
			link.endsWith("/register"));
	}

	@Test
	public void testWebsiteIsTheLiveSite()
	{
		Assert.assertEquals("elysiumrs.com", LauncherProperties.getWebsite());
	}
}
