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
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Image;
import java.awt.Window;
import java.net.URI;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.KeyStroke;
import javax.swing.LayoutFocusTraversalPolicy;
import javax.swing.event.HyperlinkEvent;

import net.fabricmc.installer.InstallerGui;
import net.fabricmc.installer.ui.InstallerTheme;
import net.fabricmc.installer.util.Reference;
import net.fabricmc.installer.util.Utils;

final class ClientInstallSuccessDialog extends JDialog {
	ClientInstallSuccessDialog(InstallerGui owner, String loaderVersion, String gameVersion, Path modsDirectory) {
		super(owner, Utils.BUNDLE.getString("prompt.install.successful.title"), true);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		setResizable(false);

		JPanel body = new JPanel(new BorderLayout(16, 8));
		Image iconImage = owner.getIconImage().getScaledInstance(40, 40, Image.SCALE_SMOOTH);
		body.add(new JLabel(new ImageIcon(iconImage)), BorderLayout.LINE_START);

		JLabel linkError = new JLabel(Utils.BUNDLE.getString("prompt.error.link"));
		InstallerTheme.setTextColor(linkError, "Label", "Installer.error");
		linkError.setVisible(false);
		body.add(linkError, BorderLayout.SOUTH);
		JEditorPane pane = createMessagePane(loaderVersion, gameVersion, modsDirectory, exception -> {
			exception.printStackTrace();
			linkError.setVisible(true);
			pack();
		});
		body.add(pane, BorderLayout.CENTER);

		JButton done = new JButton(Utils.BUNDLE.getString("progress.done"));
		InstallerTheme.primaryButton(done);
		done.addActionListener(event -> dispose());

		JPanel footer = new JPanel(new BorderLayout(0, 12));
		footer.add(new JSeparator(), BorderLayout.NORTH);
		footer.add(done, BorderLayout.LINE_END);

		JPanel content = new JPanel(new BorderLayout(0, 18));
		content.setBorder(BorderFactory.createEmptyBorder(20, 24, 16, 24));
		content.add(body, BorderLayout.CENTER);
		content.add(footer, BorderLayout.PAGE_END);
		setContentPane(content);

		getRootPane().setDefaultButton(done);
		getRootPane().registerKeyboardAction(event -> dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
		setFocusTraversalPolicy(new LayoutFocusTraversalPolicy() {
			@Override
			public Component getInitialComponent(Window window) {
				return done;
			}
		});
		pack();
		setLocationRelativeTo(owner);
	}

	private static JEditorPane createMessagePane(String loaderVersion, String gameVersion, Path modsDirectory, Consumer<Throwable> onError) {
		URI modsUri = URI.create(modsDirectory.toUri().toASCIIString());
		String message = MessageFormat.format(Utils.BUNDLE.getString("prompt.install.successful"), loaderVersion, gameVersion, Reference.FABRIC_API_URL);
		// Swing's accessible hyperlink action requires a URL protocol it can resolve.
		String modsHref = modsUri.toString().replace("&", "&amp;");
		message = message.replace("href=\"fabric://mods\"", "href=\"" + modsHref + "\"");
		JEditorPane pane = InstallerTheme.messagePane(message);
		pane.setBorder(BorderFactory.createEmptyBorder());
		pane.addHyperlinkListener(event -> {
			if (event.getEventType() != HyperlinkEvent.EventType.ACTIVATED) {
				return;
			}

			try {
				URI target = event.getURL().toURI();

				if (modsUri.equals(target)) {
					Desktop.getDesktop().open(modsDirectory.toRealPath().toFile());
				} else if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
					Desktop.getDesktop().browse(target);
				} else {
					throw new UnsupportedOperationException("Failed to open " + target);
				}
			} catch (Exception e) {
				onError.accept(e);
			}
		});

		// Measure the wrapped height at the dialog's text width.
		int textWidth = 440;
		pane.setSize(textWidth, Short.MAX_VALUE);
		pane.setPreferredSize(new Dimension(textWidth, pane.getPreferredSize().height));
		return pane;
	}
}
