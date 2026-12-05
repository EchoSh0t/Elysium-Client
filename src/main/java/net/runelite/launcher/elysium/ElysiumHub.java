/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import com.google.gson.Gson;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Elysium launcher.
 *
 * <p>It has two modes. The window is what a player sees: a server field and a play
 * button. {@code --play} skips the window and starts the client straight away, which
 * is what the packaging and the smoke test use.
 */
public final class ElysiumHub
{
	private static final String SETTINGS_FILE = "elysium.json";
	private static final String DEFAULT_SERVER = "https://play.elysiumrs.com";
	private static final Logger logger = LoggerFactory.getLogger(ElysiumHub.class);

	private final Path workDir;
	private final Path settingsFile;

	private JTextField serverField;
	private JTextArea statusArea;
	private JButton playButton;

	private ElysiumHub(Path workDir)
	{
		this.workDir = workDir;
		this.settingsFile = workDir.resolve(SETTINGS_FILE);
	}

	public static void main(String[] args)
	{
		String server = null;
		boolean play = false;

		for (int i = 0; i < args.length; i++)
		{
			switch (args[i])
			{
				case "--play":
					play = true;
					break;
				case "--server":
					if (i + 1 < args.length)
					{
						server = args[++i];
					}
					break;
				case "--help":
					System.out.println("Usage: Elysium [--play] [--server <url>]");
					return;
				default:
					if (server == null && args[i].startsWith("http"))
					{
						server = args[i];
					}
					break;
			}
		}

		Path workDir = ElysiumClient.defaultWorkDir();
		ElysiumHub hub = new ElysiumHub(workDir);

		if (play)
		{
			String target = server != null ? server : hub.readSettings().server;
			System.exit(hub.play(target, message -> System.out.println(message)));
		}

		SwingUtilities.invokeLater(() -> hub.show());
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

		JFrame frame = new JFrame("Elysium");
		frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
		frame.setContentPane(buildContent());
		frame.setMinimumSize(new Dimension(560, 320));
		frame.pack();
		frame.setLocationRelativeTo(null);
		frame.setVisible(true);
	}

	private JPanel buildContent()
	{
		JPanel root = new JPanel(new BorderLayout(12, 12));
		root.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

		JPanel top = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(4, 4, 4, 4);
		c.gridx = 0;
		c.gridy = 0;
		c.anchor = GridBagConstraints.WEST;
		top.add(new JLabel("Server:"), c);
		c.gridx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;
		serverField = new JTextField(readSettings().server, 32);
		top.add(serverField, c);

		JPanel buttons = new JPanel();
		buttons.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));
		playButton = new JButton("Play");
		playButton.addActionListener(e -> onPlay());
		buttons.add(playButton);

		JPanel header = new JPanel(new BorderLayout());
		header.add(top, BorderLayout.CENTER);
		header.add(buttons, BorderLayout.SOUTH);

		JLabel heading = new JLabel("Elysium");
		heading.setFont(heading.getFont().deriveFont(Font.BOLD, 22f));

		statusArea = new JTextArea();
		statusArea.setEditable(false);
		statusArea.setLineWrap(true);
		statusArea.setWrapStyleWord(true);

		root.add(heading, BorderLayout.NORTH);
		root.add(header, BorderLayout.CENTER);
		root.add(new JScrollPane(statusArea), BorderLayout.SOUTH);
		return root;
	}

	private void onPlay()
	{
		String entered = serverField.getText().trim();
		final String server = entered.isEmpty() ? DEFAULT_SERVER : entered;
		playButton.setEnabled(false);
		statusArea.setText("");

		Thread worker = new Thread(() ->
		{
			int exit = play(server, message ->
			{
				SwingUtilities.invokeLater(() -> statusArea.append(message + "\n"));
			});
			SwingUtilities.invokeLater(() ->
			{
				playButton.setEnabled(true);
				if (exit != 0)
				{
					statusArea.append("The client stopped with exit code " + exit + ".\n");
				}
			});
		}, "elysium-play");
		worker.setDaemon(true);
		worker.start();
	}

	private int play(String serverUrl, ElysiumClient.Progress progress)
	{
		progress.status(ElysiumMessages.CONNECTING);

		ElysiumServer server;
		try
		{
			server = ElysiumServer.discover(serverUrl);
		}
		catch (IOException e)
		{
			logger.warn("Could not reach the Elysium server", e);
			progress.status(ElysiumMessages.FAILED_SERVER);
			return 1;
		}

		progress.status(ElysiumMessages.connected(server.getWorldId()));

		try
		{
			writeSettings(server.getBaseUrl());

			ElysiumClient client = new ElysiumClient(workDir);
			ElysiumClient.Launch launch = client.prepare(server, progress);
			Process process = client.launch(launch, progress);
			return ElysiumClient.waitFor(process);
		}
		catch (IOException e)
		{
			logger.warn("Could not start the Elysium client", e);
			progress.status(ElysiumMessages.FAILED_CLIENT);
			return 1;
		}
	}

	private Settings readSettings()
	{
		Settings settings = new Settings();
		settings.server = DEFAULT_SERVER;
		if (Files.isRegularFile(settingsFile))
		{
			try (Reader reader = Files.newBufferedReader(settingsFile, StandardCharsets.UTF_8))
			{
				Settings loaded = new Gson().fromJson(reader, Settings.class);
				if (loaded != null && loaded.server != null && !loaded.server.isEmpty())
				{
					settings.server = loaded.server;
				}
			}
			catch (Exception ignored)
			{
			}
		}
		return settings;
	}

	private void writeSettings(String server)
	{
		try
		{
			Files.createDirectories(settingsFile.getParent());
			Settings settings = new Settings();
			settings.server = server;
			try (Writer writer = Files.newBufferedWriter(settingsFile, StandardCharsets.UTF_8))
			{
				new Gson().toJson(settings, writer);
			}
		}
		catch (IOException ignored)
		{
		}
	}

	private static final class Settings
	{
		private String server;
	}
}
