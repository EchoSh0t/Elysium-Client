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

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;

/**
 * The colours and the painted parts of the Elysium launcher window.
 *
 * <p>The palette is the website's: the night backgrounds, the star blues and
 * the mist text. Everything is drawn rather than taken from the look and feel,
 * so the window looks the same on every platform.
 */
public final class ElysiumHubTheme
{
	public static final Color BACKGROUND = new Color(0x05, 0x07, 0x0f);
	public static final Color TRACK = new Color(0x15, 0x1d, 0x36);
	public static final Color ACCENT = new Color(0x74, 0xa2, 0xf2);
	public static final Color ACCENT_DARK = new Color(0x3a, 0x55, 0x94);
	public static final Color TEXT = new Color(0xe4, 0xeb, 0xf8);
	public static final Color TEXT_DIM = new Color(0x9b, 0xa8, 0xc6);

	private static final String RESOURCE_ROOT = "/net/runelite/launcher/";
	private static final int GLOW_ALPHA = 0x33;
	private static final int BUTTON_HEIGHT = 40;

	/** The corner radius, in pixels. */
	private static final int BUTTON_CORNER_RADIUS = 6;

	private ElysiumHubTheme()
	{
	}

	/**
	 * Reads an image out of the launcher's own resources.
	 */
	public static BufferedImage load(String name)
	{
		try (InputStream in = ElysiumHubTheme.class.getResourceAsStream(RESOURCE_ROOT + name))
		{
			if (in == null)
			{
				throw new IllegalStateException("The launcher is missing " + name);
			}
			return ImageIO.read(in);
		}
		catch (IOException e)
		{
			throw new IllegalStateException("Could not read " + name, e);
		}
	}

	/**
	 * The panel the window sits on: the night background with a glow behind the
	 * wordmark.
	 */
	public static JPanel background()
	{
		JPanel panel = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(BACKGROUND);
				g2.fillRect(0, 0, getWidth(), getHeight());
				g2.setPaint(new RadialGradientPaint(
					new Point2D.Float(getWidth() / 2f, 0f),
					Math.max(1f, getWidth() / 1.8f),
					new float[]{0f, 1f},
					new Color[]{new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), GLOW_ALPHA),
						new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0)}));
				g2.fillRect(0, 0, getWidth(), getHeight());
				g2.dispose();
			}
		};
		panel.setOpaque(true);
		panel.setBackground(BACKGROUND);
		return panel;
	}

	public static JLabel wordmark(BufferedImage image, int width, int height)
	{
		JLabel label = new JLabel(new ImageIcon(
			image.getScaledInstance(width, height, Image.SCALE_SMOOTH)));
		label.setHorizontalAlignment(JLabel.CENTER);
		return label;
	}

	/**
	 * The Play button: a filled gradient with a soft glow.
	 */
	public static JButton playButton(String text)
	{
		class PaintButton extends JButton
		{
			boolean hovered;
			boolean pressed;

			PaintButton(String text)
			{
				super(text);
			}

			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				int width = getWidth();
				int height = getHeight();
				g2.setColor(new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0x55));
				g2.fill(new RoundRectangle2D.Float(-2, -2, width + 4, height + 4, 16, 16));
				Color top = pressed ? ACCENT_DARK.brighter() : hovered ? ACCENT.brighter() : ACCENT;
				Color bottom = pressed ? ACCENT_DARK.darker() : ACCENT_DARK;
				g2.setPaint(new GradientPaint(0, 0, top, 0, height, bottom));
				g2.fill(new RoundRectangle2D.Float(0, 0, width, height,
					BUTTON_CORNER_RADIUS * 2, BUTTON_CORNER_RADIUS * 2));
				g2.dispose();
				super.paintComponent(g);
			}
		}

		PaintButton button = new PaintButton(text);
		button.setContentAreaFilled(false);
		button.setBorderPainted(false);
		button.setOpaque(false);
		button.setFocusPainted(false);
		button.setForeground(TEXT);
		button.setFont(button.getFont().deriveFont(Font.BOLD, 13f));
		button.setPreferredSize(new Dimension(0, BUTTON_HEIGHT));
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		button.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				PaintButton source = (PaintButton) e.getSource();
				source.hovered = true;
				source.repaint();
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				PaintButton source = (PaintButton) e.getSource();
				source.hovered = false;
				source.pressed = false;
				source.repaint();
			}

			@Override
			public void mousePressed(MouseEvent e)
			{
				PaintButton source = (PaintButton) e.getSource();
				source.pressed = true;
				source.repaint();
			}

			@Override
			public void mouseReleased(MouseEvent e)
			{
				PaintButton source = (PaintButton) e.getSource();
				source.pressed = false;
				source.repaint();
			}
		});
		return button;
	}

	public static JButton linkButton(String text)
	{
		JButton button = new JButton("<html><u>" + text + "</u></html>");
		button.setContentAreaFilled(false);
		button.setBorderPainted(false);
		button.setOpaque(false);
		button.setFocusPainted(false);
		button.setBorder(null);
		button.setMargin(new Insets(0, 0, 0, 0));
		button.setForeground(new Color(0xb4, 0xcf, 0xff));
		button.setFont(button.getFont().deriveFont(12f));
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		return button;
	}

	/**
	 * The progress bar: a rounded track with a gradient fill.
	 *
	 * <p>The bar repaints itself while it is indeterminate, because the
	 * look and feel animates an indeterminate bar whether or not it is drawn.
	 */
	public static JProgressBar progressBar()
	{
		JProgressBar bar = new JProgressBar()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				int width = getWidth();
				int height = getHeight();
				g2.setColor(TRACK);
				g2.fillRoundRect(0, 0, width, height, height, height);
				if (isIndeterminate())
				{
					int band = Math.max(height * 2, width / 3);
					int x = (int) (System.currentTimeMillis() / 40 % (width + band)) - band;
					g2.setPaint(new GradientPaint(x, 0, new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0),
						x + band, 0, new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0xcc)));
					g2.fillRoundRect(x, 0, band, height, height, height);
				}
				else if (getValue() > 0)
				{
					int filled = (int) Math.round(width * (getValue() / (double) Math.max(1, getMaximum())));
					g2.setPaint(new GradientPaint(0, 0, ACCENT, width, 0, ACCENT_DARK));
					g2.fillRoundRect(0, 0, Math.max(filled, height), height, height, height);
				}
				g2.dispose();
			}
		};
		bar.setOpaque(false);
		bar.setBorderPainted(false);
		bar.setMaximum(1);
		bar.setValue(0);
		bar.setPreferredSize(new Dimension(0, 6));
		return bar;
	}
}
