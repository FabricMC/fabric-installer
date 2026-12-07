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

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import net.fabricmc.installer.util.Localization;

public final class InstallerSidebar extends JPanel {
	public InstallerSidebar(JFrame window, Image iconImage, List<String> tabs, Consumer<String> selectPage, Runnable updateSize) {
		super(new BorderLayout(0, 18));
		setBorder(BorderFactory.createEmptyBorder(20, 12, 16, 12));

		ImageIcon logo = new ImageIcon(iconImage) {
			@Override
			public int getIconWidth() {
				return 36;
			}

			@Override
			public int getIconHeight() {
				return 36;
			}

			@Override
			public void paintIcon(Component component, Graphics graphics, int x, int y) {
				Graphics2D drawing = (Graphics2D) graphics.create();
				drawing.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
				drawing.drawImage(getImage(), x, y, getIconWidth(), getIconHeight(), component);
				drawing.dispose();
			}
		};
		JLabel brand = new JLabel("Fabric", logo, JLabel.LEADING);
		brand.setFont(brand.getFont().deriveFont(Font.BOLD, 18f));
		brand.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
		add(brand, BorderLayout.NORTH);

		String[] titles = tabs.stream().map(Localization.BUNDLE::getString).toArray(String[]::new);
		JList<String> navigation = new JList<>(titles);
		navigation.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		navigation.setFixedCellHeight(38);
		navigation.setCellRenderer(new NavigationCell());
		navigation.setSelectedIndex(0);
		navigation.addListSelectionListener(event -> {
			int selected = navigation.getSelectedIndex();

			if (!event.getValueIsAdjusting() && selected >= 0) {
				selectPage.accept(tabs.get(selected));
			}
		});
		add(navigation, BorderLayout.CENTER);
		updateSidebarColors(navigation);

		JToggleButton darkMode = new JToggleButton(new ThemeIcon(false));
		darkMode.setSelectedIcon(new ThemeIcon(true));
		darkMode.setPreferredSize(new Dimension(30, 30));
		darkMode.setSelected(InstallerTheme.isDark());
		updateThemeButtonLabel(darkMode);
		darkMode.addItemListener(event -> updateThemeButtonLabel(darkMode));
		darkMode.addActionListener(event -> {
			InstallerTheme.setDark(darkMode.isSelected());
			SwingUtilities.updateComponentTreeUI(window);
			updateSidebarColors(navigation);
			updateSize.run();
		});
		JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
		footer.setOpaque(false);
		footer.add(darkMode);

		String version = InstallerSidebar.class.getPackage().getImplementationVersion();
		JLabel versionLabel = new JLabel(version != null ? version : Localization.BUNDLE.getString("installer.version.development"));
		versionLabel.setFont(versionLabel.getFont().deriveFont(11f));
		versionLabel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
		InstallerTheme.setTextColor(versionLabel, "Label", "Installer.secondaryText");
		footer.add(versionLabel);

		add(footer, BorderLayout.SOUTH);
	}

	private void updateSidebarColors(JList<String> navigation) {
		setBackground(UIManager.getColor("Installer.sidebar"));
		navigation.setBackground(getBackground());
	}

	private static void updateThemeButtonLabel(JToggleButton button) {
		String label = Localization.BUNDLE.getString(button.isSelected() ? "theme.light" : "theme.dark");
		button.getAccessibleContext().setAccessibleName(label);
		button.setToolTipText(label);
	}

	private static final class NavigationCell extends DefaultListCellRenderer {
		private boolean selected;

		@Override
		public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focused) {
			super.getListCellRendererComponent(list, value, index, selected, focused);
			this.selected = selected;
			setForeground(UIManager.getColor(selected ? "Installer.selectionForeground" : "Installer.foreground"));
			setOpaque(false);
			setBorder(BorderFactory.createCompoundBorder(getBorder(), BorderFactory.createEmptyBorder(0, 11, 0, 15)));
			return this;
		}

		@Override
		protected void paintComponent(Graphics graphics) {
			if (selected) {
				Graphics2D drawing = (Graphics2D) graphics.create();
				drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				drawing.setColor(getBackground());
				drawing.fillRoundRect(0, 2, getWidth(), getHeight() - 4, 10, 10);
				drawing.dispose();
			}

			super.paintComponent(graphics);
		}
	}

	private static final class ThemeIcon implements Icon {
		private final boolean sun;

		ThemeIcon(boolean sun) {
			this.sun = sun;
		}

		@Override
		public int getIconWidth() {
			return 16;
		}

		@Override
		public int getIconHeight() {
			return 16;
		}

		@Override
		public void paintIcon(Component component, Graphics drawing, int x, int y) {
			Graphics2D graphics = (Graphics2D) drawing.create();
			graphics.translate(x, y);
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			graphics.setColor(component.getForeground());

			if (sun) {
				graphics.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				graphics.drawOval(5, 5, 6, 6);

				for (int ray = 0; ray < 8; ray++) {
					graphics.drawLine(8, 1, 8, 3);
					graphics.rotate(Math.PI / 4, 8, 8);
				}
			} else {
				Path2D moon = new Path2D.Float();
				moon.moveTo(8.5, 2);
				moon.curveTo(5, 1.75, 2, 4.5, 2, 8);
				moon.curveTo(2, 11.3, 4.7, 14, 8, 14);
				moon.curveTo(11, 14, 13.5, 12, 14, 9.25);
				moon.curveTo(9.5, 11.25, 5.4, 6.35, 8.5, 2);
				moon.closePath();
				graphics.fill(moon);
			}

			graphics.dispose();
		}
	}
}
