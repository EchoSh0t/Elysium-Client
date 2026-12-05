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

import java.util.ArrayList;
import java.util.List;
import org.junit.Assert;
import org.junit.Test;

public class ElysiumClientDownloadProgressTest
{
	private static final class Recorder implements ElysiumClient.Progress
	{
		private final List<String> statuses = new ArrayList<>();
		private final List<int[]> fractions = new ArrayList<>();

		@Override
		public void status(String message)
		{
			statuses.add(message);
		}

		@Override
		public void fraction(int done, int total)
		{
			fractions.add(new int[]{done, total});
		}
	}

	@Test
	public void testEachArtifactCountsUp()
	{
		Recorder recorder = new Recorder();
		ElysiumClient.DownloadProgress download = new ElysiumClient.DownloadProgress(recorder, 3);

		download.artifact();
		download.artifact();
		download.artifact();

		Assert.assertEquals(3, recorder.fractions.size());
		Assert.assertArrayEquals(new int[]{1, 3}, recorder.fractions.get(0));
		Assert.assertArrayEquals(new int[]{2, 3}, recorder.fractions.get(1));
		Assert.assertArrayEquals(new int[]{3, 3}, recorder.fractions.get(2));
	}

	@Test
	public void testTheStepIsNamed()
	{
		Recorder recorder = new Recorder();
		ElysiumClient.DownloadProgress download = new ElysiumClient.DownloadProgress(recorder, 2);

		download.status(ElysiumMessages.DOWNLOADING);

		Assert.assertEquals(1, recorder.statuses.size());
		Assert.assertEquals(ElysiumMessages.DOWNLOADING, recorder.statuses.get(0));
	}

	@Test
	public void testNothingIsReportedBeforeAnArtifactIsFetched()
	{
		Recorder recorder = new Recorder();
		ElysiumClient.DownloadProgress download = new ElysiumClient.DownloadProgress(recorder, 2);

		Assert.assertEquals(0, recorder.fractions.size());
	}
}
