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

package net.fabricmc.installer.ui.mods;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.UIManager;

import net.fabricmc.installer.mods.ModFile;
import net.fabricmc.installer.mods.ModScanner;
import net.fabricmc.installer.util.Localization;

final class ModRowRenderer extends JPanel implements ListCellRenderer<ModFile> {
	private static final Color UNKNOWN_ICON = new Color(0xA32931);

	private final JLabel icon = new JLabel("", JLabel.CENTER);
	private final JLabel name = new JLabel();
	private final JLabel subtitle = new JLabel();
	private final JLabel details = new JLabel();

	ModRowRenderer() {
		super(new BorderLayout(10, 0));
		icon.setPreferredSize(new Dimension(ModScanner.ICON_SIZE, ModScanner.ICON_SIZE));
		icon.setForeground(Color.WHITE);
		icon.setFont(icon.getFont().deriveFont(Font.BOLD, 16f));
		add(icon, BorderLayout.WEST);

		JPanel text = new JPanel();
		text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
		text.setOpaque(false);
		name.putClientProperty("html.disable", true);
		name.setFont(name.getFont().deriveFont(Font.BOLD));
		name.setAlignmentX(Component.LEFT_ALIGNMENT);
		subtitle.putClientProperty("html.disable", true);
		subtitle.setFont(subtitle.getFont().deriveFont(13f));
		subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
		text.add(Box.createVerticalGlue());
		text.add(name);
		text.add(subtitle);
		text.add(Box.createVerticalGlue());
		add(text, BorderLayout.CENTER);
		details.putClientProperty("html.disable", true);
		add(details, BorderLayout.EAST);
	}

	@Override
	public Component getListCellRendererComponent(JList<? extends ModFile> list, ModFile file, int index, boolean selected, boolean focused) {
		String filename = file.path.getFileName().toString();
		Color background = UIManager.getColor(selected ? "Installer.selectionBackground" : "Installer.field");
		Color foreground = UIManager.getColor(selected ? "Installer.selectionForeground" : "Installer.foreground");
		Color secondary = selected ? foreground : UIManager.getColor("Installer.secondaryText");

		if (!file.fabric) {
			background = UIManager.getColor(selected ? "Installer.unknownModSelected" : "Installer.unknownModBackground");
		}

		setBackground(background);
		setBorder(BorderFactory.createCompoundBorder(focused ? UIManager.getBorder("List.focusCellHighlightBorder") : null,
				BorderFactory.createEmptyBorder(7, 10, 7, 10)));
		icon.setOpaque(file.icon == null);
		icon.setBackground(file.fabric ? UIManager.getColor("Installer.primary") : UNKNOWN_ICON);
		icon.setIcon(file.icon == null ? null : new ImageIcon(file.icon));
		icon.setText(file.icon == null ? fallbackIconText(file) : "");
		name.setText(file.name);
		name.setForeground(foreground);
		String subtitleText = file.name.equals(filename) ? "" : filename;

		if (!file.fabric) {
			subtitleText = Localization.BUNDLE.getString("mods.unknown.description");
		}

		subtitle.setText(subtitleText);
		subtitle.setVisible(!subtitleText.isEmpty());
		subtitle.setForeground(secondary);

		if (!file.fabric) {
			details.setText("");
		} else if (file.version == null) {
			details.setText(Localization.BUNDLE.getString("mods.fabric"));
		} else {
			details.setText(file.version);
		}

		details.setForeground(secondary);
		getAccessibleContext().setAccessibleName(file.fabric ? file.name + ", " + details.getText() : file.name);
		getAccessibleContext().setAccessibleDescription(file.fabric ? null : subtitleText);
		return this;
	}

	private static String fallbackIconText(ModFile file) {
		return file.fabric ? file.name.substring(0, file.name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT) : "?";
	}
}
