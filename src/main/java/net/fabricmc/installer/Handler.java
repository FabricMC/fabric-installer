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
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

import net.fabricmc.installer.ui.FilePickers;
import net.fabricmc.installer.ui.InstallerFormOverlay;
import net.fabricmc.installer.ui.InstallerTheme;
import net.fabricmc.installer.util.ArgumentParser;
import net.fabricmc.installer.util.InstallerProgress;
import net.fabricmc.installer.util.MetaHandler;
import net.fabricmc.installer.util.MetaHandler.GameVersion;
import net.fabricmc.installer.util.Localization;

public abstract class Handler implements InstallerProgress {
	private static final String SELECT_CUSTOM_ITEM = "(select custom)";

	public JButton buttonInstall;

	public JComboBox<String> gameVersionComboBox;
	private JComboBox<String> loaderVersionComboBox;
	public JTextField installLocation;
	public JButton selectFolderButton;
	public JLabel statusLabel;

	public JCheckBox snapshotCheckBox;

	private InstallerFormOverlay operationPanel;

	public abstract String name();

	public abstract void install();

	public abstract void installCli(ArgumentParser args) throws Exception;

	public abstract String cliHelp();

	//this isnt great, but works
	public void setupPane1(JPanel pane, GridBagConstraints c, InstallerGui installerGui) { }

	public void setupPane2(JPanel pane, GridBagConstraints c, InstallerGui installerGui) { }

	public JPanel makePanel(InstallerGui installerGui) {
		JPanel pane = new JPanel(new BorderLayout(0, 16));
		// Put the gutters inside the form card so the blurred image can extend into them.
		pane.setBorder(new EmptyBorder(0, InstallerGui.PAGE_HORIZONTAL_INSET, 0, InstallerGui.PAGE_HORIZONTAL_INSET));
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
				snapshotCheckBox = new JCheckBox(Localization.BUNDLE.getString("option.show.snapshots")));
		gameVersionComboBox.setEnabled(false);
		snapshotCheckBox.setEnabled(false);
		snapshotCheckBox.addActionListener(e -> {
			updateGameVersions();
			installerGui.updateSize();
		});

		addRow(form, c, "prompt.loader.version",
				loaderVersionComboBox = new JComboBox<>());
		loaderVersionComboBox.setEnabled(false);

		addRow(form, c, "prompt.select.location",
				installLocation = new JTextField(20),
				createSpacer(),
				selectFolderButton = new JButton("…"));
		selectFolderButton.getAccessibleContext().setAccessibleName(Localization.BUNDLE.getString("prompt.select.location"));
		selectFolderButton.addActionListener(e -> {
			File selected = FilePickers.chooseInstallDirectory(installerGui, new File(installLocation.getText()));

			if (selected != null) {
				installLocation.setText(selected.getAbsolutePath());
			}
		});

		setupPane2(form, c, installerGui);

		statusLabel = new JLabel();
		buttonInstall = new JButton(Localization.BUNDLE.getString("prompt.install"));
		buttonInstall.setEnabled(false);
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

		operationPanel = new InstallerFormOverlay(pane);
		operationPanel.showProgress(Localization.BUNDLE.getString("prompt.loading.versions"));
		return operationPanel;
	}

	void showVersions() {
		updateGameVersions();
		List<GameVersion> versions = Main.LOADER_META.getVersions();
		int stableIndex = 0;

		for (int i = 0; i < versions.size(); i++) {
			GameVersion version = versions.get(i);
			loaderVersionComboBox.addItem(version.getVersion());

			if (version.isStable()) {
				stableIndex = i;
			}
		}

		loaderVersionComboBox.addItem(SELECT_CUSTOM_ITEM);
		loaderVersionComboBox.setSelectedIndex(stableIndex);
		gameVersionComboBox.setEnabled(true);
		snapshotCheckBox.setEnabled(true);
		loaderVersionComboBox.setEnabled(true);
		buttonInstall.setEnabled(true);
		statusLabel.setText(Localization.BUNDLE.getString("prompt.ready.install"));
		operationPanel.showForm();
	}

	void showMetadataError(Throwable throwable) {
		operationPanel.showError(Localization.BUNDLE.getString("prompt.error.versions"), throwable);
	}

	private void updateGameVersions() {
		gameVersionComboBox.removeAllItems();

		for (GameVersion version : Main.GAME_VERSION_META.getVersions()) {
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
		} catch (IOException | RuntimeException e) {
			showSetupError("prompt.error.loader", e);
		}

		buttonInstall.setEnabled(true);
		return null;
	}

	protected Path getInstallPath() {
		try {
			return Paths.get(installLocation.getText());
		} catch (InvalidPathException e) {
			showSetupError("prompt.error.location", e);
			buttonInstall.setEnabled(true);
			return null;
		}
	}

	protected void showSetupError(String messageKey, Throwable error) {
		error.printStackTrace();
		operationPanel.showError(Localization.BUNDLE.getString(messageKey), error);
	}

	protected void showInstallSuccess(JComponent message) {
		operationPanel.showSuccess(message);
	}

	protected <T> void runInstall(String message, Callable<T> install, Consumer<T> onSuccess) {
		operationPanel.showProgress(message);
		InstallerGui.BACKGROUND_EXECUTOR.execute(() -> {
			T result;

			try {
				result = install.call();
			} catch (Exception e) {
				error(e);
				return;
			}

			SwingUtilities.invokeLater(() -> {
				String status = result == null ? "prompt.ready.install" : "progress.done";
				statusLabel.setText(Localization.BUNDLE.getString(status));
				buttonInstall.setEnabled(true);
				operationPanel.showForm();

				if (result != null) {
					onSuccess.accept(result);
				}
			});
		});
	}

	@Override
	public void updateProgress(String text) {
		SwingUtilities.invokeLater(() -> operationPanel.updateProgress(text));
	}

	@Override
	public void error(Throwable throwable) {
		throwable.printStackTrace();
		String message = throwable instanceof SetupException ? throwable.getMessage() : Localization.BUNDLE.getString("prompt.error.install");
		SwingUtilities.invokeLater(() -> {
			statusLabel.setText(Localization.BUNDLE.getString("prompt.ready.install"));
			buttonInstall.setEnabled(true);
			operationPanel.showError(message, throwable);
		});
	}

	protected static final class SetupException extends Exception {
		public SetupException(String messageKey) {
			super(Localization.BUNDLE.getString(messageKey));
		}
	}

	protected void addRow(Container parent, GridBagConstraints c, String label, Component... components) {
		c.anchor = GridBagConstraints.LINE_START;

		if (label != null) {
			c.gridwidth = 1;
			c.fill = GridBagConstraints.NONE;
			c.weightx = 0;
			JLabel fieldLabel = new JLabel(Localization.BUNDLE.getString(label));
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
