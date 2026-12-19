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

import java.awt.GraphicsEnvironment;

import javax.swing.SwingUtilities;

import net.fabricmc.installer.cli.InstallerCli;
import net.fabricmc.installer.nativeplatform.NativePlatform;
import net.fabricmc.installer.util.ArgumentParser;
import net.fabricmc.installer.util.FabricService;
import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.OperatingSystem;

public class Main {
	public static void main(String[] args) {
		System.getProperties().putIfAbsent("java.net.preferIPv6Addresses", "system");

		if (OperatingSystem.CURRENT == OperatingSystem.WINDOWS) {
			// Use the operating system cert store
			System.setProperty("javax.net.ssl.trustStoreType", "WINDOWS-ROOT");
		}

		System.setProperty("java.net.useSystemProxies", "true");

		System.out.println("Loading Fabric Installer: " + Main.class.getPackage().getImplementationVersion());

		ArgumentParser argumentParser = ArgumentParser.create(args);
		String command = argumentParser.getCommand().orElse(null);

		//Can be used if you wish to re-host or provide custom versions. Ensure you include the trailing /
		String metaUrl = argumentParser.get("metaurl");
		String mavenUrl = argumentParser.get("mavenurl");

		if (metaUrl != null || mavenUrl != null) {
			FabricService.setFixed(metaUrl, mavenUrl);
		}

		if (command != null || GraphicsEnvironment.isHeadless()) {
			InstallerCli.run(command == null ? "help" : command, argumentParser);
			return;
		}

		boolean dark = NativePlatform.get().isSystemDark();

		if (OperatingSystem.CURRENT == OperatingSystem.MACOS) {
			System.setProperty("apple.awt.application.name", Localization.BUNDLE.getString("installer.title"));
			System.setProperty("apple.awt.application.appearance", dark ? "NSAppearanceNameDarkAqua" : "NSAppearanceNameAqua");
		}

		SwingUtilities.invokeLater(() -> InstallerGui.start(dark));
	}
}
