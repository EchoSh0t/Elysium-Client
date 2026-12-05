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
package net.runelite.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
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

	@Test
	public void testThereIsNoDiscordInvite() throws IOException
	{
		Properties properties = new Properties();
		try (InputStream in = LauncherProperties.class.getResourceAsStream("launcher.properties"))
		{
			properties.load(in);
		}
		Assert.assertNull("The launcher still holds a Discord invite",
			properties.getProperty("runelite.discord.invite"));
	}
}
