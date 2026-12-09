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

import java.awt.GridBagConstraints;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;

import javax.swing.JPanel;

import net.fabricmc.installer.Handler;
import net.fabricmc.installer.InstallerGui;
import net.fabricmc.installer.LoaderVersion;
import net.fabricmc.installer.util.Localization;

public class ServerHandler extends Handler {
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
	public void setupPane2(JPanel pane, GridBagConstraints c, InstallerGui installerGui) {
		installLocation.setText(Paths.get(".").toAbsolutePath().normalize().toString());
	}
}
