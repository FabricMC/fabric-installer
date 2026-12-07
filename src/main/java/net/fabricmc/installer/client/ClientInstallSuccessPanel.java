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

package net.fabricmc.installer.client;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Image;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.event.HyperlinkEvent;

import net.fabricmc.installer.ui.InstallerTheme;
import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.Reference;

final class ClientInstallSuccessPanel extends JPanel {
	ClientInstallSuccessPanel(Image iconImage, String loaderVersion, String gameVersion, Path modsDirectory) {
		super(new BorderLayout(0, 8));
		setOpaque(false);

		Image logo = iconImage.getScaledInstance(48, 48, Image.SCALE_SMOOTH);
		add(new JLabel(new ImageIcon(logo), JLabel.CENTER), BorderLayout.NORTH);

		JLabel linkError = new JLabel(Localization.BUNDLE.getString("prompt.error.link"), JLabel.CENTER);
		InstallerTheme.setTextColor(linkError, "Label", "Installer.error");
		linkError.setVisible(false);
		add(linkError, BorderLayout.SOUTH);
		JEditorPane pane = createMessagePane(loaderVersion, gameVersion, modsDirectory, exception -> {
			exception.printStackTrace();
			linkError.setVisible(true);
		});
		add(pane, BorderLayout.CENTER);
	}

	private static JEditorPane createMessagePane(String loaderVersion, String gameVersion, Path modsDirectory, Consumer<Throwable> onError) {
		URI modsUri = URI.create(modsDirectory.toUri().toASCIIString());
		String message = MessageFormat.format(Localization.BUNDLE.getString("prompt.install.successful"), loaderVersion, gameVersion, Reference.FABRIC_API_URL);
		// Swing's accessible hyperlink action requires a URL protocol it can resolve.
		String modsHref = modsUri.toString().replace("&", "&amp;");
		message = message.replace("href=\"fabric://mods\"", "href=\"" + modsHref + "\"");
		JEditorPane pane = InstallerTheme.messagePane("<div align=\"center\">" + message + "</div>");
		pane.setBorder(BorderFactory.createEmptyBorder());
		pane.addHyperlinkListener(event -> {
			if (event.getEventType() != HyperlinkEvent.EventType.ACTIVATED) {
				return;
			}

			try {
				URI target = event.getURL().toURI();

				if (modsUri.equals(target)) {
					Desktop.getDesktop().open(Files.createDirectories(modsDirectory).toFile());
				} else if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
					Desktop.getDesktop().browse(target);
				} else {
					throw new UnsupportedOperationException("Failed to open " + target);
				}
			} catch (Exception e) {
				onError.accept(e);
			}
		});

		updateMessageSize(pane);
		pane.addPropertyChangeListener("UI", event -> updateMessageSize(pane));
		return pane;
	}

	private static void updateMessageSize(JEditorPane pane) {
		int textWidth = 450;
		pane.setPreferredSize(null);
		pane.setSize(textWidth, Short.MAX_VALUE);
		pane.setPreferredSize(new Dimension(textWidth, pane.getPreferredSize().height));
	}
}
