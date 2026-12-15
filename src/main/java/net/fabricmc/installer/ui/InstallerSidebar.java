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
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListSelectionModel;
import javax.swing.UIManager;

import net.fabricmc.installer.util.Localization;

public final class InstallerSidebar extends JPanel {
	private final List<String> tabs;
	private final JList<String> navigation;

	public InstallerSidebar(Image iconImage, List<String> tabs, Consumer<String> selectPage) {
		super(new BorderLayout(0, 18));
		this.tabs = tabs;
		int topInset = InstallerWindowChrome.NATIVE_TITLE_BAR ? 36 : 20;
		setBorder(BorderFactory.createEmptyBorder(topInset, 12, 16, 12));

		Icon logo = new ScaledImageIcon(iconImage, 36);
		JLabel brand = new JLabel("Fabric", logo, JLabel.LEADING);
		brand.setFont(brand.getFont().deriveFont(Font.BOLD, 18f));
		brand.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
		add(brand, BorderLayout.NORTH);

		String[] titles = tabs.stream().map(Localization.BUNDLE::getString).toArray(String[]::new);
		navigation = new JList<>(titles);
		navigation.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		navigation.setFixedCellHeight(38);
		navigation.setCellRenderer(new NavigationCell());
		navigation.setSelectedIndex(0);
		navigation.addListSelectionListener(event -> {
			int selected = navigation.getSelectedIndex();

			if (!event.getValueIsAdjusting() && selected >= 0) {
				selectPage.accept(this.tabs.get(selected));
			}
		});
		add(navigation, BorderLayout.CENTER);
		setBackground(UIManager.getColor("Installer.sidebar"));
		navigation.setBackground(getBackground());
	}

	public void selectTab(String tab) {
		navigation.setSelectedIndex(tabs.indexOf(tab));
	}

	public void clearSelection() {
		ListSelectionModel selection = navigation.getSelectionModel();
		selection.clearSelection();
		// Swing keeps the lead row for keyboard focus even after clearing the selection.
		selection.setAnchorSelectionIndex(-1);
		selection.setLeadSelectionIndex(-1);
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
				drawing.fill(new PixelGrid(drawing).roundedRect(0, 2, getWidth(), getHeight() - 2, 10));
				drawing.dispose();
			}

			super.paintComponent(graphics);
		}
	}
}
