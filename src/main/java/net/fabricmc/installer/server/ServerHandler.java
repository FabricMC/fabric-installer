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

package net.fabricmc.installer.server;

import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.GridBagConstraints;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;

import javax.swing.JButton;
import javax.swing.JPanel;

import net.fabricmc.installer.Handler;
import net.fabricmc.installer.InstallerGui;
import net.fabricmc.installer.LoaderVersion;
import net.fabricmc.installer.ui.InstallerTheme;
import net.fabricmc.installer.util.ArgumentParser;
import net.fabricmc.installer.util.InstallerProgress;
import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.Reference;

public class ServerHandler extends Handler {
	@Override
	public String name() {
		return "Server";
	}

	@Override
	public void install() {
		String gameVersion = (String) gameVersionComboBox.getSelectedItem();
		Path installPath = getInstallPath();
		if (installPath == null) return;

		LoaderVersion loaderVersion = queryLoaderVersion();
		if (loaderVersion == null) return;

		Path directory = installPath.toAbsolutePath();
		String version = String.format("%s(%s)", loaderVersion.name, gameVersion);
		String message = MessageFormat.format(Localization.BUNDLE.getString("progress.installing.server"), version);
		runInstall(message, () -> {
			ServerInstaller.install(directory, loaderVersion, gameVersion, Localization.localizeProgress(this));
			return this;
		}, ServerPostInstallDialog::show);
	}

	@Override
	public void installCli(ArgumentParser args) throws Exception {
		Path dir = Paths.get(args.getOrDefault("dir", () -> ".")).toAbsolutePath().normalize();

		if (!Files.isDirectory(dir)) {
			throw new FileNotFoundException("Server directory not found at " + dir + " or not a directory");
		}

		LoaderVersion loaderVersion = new LoaderVersion(getLoaderVersion(args));
		String gameVersion = getGameVersion(args);
		ServerInstaller.install(dir, loaderVersion, gameVersion, Localization.localizeProgress(InstallerProgress.CONSOLE));

		if (args.has("downloadMinecraft")) {
			InstallerProgress.CONSOLE.updateProgress(Localization.BUNDLE.getString("progress.download.minecraft"));
			Path serverJar = dir.resolve("server.jar");
			MinecraftServerDownloader downloader = new MinecraftServerDownloader(gameVersion);
			downloader.downloadMinecraftServer(serverJar);
			InstallerProgress.CONSOLE.updateProgress(Localization.BUNDLE.getString("progress.done"));
		}

		InstallerProgress.CONSOLE.updateProgress(new MessageFormat(Localization.BUNDLE.getString("progress.done.start.server")).format(new Object[]{ServerInstaller.DEFAULT_LAUNCH_JAR_NAME}));
	}

	@Override
	public String cliHelp() {
		return "-dir <install dir, default current dir> -mcversion <minecraft version, default latest> -loader <loader version, default latest> -downloadMinecraft";
	}

	@Override
	public void setupPane1(JPanel pane, GridBagConstraints c, InstallerGui installerGui) {
		if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
			return;
		}

		JButton link = new JButton(Localization.BUNDLE.getString("prompt.server.launcher"));
		InstallerTheme.linkButton(link);
		link.setCursor(new Cursor(Cursor.HAND_CURSOR));
		link.addActionListener(event -> {
			try {
				Desktop.getDesktop().browse(new URI(Reference.SERVER_LAUNCHER_URL));
			} catch (IOException | URISyntaxException ex) {
				showSetupError("prompt.error.link", ex);
			}
		});

		addRow(pane, c, null, link);
	}

	@Override
	public void setupPane2(JPanel pane, GridBagConstraints c, InstallerGui installerGui) {
		installLocation.setText(Paths.get(".").toAbsolutePath().normalize().toString());
	}
}
