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

import java.awt.GridBagConstraints;
import java.io.FileNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.FutureTask;

import javax.swing.JCheckBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import net.fabricmc.installer.Handler;
import net.fabricmc.installer.InstallerGui;
import net.fabricmc.installer.LoaderVersion;
import net.fabricmc.installer.launcher.MojangLauncherHelperWrapper;
import net.fabricmc.installer.util.ArgumentParser;
import net.fabricmc.installer.util.InstallerProgress;
import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.OperatingSystem;

public class ClientHandler extends Handler {
	private JCheckBox createProfile;

	@Override
	public String name() {
		return "Client";
	}

	@Override
	public void install() {
		if (MojangLauncherHelperWrapper.isMojangLauncherOpen()) {
			showLauncherOpenMessage();
			return;
		}

		doInstall();
	}

	private void doInstall() {
		String gameVersion = (String) gameVersionComboBox.getSelectedItem();
		LoaderVersion loaderVersion = queryLoaderVersion();
		if (loaderVersion == null) return;

		Path mcPath = getInstallPath();
		if (mcPath == null) return;

		boolean shouldCreateProfile = createProfile.isSelected();
		String message = MessageFormat.format(Localization.BUNDLE.getString("progress.installing"), loaderVersion.name);
		runInstall(message, () -> {
			if (!Files.isDirectory(mcPath)) {
				throw new SetupException("progress.exception.no.launcher.directory");
			}

			ProfileInstaller profileInstaller = new ProfileInstaller(mcPath);
			ProfileInstaller.LauncherType launcherType = null;

			if (shouldCreateProfile) {
				List<ProfileInstaller.LauncherType> types = profileInstaller.getInstalledLauncherTypes();

				if (types.isEmpty()) {
					throw new SetupException("progress.exception.no.launcher.profile");
				}

				if (types.size() == 1) {
					launcherType = types.get(0);
				} else {
					FutureTask<ProfileInstaller.LauncherType> selection = new FutureTask<>(this::showLauncherTypeSelection);
					SwingUtilities.invokeLater(selection);
					launcherType = selection.get();

					if (launcherType == null) return null;
				}
			}

			String profileName = ClientInstaller.install(mcPath, gameVersion, loaderVersion, this);

			if (launcherType != null) {
				profileInstaller.setupProfile(profileName, gameVersion, launcherType);
			}

			return mcPath.resolve("mods");
		}, modsDirectory -> showInstallSuccess(new ClientInstallSuccessPanel(
				InstallerGui.instance.getIconImage(), loaderVersion.name, gameVersion, modsDirectory)));
	}

	private ProfileInstaller.LauncherType showLauncherTypeSelection() {
		Object[] options = { Localization.BUNDLE.getString("prompt.launcher.type.xbox"), Localization.BUNDLE.getString("prompt.launcher.type.win32")};

		int result = JOptionPane.showOptionDialog(InstallerGui.instance,
				Localization.BUNDLE.getString("prompt.launcher.type.body"),
				Localization.BUNDLE.getString("installer.title"),
				JOptionPane.DEFAULT_OPTION,
				JOptionPane.QUESTION_MESSAGE,
				null,
				options,
				options[0]
				);

		if (result == JOptionPane.CLOSED_OPTION) {
			return null;
		}

		return result == JOptionPane.YES_OPTION ? ProfileInstaller.LauncherType.MICROSOFT_STORE : ProfileInstaller.LauncherType.WIN32;
	}

	private void showLauncherOpenMessage() {
		int result = JOptionPane.showConfirmDialog(InstallerGui.instance, Localization.BUNDLE.getString("prompt.launcher.open.body"), Localization.BUNDLE.getString("prompt.launcher.open.tile"), JOptionPane.YES_NO_OPTION);

		if (result == JOptionPane.YES_OPTION) {
			doInstall();
		} else {
			buttonInstall.setEnabled(true);
		}
	}

	private static Path findDefaultInstallDir() {
		Path dir;

		if (OperatingSystem.CURRENT == OperatingSystem.WINDOWS && System.getenv("APPDATA") != null) {
			dir = Paths.get(System.getenv("APPDATA")).resolve(".minecraft");
		} else {
			String home = System.getProperty("user.home", ".");
			Path homeDir = Paths.get(home);

			if (OperatingSystem.CURRENT == OperatingSystem.MACOS) {
				dir = homeDir.resolve("Library").resolve("Application Support").resolve("minecraft");
			} else {
				dir = homeDir.resolve(".minecraft");

				if (OperatingSystem.CURRENT == OperatingSystem.LINUX && !Files.exists(dir)) {
					// https://github.com/flathub/com.mojang.Minecraft
					final Path flatpack = homeDir.resolve(".var").resolve("app").resolve("com.mojang.Minecraft").resolve(".minecraft");

					if (Files.exists(flatpack)) {
						dir = flatpack;
					}
				}
			}
		}

		return dir.toAbsolutePath().normalize();
	}

	@Override
	public void installCli(ArgumentParser args) throws Exception {
		Path path = Paths.get(args.getOrDefault("dir", () -> findDefaultInstallDir().toString()));

		if (!Files.exists(path)) {
			throw new FileNotFoundException("Launcher directory not found at " + path);
		}

		String gameVersion = getGameVersion(args);
		LoaderVersion loaderVersion = new LoaderVersion(getLoaderVersion(args));

		String profileName = ClientInstaller.install(path, gameVersion, loaderVersion, InstallerProgress.CONSOLE);

		if (args.has("noprofile")) {
			return;
		}

		ProfileInstaller profileInstaller = new ProfileInstaller(path);
		List<ProfileInstaller.LauncherType> types = profileInstaller.getInstalledLauncherTypes();
		ProfileInstaller.LauncherType launcherType = null;

		if (args.has("launcher")) {
			launcherType = ProfileInstaller.LauncherType.valueOf(args.get("launcher").toUpperCase(Locale.ROOT));
		}

		if (launcherType == null) {
			if (types.size() == 0) {
				throw new FileNotFoundException("Could not find a valid launcher profile .json");
			} else if (types.size() == 1) {
				// Only 1 launcher type found, install to that.
				launcherType = types.get(0);
			} else {
				throw new FileNotFoundException("Multiple launcher installations were found, please specify the target launcher using -launcher");
			}
		}

		profileInstaller.setupProfile(profileName, gameVersion, launcherType);
	}

	@Override
	public String cliHelp() {
		return "-dir <install dir> -mcversion <minecraft version, default latest> -loader <loader version, default latest> -launcher [win32, microsoft_store]";
	}

	@Override
	public void setupPane2(JPanel pane, GridBagConstraints c, InstallerGui installerGui) {
		addRow(pane, c, null,
				createProfile = new JCheckBox(Localization.BUNDLE.getString("option.create.profile"), true));

		installLocation.setText(findDefaultInstallDir().toString());
	}
}
