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
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Font;
import java.awt.event.HierarchyEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import net.fabricmc.installer.launcher.LauncherProfiles;
import net.fabricmc.installer.launcher.LauncherProfiles.FabricStatus;
import net.fabricmc.installer.launcher.LauncherProfiles.Profile;
import net.fabricmc.installer.mods.ModDirectory;
import net.fabricmc.installer.mods.ModFile;
import net.fabricmc.installer.mods.ModScanner;
import net.fabricmc.installer.ui.InstallerFormOverlay;
import net.fabricmc.installer.util.Localization;

public final class ModsPanel extends JPanel {
	private final JComboBox<Profile> instances = new JComboBox<>();
	private final ModList modList = new ModList(this::openDirectory, this::addFiles, this::removeFile);
	private final InstallerFormOverlay overlay;
	private final Supplier<String> launcherDirectory;
	private final Runnable openInstaller;
	private boolean editingMods;
	private boolean refreshProfilesAfterEdit;
	private SwingWorker<List<Profile>, Void> profileLoader;
	private SwingWorker<List<ModFile>, Void> modLoader;

	public ModsPanel(Supplier<String> launcherDirectory, Runnable openInstaller) {
		super(new BorderLayout());
		this.launcherDirectory = launcherDirectory;
		this.openInstaller = openInstaller;
		DefaultListCellRenderer profileRenderer = new DefaultListCellRenderer() {
			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focused) {
				Object name = value instanceof Profile ? ((Profile) value).name : value;
				Component cell = super.getListCellRendererComponent(list, name, index, selected, focused);
				boolean highlighted = index >= 0 && selected;

				// Use the palette colors directly so Nimbus keeps both colors when painting this custom renderer.
				cell.setBackground(UIManager.getColor(highlighted ? "Installer.selectionBackground" : "Installer.field"));
				cell.setForeground(UIManager.getColor(highlighted ? "Installer.selectionForeground" : "Installer.foreground"));
				return cell;
			}
		};
		profileRenderer.putClientProperty("html.disable", true);
		instances.setRenderer(profileRenderer);
		instances.setEnabled(false);
		JLabel instanceLabel = new JLabel(Localization.BUNDLE.getString("mods.instance"));
		instanceLabel.setLabelFor(instances);

		JPanel picker = new JPanel(new BorderLayout(12, 0));
		picker.add(instanceLabel, BorderLayout.WEST);
		picker.add(instances, BorderLayout.CENTER);
		JPanel form = new JPanel(new BorderLayout(0, 12));
		form.add(picker, BorderLayout.NORTH);
		form.add(modList, BorderLayout.CENTER);
		overlay = new InstallerFormOverlay(form);
		add(overlay, BorderLayout.CENTER);

		instances.addActionListener(event -> showInstance());
		showInstance();
		addHierarchyListener(event -> {
			if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
				if (isShowing()) {
					loadProfiles();
				} else {
					overlay.showForm();
				}
			}
		});
	}

	private void loadProfiles() {
		if (editingMods) {
			refreshProfilesAfterEdit = true;
			return;
		}

		SwingWorker<List<Profile>, Void> previous = profileLoader;
		String directory = launcherDirectory.get();
		overlay.showForm();
		cancelModLoad();
		instances.setEnabled(false);
		modList.setActionsEnabled(false);
		modList.showStatus("mods.profiles.loading");

		profileLoader = new SwingWorker<List<Profile>, Void>() {
			@Override
			protected List<Profile> doInBackground() throws IOException {
				List<Profile> profiles = LauncherProfiles.read(Paths.get(directory));
				profiles.removeIf(profile -> profile.fabricStatus != FabricStatus.FABRIC);
				profiles.sort(Comparator.comparing(profile -> profile.name, String.CASE_INSENSITIVE_ORDER));
				return profiles;
			}

			@Override
			protected void done() {
				if (profileLoader != this) {
					return;
				}

				profileLoader = null;

				try {
					showProfiles(get());
				} catch (ExecutionException e) {
					e.getCause().printStackTrace();
					showProfileLoadError();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					showProfileLoadError();
				}
			}
		};

		if (previous != null) {
			previous.cancel(true);
		}

		profileLoader.execute();
	}

	private void showProfileLoadError() {
		instances.setModel(new DefaultComboBoxModel<>());
		modList.showStatus("mods.profiles.error");
	}

	private void showProfiles(List<Profile> profiles) {
		DefaultComboBoxModel<Profile> model = new DefaultComboBoxModel<>();
		Profile previous = (Profile) instances.getSelectedItem();

		for (Profile profile : profiles) {
			model.addElement(profile);

			if (previous != null && previous.source.equals(profile.source) && previous.id.equals(profile.id)) {
				model.setSelectedItem(profile);
			}
		}

		instances.setModel(model);
		instances.setEnabled(model.getSize() > 0);
		showInstance();

		if (profiles.isEmpty()) {
			JLabel heading = new JLabel(Localization.BUNDLE.getString("mods.profiles.empty"), JLabel.CENTER);
			heading.setFont(heading.getFont().deriveFont(Font.BOLD, 17f));
			JPanel message = new JPanel(new BorderLayout(0, 6));
			message.setOpaque(false);
			message.add(heading, BorderLayout.NORTH);
			message.add(new JLabel(Localization.BUNDLE.getString("mods.profiles.empty.hint"), JLabel.CENTER), BorderLayout.CENTER);
			overlay.showMessage(message, Localization.BUNDLE.getString("mods.profiles.install"), openInstaller);
		}
	}

	private void showInstance() {
		cancelModLoad();
		Profile profile = (Profile) instances.getSelectedItem();
		modList.setActionsEnabled(false);

		if (profile == null) {
			modList.showStatus("mods.profiles.empty");
			return;
		}

		modList.showStatus("mods.loading");
		modLoader = new SwingWorker<List<ModFile>, Void>() {
			@Override
			protected List<ModFile> doInBackground() throws IOException {
				return ModScanner.read(profile);
			}

			@Override
			protected void done() {
				if (modLoader != this) {
					return;
				}

				modLoader = null;

				try {
					modList.showFiles(get());
				} catch (ExecutionException e) {
					e.getCause().printStackTrace();
					modList.showStatus("mods.error");
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				} finally {
					modList.setActionsEnabled(profileLoader == null && !editingMods);
				}
			}
		};
		modLoader.execute();
	}

	private void openDirectory() {
		runFileAction("mods.open.error", profile -> {
			Path directory = Files.createDirectories(ModDirectory.getPath(profile));
			Desktop.getDesktop().open(directory.toFile());
		});
	}

	private void addFiles(List<Path> paths) {
		runFileAction("mods.add.error", profile -> {
			IOException failure = null;

			for (Path path : paths) {
				try {
					ModDirectory.addFile(profile, path);
				} catch (IOException e) {
					if (failure == null) {
						failure = e;
					} else {
						failure.addSuppressed(e);
					}
				}
			}

			if (failure != null) {
				throw failure;
			}
		});
	}

	private void removeFile(ModFile mod) {
		String message = MessageFormat.format(Localization.BUNDLE.getString("mods.remove.confirm"), mod.path.getFileName(), mod.path.getParent());
		overlay.showConfirmation(message, Localization.BUNDLE.getString("mods.remove"),
				() -> runFileAction("mods.remove.error", profile -> ModDirectory.removeFile(profile, mod.path)));
	}

	private void runFileAction(String errorKey, FileAction action) {
		Profile profile = (Profile) instances.getSelectedItem();

		if (profile == null || editingMods || profileLoader != null) {
			return;
		}

		editingMods = true;
		instances.setEnabled(false);
		modList.setActionsEnabled(false);

		new SwingWorker<Void, Void>() {
			@Override
			protected Void doInBackground() throws IOException {
				action.run(profile);
				return null;
			}

			@Override
			protected void done() {
				editingMods = false;

				if (refreshProfilesAfterEdit) {
					refreshProfilesAfterEdit = false;
					loadProfiles();
				} else {
					instances.setEnabled(true);
					showInstance();
				}

				try {
					get();
				} catch (ExecutionException e) {
					InstallerFormOverlay.showDetails(ModsPanel.this, Localization.BUNDLE.getString(errorKey), e.getCause());
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
		}.execute();
	}

	private void cancelModLoad() {
		SwingWorker<List<ModFile>, Void> previous = modLoader;
		modLoader = null;

		if (previous != null) {
			previous.cancel(true);
		}
	}

	@FunctionalInterface
	private interface FileAction {
		void run(Profile profile) throws IOException;
	}
}
