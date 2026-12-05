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

import java.io.IOException;
import java.io.StringReader;
import java.util.Map;
import org.junit.Assert;
import org.junit.Test;

public class ElysiumServerConfigTest
{
	@Test
	public void testAParameterKeepsItsNumber() throws IOException
	{
		Map<String, String> config = ElysiumServer.parse(new StringReader("param=12=255"));
		Assert.assertEquals("255", config.get("param=12"));
	}

	@Test
	public void testAModulusKeepsEveryDigit() throws IOException
	{
		String modulus = modulus();
		Map<String, String> config = ElysiumServer.parse(new StringReader("elysium_modulus=" + modulus));
		Assert.assertEquals(modulus, config.get("elysium_modulus"));
	}

	@Test
	public void testACodebaseKeepsItsUrl() throws IOException
	{
		Map<String, String> config = ElysiumServer.parse(new StringReader("codebase=https://play.elysiumrs.com/"));
		Assert.assertEquals("https://play.elysiumrs.com/", config.get("codebase"));
	}

	@Test
	public void testAnAdvertUrlKeepsEveryEqualsSign() throws IOException
	{
		Map<String, String> config = ElysiumServer.parse(
			new StringReader("adverturl=http://www.runescape.com/g=oldscape/bare_advert.ws"));
		Assert.assertEquals("http://www.runescape.com/g=oldscape/bare_advert.ws", config.get("adverturl"));
	}

	@Test
	public void testALanguageLineKeepsItsValue() throws IOException
	{
		Map<String, String> config = ElysiumServer.parse(new StringReader("msg=lang0=English"));
		Assert.assertEquals("lang0=English", config.get("msg"));
	}

	@Test
	public void testALineWithoutAnEqualsSignIsIgnored() throws IOException
	{
		Map<String, String> config = ElysiumServer.parse(new StringReader("!codepage=1252\nnonsense\n"));
		Assert.assertEquals("1252", config.get("!codepage"));
		Assert.assertEquals(1, config.size());
	}

	@Test
	public void testTheWorldIdIsRead() throws IOException
	{
		Map<String, String> config = ElysiumServer.parse(new StringReader("param=12=255"));
		Assert.assertEquals(255, ElysiumServer.worldId(config));
	}

	@Test
	public void testAServerWithoutAWorldIdReadsAsNone() throws IOException
	{
		Map<String, String> config = ElysiumServer.parse(new StringReader("codebase=https://play.elysiumrs.com/"));
		Assert.assertEquals(-1, ElysiumServer.worldId(config));
	}

	private static String modulus()
	{
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < 32; i++)
		{
			sb.append("ac3f3d00");
		}
		return sb.toString();
	}
}
