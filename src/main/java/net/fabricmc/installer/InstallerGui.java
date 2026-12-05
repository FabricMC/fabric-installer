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
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.WindowConstants;

import net.fabricmc.installer.ui.InstallerSidebar;
import net.fabricmc.installer.ui.InstallerTheme;
import net.fabricmc.installer.ui.InstallerWindowChrome;
import net.fabricmc.installer.util.Utils;

@SuppressWarnings("serial")
public class InstallerGui extends JFrame {
	public static InstallerGui instance;

	private final InstallerWindowChrome chrome;

	public InstallerGui() throws IOException {
		setUndecorated(true);
		setTitle(Utils.BUNDLE.getString("installer.title"));
		setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
		Image iconImage = Toolkit.getDefaultToolkit().getImage(ClassLoader.getSystemClassLoader().getResource("icon.png"));
		setIconImage(iconImage);
		setTaskBarImage(iconImage);

		chrome = createContent(iconImage);
		setContentPane(chrome);
		instance = this;

		Main.loadMetadata();
	}

	public static void start() throws IOException {
		InstallerTheme.install();
		InstallerGui dialog = new InstallerGui();
		dialog.pack();
		dialog.updateSize();
		dialog.setLocationRelativeTo(null);
		dialog.chrome.enableRoundedCorners();
		dialog.setVisible(true);
	}

	void updateSize() {
		Dimension preferred = getPreferredSize();
		setMinimumSize(new Dimension(Math.max(680, preferred.width), Math.max(370, preferred.height)));
	}

	private InstallerWindowChrome createContent(Image iconImage) {
		CardLayout layout = new CardLayout();
		JPanel pages = new JPanel(layout);
		List<String> tabs = new ArrayList<>();

		for (Handler handler : Main.HANDLERS) {
			String tab = "tab." + handler.name().toLowerCase(Locale.ROOT);
			JPanel page = new JPanel(new BorderLayout(0, 14));
			page.setOpaque(false);
			page.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));

			JLabel heading = new JLabel(Utils.BUNDLE.getString(tab));
			heading.setFont(heading.getFont().deriveFont(Font.BOLD, 24f));
			page.add(heading, BorderLayout.NORTH);
			page.add(handler.makePanel(this), BorderLayout.CENTER);
			pages.add(page, tab);
			tabs.add(tab);
		}

		InstallerSidebar sidebar = new InstallerSidebar(this, iconImage, tabs, tab -> layout.show(pages, tab), this::updateSize);
		return new InstallerWindowChrome(this, sidebar, pages);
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
