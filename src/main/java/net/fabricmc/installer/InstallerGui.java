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

package net.fabricmc.installer;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Image;
import java.awt.Toolkit;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import net.fabricmc.installer.client.ClientHandler;
import net.fabricmc.installer.server.ServerHandler;
import net.fabricmc.installer.ui.HelpPanel;
import net.fabricmc.installer.ui.InstallerSidebar;
import net.fabricmc.installer.ui.InstallerTheme;
import net.fabricmc.installer.ui.InstallerWindowChrome;
import net.fabricmc.installer.ui.mods.ModsPanel;
import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.VersionCatalog;

public class InstallerGui extends JFrame {
	static final int PAGE_HORIZONTAL_INSET = 28;

	public static final Executor BACKGROUND_EXECUTOR = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "Fabric installer background worker");
		thread.setDaemon(true);
		return thread;
	});

	public static InstallerGui instance;

	private final ClientHandler clientHandler = new ClientHandler();
	private final ServerHandler serverHandler = new ServerHandler();
	private final List<Handler> handlers = Arrays.asList(clientHandler, serverHandler);
	private final InstallerWindowChrome chrome;

	public InstallerGui() {
		setUndecorated(true);
		setTitle(Localization.BUNDLE.getString("installer.title"));
		setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
		Image iconImage = Toolkit.getDefaultToolkit().getImage(ClassLoader.getSystemClassLoader().getResource("icon.png"));
		setIconImage(iconImage);
		setTaskBarImage(iconImage);

		chrome = createContent(iconImage);
		setContentPane(chrome);
		instance = this;
	}

	public static void start() {
		InstallerTheme.install();
		InstallerGui dialog = new InstallerGui();
		dialog.pack();
		dialog.updateSize();
		dialog.setLocationRelativeTo(null);
		dialog.chrome.enableRoundedCorners();
		dialog.setVisible(true);
		dialog.loadMetadata();
	}

	private void loadMetadata() {
		BACKGROUND_EXECUTOR.execute(() -> {
			VersionCatalog versions;

			try {
				versions = VersionCatalog.load();

				if (versions.getGameVersions().getVersions(false).isEmpty()) {
					throw new IllegalStateException("No stable Minecraft versions in metadata");
				}
			} catch (RuntimeException exception) {
				exception.printStackTrace();
				SwingUtilities.invokeLater(() -> {
					handlers.forEach(handler -> handler.showMetadataError(exception));
					updateSize();
				});
				return;
			}

			SwingUtilities.invokeLater(() -> {
				handlers.forEach(handler -> handler.showVersions(versions));
				updateSize();
			});
		});
	}

	void updateSize() {
		Dimension preferred = getPreferredSize();
		setMinimumSize(new Dimension(Math.max(680, preferred.width), Math.max(370, preferred.height)));
	}

	private InstallerWindowChrome createContent(Image iconImage) {
		CardLayout layout = new CardLayout();
		JPanel pages = new JPanel(layout);

		String installTab = "prompt.install";
		pages.add(createPage(installTab, clientHandler.makePanel(this)), installTab);

		List<String> tabs = Arrays.asList(installTab, "tab.mods", "tab.help");
		InstallerSidebar sidebar = new InstallerSidebar(this, iconImage, tabs, tab -> layout.show(pages, tab), this::updateSize);
		ModsPanel mods = new ModsPanel(clientHandler.installLocation::getText, () -> sidebar.selectTab(installTab));
		mods.setBorder(BorderFactory.createEmptyBorder(0, PAGE_HORIZONTAL_INSET, 0, PAGE_HORIZONTAL_INSET));
		pages.add(createPage("tab.mods", mods), "tab.mods");

		HelpPanel help = new HelpPanel(() -> {
			sidebar.clearSelection();
			layout.show(pages, "tab.server.legacy");
		});
		help.setBorder(BorderFactory.createEmptyBorder(0, PAGE_HORIZONTAL_INSET, 0, PAGE_HORIZONTAL_INSET));
		pages.add(createPage("tab.help", help), "tab.help");

		pages.add(createPage("tab.server.legacy", serverHandler.makePanel(this)), "tab.server.legacy");
		return new InstallerWindowChrome(this, sidebar, pages);
	}

	private static JPanel createPage(String tab, JPanel body) {
		JPanel page = new JPanel(new BorderLayout(0, 14));
		page.setOpaque(false);
		page.setBorder(BorderFactory.createEmptyBorder(24, 0, 24, 0));

		JLabel heading = new JLabel(Localization.BUNDLE.getString(tab));
		heading.setFont(heading.getFont().deriveFont(Font.BOLD, 24f));
		heading.setBorder(BorderFactory.createEmptyBorder(0, PAGE_HORIZONTAL_INSET, 0, PAGE_HORIZONTAL_INSET));
		page.add(heading, BorderLayout.NORTH);
		page.add(body, BorderLayout.CENTER);
		return page;
	}

	private static void setTaskBarImage(Image image) {
		try {
			// Only supported in Java 9 +
			Class<?> taskbarClass = Class.forName("java.awt.Taskbar");
			Method getTaskbar = taskbarClass.getDeclaredMethod("getTaskbar");
			Method setIconImage = taskbarClass.getDeclaredMethod("setIconImage", Image.class);
			Object taskbar = getTaskbar.invoke(null);
			setIconImage.invoke(taskbar, image);
		} catch (Exception e) {
			// Ignored, running on Java 8
		}
	}
}
