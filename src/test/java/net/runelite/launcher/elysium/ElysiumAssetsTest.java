/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.Assert;
import org.junit.Test;

public class ElysiumAssetsTest
{
	private static BufferedImage read(String name) throws IOException
	{
		try (InputStream in = ElysiumAssetsTest.class.getResourceAsStream("/net/runelite/launcher/" + name))
		{
			Assert.assertNotNull("The launcher is missing " + name, in);
			return ImageIO.read(in);
		}
	}

	@Test
	public void testTheIconIsThere() throws IOException
	{
		BufferedImage icon = read("elysium_128.png");
		Assert.assertEquals(128, icon.getWidth());
		Assert.assertEquals(128, icon.getHeight());
	}

	@Test
	public void testTheWordmarkIsThere() throws IOException
	{
		BufferedImage logo = read("elysium_logo.png");
		Assert.assertEquals(600, logo.getWidth());
		Assert.assertEquals(380, logo.getHeight());
	}

	@Test
	public void testTheSplashIsThere() throws IOException
	{
		BufferedImage splash = read("elysium_splash.png");
		Assert.assertEquals(200, splash.getWidth());
		Assert.assertEquals(200, splash.getHeight());
	}
}
