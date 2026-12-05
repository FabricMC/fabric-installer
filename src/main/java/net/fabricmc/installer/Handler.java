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
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

import net.fabricmc.installer.ui.FilePickers;
import net.fabricmc.installer.ui.InstallerTheme;
import net.fabricmc.installer.util.ArgumentParser;
import net.fabricmc.installer.util.InstallerProgress;
import net.fabricmc.installer.util.MetaHandler;
import net.fabricmc.installer.util.MetaHandler.GameVersion;
import net.fabricmc.installer.util.Utils;

public abstract class Handler implements InstallerProgress {
	private static final String SELECT_CUSTOM_ITEM = "(select custom)";

	public JButton buttonInstall;

	public JComboBox<String> gameVersionComboBox;
	private JComboBox<String> loaderVersionComboBox;
	public JTextField installLocation;
	public JButton selectFolderButton;
	public JLabel statusLabel;

	public JCheckBox snapshotCheckBox;

	private JPanel pane;

	public abstract String name();

	public abstract void install();

	public abstract void installCli(ArgumentParser args) throws Exception;

	public abstract String cliHelp();

	//this isnt great, but works
	public void setupPane1(JPanel pane, GridBagConstraints c, InstallerGui installerGui) { }

	public void setupPane2(JPanel pane, GridBagConstraints c, InstallerGui installerGui) { }

	public JPanel makePanel(InstallerGui installerGui) {
		pane = new JPanel(new BorderLayout(0, 16));
		JPanel form = new JPanel(new GridBagLayout());
		pane.add(form, BorderLayout.NORTH);

		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(6, 0, 6, 0);
		c.gridx = 0;
		c.gridy = 0;

		setupPane1(form, c, installerGui);

		addRow(form, c, "prompt.game.version",
				gameVersionComboBox = new JComboBox<>(),
				createSpacer(),
				snapshotCheckBox = new JCheckBox(Utils.BUNDLE.getString("option.show.snapshots")));
		snapshotCheckBox.setSelected(false);
		snapshotCheckBox.addActionListener(e -> {
			if (Main.GAME_VERSION_META.isComplete()) {
				updateGameVersions();
				installerGui.updateSize();
			}
		});

		Main.GAME_VERSION_META.onComplete(versions -> updateGameVersions());

		addRow(form, c, "prompt.loader.version",
				loaderVersionComboBox = new JComboBox<>());

		addRow(form, c, "prompt.select.location",
				installLocation = new JTextField(20),
				createSpacer(),
				selectFolderButton = new JButton("…"));
		selectFolderButton.getAccessibleContext().setAccessibleName(Utils.BUNDLE.getString("prompt.select.location"));
		selectFolderButton.addActionListener(e -> {
			File selected = FilePickers.chooseInstallDirectory(installerGui, new File(installLocation.getText()));

			if (selected != null) {
				installLocation.setText(selected.getAbsolutePath());
			}
		});

		setupPane2(form, c, installerGui);

		statusLabel = new JLabel(Utils.BUNDLE.getString("prompt.loading.versions"));
		buttonInstall = new JButton(Utils.BUNDLE.getString("prompt.install"));
		InstallerTheme.primaryButton(buttonInstall);
		buttonInstall.addActionListener(e -> {
			buttonInstall.setEnabled(false);
			install();
		});

		JPanel footer = new JPanel(new BorderLayout(16, 12));
		footer.add(new JSeparator(), BorderLayout.NORTH);
		footer.add(statusLabel, BorderLayout.CENTER);
		footer.add(buttonInstall, BorderLayout.EAST);
		pane.add(footer, BorderLayout.SOUTH);

		Main.LOADER_META.onComplete(versions -> {
			int stableIndex = -1;

			for (int i = 0; i < versions.size(); i++) {
				MetaHandler.GameVersion version = versions.get(i);
				loaderVersionComboBox.addItem(version.getVersion());

				if (version.isStable()) {
					stableIndex = i;
				}
			}

			loaderVersionComboBox.addItem(SELECT_CUSTOM_ITEM);

			//If no stable versions are found, default to the latest version
			if (stableIndex == -1) {
				stableIndex = 0;
			}

			loaderVersionComboBox.setSelectedIndex(stableIndex);
			statusLabel.setText(Utils.BUNDLE.getString("prompt.ready.install"));
		});

		return pane;
	}

	private void updateGameVersions() {
		gameVersionComboBox.removeAllItems();

		for (MetaHandler.GameVersion version : Main.GAME_VERSION_META.getVersions()) {
			if (!snapshotCheckBox.isSelected() && !version.isStable()) {
				continue;
			}

			gameVersionComboBox.addItem(version.getVersion());
		}

		gameVersionComboBox.setSelectedIndex(0);
	}

	protected LoaderVersion queryLoaderVersion() {
		String selected = (String) loaderVersionComboBox.getSelectedItem();

		if (!SELECT_CUSTOM_ITEM.equals(selected)) {
			return new LoaderVersion(selected);
		}

		File file = FilePickers.chooseLoaderJar(InstallerGui.instance);

		try {
			if (file != null) {
				return new LoaderVersion(file.toPath());
			}
		} catch (IOException e) {
			error(e);
		}

		buttonInstall.setEnabled(true);
		return null;
	}

	@Override
	public void updateProgress(String text) {
		statusLabel.setText(text);
		InstallerTheme.setTextColor(statusLabel, "Label", null);
	}

	@Override
	public void error(Throwable throwable) {
		StringWriter sw = new StringWriter(800);

		try (PrintWriter pw = new PrintWriter(sw)) {
			throwable.printStackTrace(pw);
		}

		String st = sw.toString().trim();
		System.err.println(st);

		JEditorPane textPane = InstallerTheme.messagePane(st.replace(System.lineSeparator(), "<br>").replace("\t", "&ensp;"));

		statusLabel.setText(throwable.getLocalizedMessage());
		InstallerTheme.setTextColor(statusLabel, "Label", "Installer.error");

		JOptionPane.showMessageDialog(pane,
				textPane,
				Utils.BUNDLE.getString("prompt.exception.occurrence"),
				JOptionPane.ERROR_MESSAGE);
	}

	protected void addRow(Container parent, GridBagConstraints c, String label, Component... components) {
		c.anchor = GridBagConstraints.LINE_START;

		if (label != null) {
			c.gridwidth = 1;
			c.fill = GridBagConstraints.NONE;
			c.weightx = 0;
			JLabel fieldLabel = new JLabel(Utils.BUNDLE.getString(label));
			fieldLabel.setLabelFor(components[0]);
			fieldLabel.setBorder(new EmptyBorder(0, 0, 0, 16));
			parent.add(fieldLabel, c);
			c.gridx++;
			c.fill = GridBagConstraints.HORIZONTAL;
		} else {
			c.gridwidth = 2;
			c.fill = GridBagConstraints.NONE;
		}

		c.weightx = 1;

		JPanel panel = new JPanel();
		panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));

		for (Component comp : components) {
			panel.add(comp);
		}

		parent.add(panel, c);

		c.gridy++;
		c.gridx = 0;
	}

	protected static Component createSpacer() {
		return Box.createRigidArea(new Dimension(8, 0));
	}

	protected String getGameVersion(ArgumentParser args) {
		return getVersion(args.get("mcversion"), args.has("snapshot"), Main.GAME_VERSION_META);
	}

	protected String getLoaderVersion(ArgumentParser args) {
		return getVersion(args.get("loader"), false, Main.LOADER_META);
	}

	private static String getVersion(String name, boolean snapshot, MetaHandler meta) {
		GameVersion ret = meta.parseVersion(name, snapshot);
		if (ret == null) throw new IllegalArgumentException(String.format("unknown %s version: %s", meta.getName(), name));

		return ret.getVersion();
	}
}
