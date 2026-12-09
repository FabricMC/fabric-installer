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
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;

import net.fabricmc.installer.mods.ModFile;
import net.fabricmc.installer.mods.ModScanner;
import net.fabricmc.installer.ui.FilePickers;
import net.fabricmc.installer.ui.InstallerTheme;
import net.fabricmc.installer.util.Localization;

final class ModList extends JPanel {
	private final JList<ModFile> files = new JList<>();
	private final JLabel status = new JLabel();
	private final JButton open = new JButton(Localization.BUNDLE.getString("mods.open"));
	private final JButton remove = new JButton(Localization.BUNDLE.getString("mods.remove"));
	private final JButton add = new JButton(Localization.BUNDLE.getString("mods.add"));

	ModList(Runnable openDirectory, Consumer<List<Path>> addFiles, Consumer<ModFile> removeFile) {
		super(new BorderLayout(0, 12));

		files.getAccessibleContext().setAccessibleName(Localization.BUNDLE.getString("mods.list"));
		files.setCellRenderer(new ModRowRenderer());
		files.setFixedCellWidth(320);
		files.setFixedCellHeight(ModScanner.ICON_SIZE + 14);
		files.setVisibleRowCount(3);
		files.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		files.addListSelectionListener(event -> updateRemoveButton());
		add(new JScrollPane(files, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER), BorderLayout.CENTER);

		InstallerTheme.primaryButton(add);
		open.addActionListener(event -> openDirectory.run());
		add.addActionListener(event -> chooseFiles(addFiles));
		remove.addActionListener(event -> {
			ModFile selected = files.getSelectedValue();

			if (selected != null) {
				removeFile.accept(selected);
			}
		});
		setActionsEnabled(false);

		JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 5, 0));
		actions.add(remove);
		actions.add(add);

		JPanel footer = new JPanel(new BorderLayout(12, 0));
		footer.add(open, BorderLayout.WEST);
		footer.add(status, BorderLayout.CENTER);
		footer.add(actions, BorderLayout.EAST);
		add(footer, BorderLayout.SOUTH);
	}

	void showFiles(List<ModFile> mods) {
		DefaultListModel<ModFile> model = new DefaultListModel<>();

		for (ModFile mod : mods) {
			model.addElement(mod);
		}

		files.setModel(model);
		status.setText(Localization.BUNDLE.getString("mods.empty"));
		status.setVisible(model.isEmpty());
	}

	void showStatus(String messageKey) {
		files.setModel(new DefaultListModel<>());
		status.setText(Localization.BUNDLE.getString(messageKey));
		status.setVisible(true);
	}

	void setActionsEnabled(boolean enabled) {
		open.setEnabled(enabled && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN));
		add.setEnabled(enabled);
		updateRemoveButton();
	}

	private void updateRemoveButton() {
		remove.setEnabled(add.isEnabled() && !files.isSelectionEmpty());
	}

	private void chooseFiles(Consumer<List<Path>> onSelection) {
		File[] selected = FilePickers.chooseModJars(JOptionPane.getFrameForComponent(this));

		if (selected.length == 0) {
			return;
		}

		List<Path> paths = new ArrayList<>(selected.length);

		for (File file : selected) {
			paths.add(file.toPath());
		}

		onSelection.accept(paths);
	}
}
