/*
 * Copyright (c) 2016, 2017, 2018, 2019 FabricMC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.fabricmc.installer.ui;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Toolkit;
import java.io.IOException;
import java.net.URI;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.Reference;

public final class HelpPanel extends JPanel {
	public HelpPanel(Runnable openLegacyInstaller) {
		super(new BorderLayout());

		JPanel support = new JPanel(new GridLayout(0, 1, 0, 8));
		Icon fabricIcon = loadIcon("/icon.png");
		support.add(createSupportButton("help.documentation", fabricIcon, "https://docs.fabricmc.net/"));
		support.add(createSupportButton("help.discord", loadIcon("help/discord.png"), "https://discord.fabricmc.net/"));
		support.add(createSupportButton("help.server.download", fabricIcon, Reference.SERVER_LAUNCHER_URL));
		add(support, BorderLayout.NORTH);

		JButton legacy = new JButton(Localization.BUNDLE.getString("help.server.legacy"));
		InstallerTheme.linkButton(legacy);
		legacy.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		legacy.addActionListener(event -> openLegacyInstaller.run());

		String version = HelpPanel.class.getPackage().getImplementationVersion();
		String installerVersion = version != null ? version : "Dev build";
		JLabel versionLabel = new JLabel(installerVersion + " · Java " + System.getProperty("java.version"));
		versionLabel.setFont(versionLabel.getFont().deriveFont(11f));
		InstallerTheme.setTextColor(versionLabel, "Label", "Installer.secondaryText");

		JPanel footer = new JPanel(new BorderLayout());
		footer.add(legacy, BorderLayout.LINE_START);
		footer.add(versionLabel, BorderLayout.LINE_END);
		add(footer, BorderLayout.SOUTH);
	}

	private static Icon loadIcon(String path) {
		Image image = Toolkit.getDefaultToolkit().getImage(HelpPanel.class.getResource(path));
		return new ScaledImageIcon(image, 22);
	}

	private JButton createSupportButton(String key, Icon icon, String url) {
		JButton button = new JButton(Localization.BUNDLE.getString(key), icon);
		button.setFont(button.getFont().deriveFont(Font.BOLD, 15f));
		button.setHorizontalAlignment(SwingConstants.LEADING);
		button.setIconTextGap(8);
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		button.addActionListener(event -> openWebsite(url));
		return button;
	}

	private void openWebsite(String url) {
		try {
			Desktop.getDesktop().browse(URI.create(url));
		} catch (IOException | UnsupportedOperationException | SecurityException e) {
			JOptionPane.showMessageDialog(this, Localization.BUNDLE.getString("prompt.error.link") + "\n" + url);
		}
	}
}
