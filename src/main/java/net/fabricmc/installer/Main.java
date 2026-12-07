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
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.installer.client.ClientHandler;
import net.fabricmc.installer.server.ServerHandler;
import net.fabricmc.installer.util.ArgumentParser;
import net.fabricmc.installer.util.CrashDialog;
import net.fabricmc.installer.util.FabricService;
import net.fabricmc.installer.util.MetaHandler;
import net.fabricmc.installer.util.OperatingSystem;

public class Main {
	public static MetaHandler GAME_VERSION_META;
	public static MetaHandler LOADER_META;

	public static final List<Handler> HANDLERS = new ArrayList<>();

	public static void main(String[] args) throws IOException {
		System.setProperty("awt.useSystemAAFontSettings","on");
		if (OperatingSystem.CURRENT == OperatingSystem.WINDOWS) {
			// Use the operating system cert store
			System.setProperty("javax.net.ssl.trustStoreType", "WINDOWS-ROOT");
		}

		System.setProperty("java.net.useSystemProxies", "true");

		System.out.println("Loading Fabric Installer: " + Main.class.getPackage().getImplementationVersion());

		HANDLERS.add(new ClientHandler());
		HANDLERS.add(new ServerHandler());

		ArgumentParser argumentParser = ArgumentParser.create(args);
		String command = argumentParser.getCommand().orElse(null);

		if (command == null && OperatingSystem.CURRENT == OperatingSystem.MACOS) {
			// AWT reads the native appearance once, before the installer window opens.
			System.getProperties().putIfAbsent("apple.awt.application.appearance", "NSAppearanceNameDarkAqua");
		}

		//Can be used if you wish to re-host or provide custom versions. Ensure you include the trailing /
		String metaUrl = argumentParser.get("metaurl");
		String mavenUrl = argumentParser.get("mavenurl");

		if (metaUrl != null || mavenUrl != null) {
			FabricService.setFixed(metaUrl, mavenUrl);
		}

		GAME_VERSION_META = new MetaHandler("game", "v2/versions/game");
		LOADER_META = new MetaHandler("loader", "v2/versions/loader");

		//Default to the help command in a headless environment
		if (GraphicsEnvironment.isHeadless() && command == null) {
			command = "help";
		}

		if (command == null) {
			try {
				InstallerGui.start();
			} catch (Exception e) {
				e.printStackTrace();
				new CrashDialog(e);
			}
		} else if (command.equals("help")) {
			System.out.println("help - Opens this menu");
			HANDLERS.forEach(handler -> System.out.printf("%s %s\n", handler.name().toLowerCase(), handler.cliHelp()));
			loadMetadata();

			System.out.printf("\nLatest Version: %s\nLatest Loader: %s\n", GAME_VERSION_META.getLatestVersion(argumentParser.has("snapshot")).getVersion(), Main.LOADER_META.getLatestVersion(false).getVersion());
		} else {
			loadMetadata();

			for (Handler handler : HANDLERS) {
				if (command.equalsIgnoreCase(handler.name())) {
					try {
						handler.installCli(argumentParser);
					} catch (Exception e) {
						throw new RuntimeException("Failed to install " + handler.name(), e);
					}

					return;
				}
			}

			//Only reached if a handler is not found
			System.out.println("No handler found for " + args[0] + " see help");
		}
	}

	public static void loadMetadata() {
		try {
			LOADER_META.load();
			GAME_VERSION_META.load();
		} catch (Throwable t) {
			throw new RuntimeException("Unable to load metadata", t);
		}
	}
}
