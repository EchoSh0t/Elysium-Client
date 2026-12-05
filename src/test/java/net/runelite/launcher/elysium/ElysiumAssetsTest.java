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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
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

	/**
	 * An image of the right size that shows nothing would still pass a check on
	 * its dimensions, so the pixels are counted as well.
	 */
	private static void assertHasContent(BufferedImage image, String name)
	{
		int visible = 0;
		Set<Integer> colours = new HashSet<>();
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				int argb = image.getRGB(x, y);
				if ((argb >>> 24) > 0)
				{
					visible++;
					colours.add(argb);
				}
			}
		}
		Assert.assertTrue(name + " is empty", visible > 0);
		Assert.assertTrue(name + " is a flat colour", colours.size() > 1);
	}

	@Test
	public void testTheIconIsThere() throws IOException
	{
		BufferedImage icon = read("elysium_128.png");
		Assert.assertEquals(128, icon.getWidth());
		Assert.assertEquals(128, icon.getHeight());
		assertHasContent(icon, "The icon");
	}

	@Test
	public void testTheWordmarkIsThere() throws IOException
	{
		BufferedImage logo = read("elysium_logo.png");
		Assert.assertEquals(600, logo.getWidth());
		Assert.assertEquals(380, logo.getHeight());
		assertHasContent(logo, "The wordmark");
	}

	@Test
	public void testTheSplashIsThere() throws IOException
	{
		BufferedImage splash = read("elysium_splash.png");
		Assert.assertEquals(200, splash.getWidth());
		Assert.assertEquals(200, splash.getHeight());
		assertHasContent(splash, "The splash");
	}
}
