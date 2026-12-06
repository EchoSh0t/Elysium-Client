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

import java.awt.BorderLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import lombok.extern.slf4j.Slf4j;
import net.runelite.launcher.LauncherProperties;
import net.runelite.launcher.LinkBrowser;
import net.runelite.launcher.SplashScreen;

/**
 * The Elysium launcher.
 *
 * <p>It has two modes. The window is what a player sees: the wordmark, a play
 * button and a progress bar. {@code --play} skips the window and starts the
 * client straight away, which is what the packaging and the smoke test use.
 *
 * <p>The server is compiled into the build. There is no way to point the
 * launcher somewhere else.
 */
@Slf4j
public final class ElysiumHub
{
	private static final int WINDOW_WIDTH = 520;
	private static final int WINDOW_HEIGHT = 420;
	private static final int LOGO_WIDTH = 300;
	private static final int LOGO_HEIGHT = 190;
	private static final int SPLASH_MILLIS = 1200;

	private final Path workDir;

	private JButton playButton;
	private JProgressBar progressBar;
	private JLabel statusLabel;

	ElysiumHub(Path workDir)
	{
		this.workDir = workDir;
	}

	/**
	 * What the command line asked for.
	 */
	static final class Options
	{
		final boolean play;
		final boolean help;

		Options(boolean play, boolean help)
		{
			this.play = play;
			this.help = help;
		}
	}

	/**
	 * Reads the command line. An argument that is not a known flag is ignored,
	 * so a server address cannot be given at runtime.
	 */
	static Options parseArgs(String[] args)
	{
		boolean play = false;
		boolean help = false;
		for (String arg : args)
		{
			if ("--play".equals(arg))
			{
				play = true;
			}
			else if ("--help".equals(arg) || "-h".equals(arg))
			{
				help = true;
			}
		}
		return new Options(play, help);
	}

	public static void main(String[] args)
	{
		// The menu bar and the app switcher take the name of the application
		// from the class the program starts from, which would be ElysiumHub.
		System.setProperty("apple.awt.application.name", "Elysium");

		Options options = parseArgs(args);

		if (options.help)
		{
			System.out.println("Usage: Elysium [--play]");
			return;
		}

		Path workDir = ElysiumClient.defaultWorkDir();
		ElysiumHub hub = new ElysiumHub(workDir);

		if (options.play)
		{
			System.exit(hub.play(new ConsoleProgress()));
		}

		if (!GraphicsEnvironment.isHeadless())
		{
			SplashScreen.init();
		}
		SwingUtilities.invokeLater(hub::show);
	}

	private static final class ConsoleProgress implements ElysiumClient.Progress
	{
		private String message = "";

		@Override
		public void status(String message)
		{
			this.message = message;
			System.out.println(message);
		}

		@Override
		public void fraction(int done, int total)
		{
			System.out.println(message + " (" + done + " of " + total + ")");
		}
	}

	private void show()
	{
		try
		{
			UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
		}
		catch (Exception ignored)
		{
		}

		JFrame frame = new JFrame(ElysiumMessages.WINDOW_TITLE);
		frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
		frame.setIconImage(ElysiumHubTheme.load(LauncherProperties.getRuneLite128()));
		frame.setContentPane(buildContent());
		frame.setResizable(false);
		frame.pack();
		frame.setSize(WINDOW_WIDTH, WINDOW_HEIGHT);
		frame.setLocationRelativeTo(null);

		// The wordmark splash comes first. The splash is disposed on the event
		// thread ahead of the window, so the two never sit on top of each other.
		Timer splash = new Timer(SPLASH_MILLIS, e ->
		{
			SplashScreen.stop();
			SwingUtilities.invokeLater(() -> frame.setVisible(true));
		});
		splash.setRepeats(false);
		splash.start();
	}

	private JPanel buildContent()
	{
		JPanel root = ElysiumHubTheme.background();
		root.setLayout(new BorderLayout());
		root.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));

		JPanel centre = new JPanel(new GridBagLayout());
		centre.setOpaque(false);

		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;

		BufferedImage logo = ElysiumHubTheme.load(LauncherProperties.getLogo());
		c.gridy = 0;
		centre.add(ElysiumHubTheme.wordmark(logo, LOGO_WIDTH, LOGO_HEIGHT), c);

		playButton = ElysiumHubTheme.playButton(ElysiumMessages.PLAY);
		playButton.addActionListener(e -> onPlay());
		c.gridy = 1;
		c.insets = new Insets(18, 0, 0, 0);
		centre.add(playButton, c);

		c.gridy = 2;
		c.insets = new Insets(10, 0, 0, 0);
		centre.add(buildRegisterRow(), c);

		progressBar = ElysiumHubTheme.progressBar();
		c.gridy = 3;
		c.insets = new Insets(22, 0, 0, 0);
		centre.add(progressBar, c);

		statusLabel = new JLabel(ElysiumMessages.READY);
		statusLabel.setForeground(ElysiumHubTheme.TEXT_DIM);
		statusLabel.setFont(statusLabel.getFont().deriveFont(11.5f));
		statusLabel.setHorizontalAlignment(JLabel.LEFT);
		c.gridy = 4;
		c.insets = new Insets(8, 0, 0, 0);
		centre.add(statusLabel, c);

		root.add(centre, BorderLayout.CENTER);
		return root;
	}

	private JPanel buildRegisterRow()
	{
		JPanel row = new JPanel(new GridBagLayout());
		row.setOpaque(false);

		JLabel prompt = new JLabel(ElysiumMessages.NEED_ACCOUNT);
		prompt.setForeground(ElysiumHubTheme.TEXT_DIM);

		JButton register = ElysiumHubTheme.linkButton(ElysiumMessages.REGISTER);
		register.addActionListener(e -> LinkBrowser.browse(LauncherProperties.getRegisterLink()));

		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.anchor = GridBagConstraints.CENTER;
		row.add(prompt, c);
		c.gridx = 1;
		c.insets = new Insets(0, 6, 0, 0);
		row.add(register, c);
		return row;
	}

	private void onPlay()
	{
		playButton.setEnabled(false);
		statusLabel.setText(ElysiumMessages.CONNECTING);
		progressBar.setIndeterminate(true);

		Thread worker = new Thread(() ->
		{
			int exit = play(new WindowProgress());
			SwingUtilities.invokeLater(() ->
			{
				playButton.setEnabled(true);
				if (exit != 0 && ElysiumMessages.RUNNING.equals(statusLabel.getText()))
				{
					statusLabel.setText(ElysiumMessages.CLOSED);
				}
			});
		}, "elysium-play");
		worker.setDaemon(true);
		worker.start();
	}

	private int play(ElysiumClient.Progress progress)
	{
		progress.status(ElysiumMessages.CONNECTING);

		ElysiumServer server;
		try
		{
			server = ElysiumServer.discover(LauncherProperties.getServer());
		}
		catch (IOException e)
		{
			log.warn("Could not reach the Elysium server", e);
			progress.status(ElysiumMessages.FAILED_SERVER);
			return 1;
		}

		progress.status(ElysiumMessages.connected(server.getWorldId()));

		try
		{
			ElysiumClient client = new ElysiumClient(workDir);
			ElysiumClient.Launch launch = client.prepare(server, progress);
			Process process = client.launch(launch, progress);
			progress.status(ElysiumMessages.RUNNING);
			return ElysiumClient.waitFor(process);
		}
		catch (IOException e)
		{
			log.warn("Could not start the Elysium client", e);
			progress.status(ElysiumMessages.FAILED_CLIENT);
			return 1;
		}
	}

	/**
	 * Feeds the launcher's progress into the window.
	 */
	private final class WindowProgress implements ElysiumClient.Progress
	{
		@Override
		public void status(String message)
		{
			SwingUtilities.invokeLater(() ->
			{
				statusLabel.setText(message);
				if (ElysiumMessages.RUNNING.equals(message))
				{
					progressBar.setIndeterminate(false);
					progressBar.setMaximum(1);
					progressBar.setValue(1);
				}
				else if (ElysiumMessages.FAILED_SERVER.equals(message) || ElysiumMessages.FAILED_CLIENT.equals(message))
				{
					progressBar.setIndeterminate(false);
					progressBar.setMaximum(1);
					progressBar.setValue(0);
				}
				else
				{
					progressBar.setIndeterminate(true);
				}
			});
		}

		@Override
		public void fraction(int done, int total)
		{
			SwingUtilities.invokeLater(() ->
			{
				progressBar.setIndeterminate(false);
				progressBar.setMaximum(total);
				progressBar.setValue(done);
			});
		}
	}
}
