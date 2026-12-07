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

package net.fabricmc.installer.cli;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;

import net.fabricmc.installer.LoaderVersion;
import net.fabricmc.installer.client.ClientInstaller;
import net.fabricmc.installer.client.ProfileInstaller;
import net.fabricmc.installer.launcher.LauncherType;
import net.fabricmc.installer.server.MinecraftServerDownloader;
import net.fabricmc.installer.server.ServerInstaller;
import net.fabricmc.installer.util.ArgumentParser;
import net.fabricmc.installer.util.InstallerProgress;
import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.VersionCatalog;

public final class InstallerCli {
	private InstallerCli() {
	}

	public static void run(String command, ArgumentParser args) {
		if (command.equals("help")) {
			printHelp(args);
			return;
		}

		boolean client = command.equalsIgnoreCase("client");

		if (!client && !command.equalsIgnoreCase("server")) {
			System.out.println("No handler found for " + command + " see help");
			return;
		}

		VersionCatalog versions = VersionCatalog.load();

		try {
			if (client) {
				installClient(args, versions);
			} else {
				installServer(args, versions);
			}
		} catch (Exception e) {
			throw new RuntimeException("Failed to install " + (client ? "Client" : "Server"), e);
		}
	}

	private static void printHelp(ArgumentParser args) {
		System.out.println("help - Opens this menu");
		System.out.println("client -dir <install dir> -mcversion <minecraft version, default latest> -loader <loader version, default latest> -launcher [win32, microsoft_store]");
		System.out.println("server -dir <install dir, default current dir> -mcversion <minecraft version, default latest> -loader <loader version, default latest> -downloadMinecraft");
		VersionCatalog versions = VersionCatalog.load();
		System.out.printf("\nLatest Version: %s\nLatest Loader: %s\n",
				versions.getGameVersions().getLatestVersion(args.has("snapshot")), versions.getLoaderVersions().getLatestVersion(false));
	}

	private static void installClient(ArgumentParser args, VersionCatalog versions) throws IOException {
		Path path = Paths.get(args.getOrDefault("dir", () -> ProfileInstaller.findDefaultInstallDir().toString()));

		if (!Files.exists(path)) {
			throw new FileNotFoundException("Launcher directory not found at " + path);
		}

		String gameVersion = getGameVersion(args, versions);
		LoaderVersion loaderVersion = getLoaderVersion(args, versions);

		String profileName = ClientInstaller.install(path, gameVersion, loaderVersion, InstallerProgress.CONSOLE);

		if (args.has("noprofile")) {
			return;
		}

		ProfileInstaller profileInstaller = new ProfileInstaller(path);
		List<LauncherType> types = profileInstaller.getInstalledLauncherTypes();
		LauncherType launcherType = null;

		if (args.has("launcher")) {
			launcherType = LauncherType.valueOf(args.get("launcher").toUpperCase(Locale.ROOT));
		}

		if (launcherType == null) {
			if (types.isEmpty()) {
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

	private static void installServer(ArgumentParser args, VersionCatalog versions) throws IOException {
		Path dir = Paths.get(args.getOrDefault("dir", () -> ".")).toAbsolutePath().normalize();

		if (!Files.isDirectory(dir)) {
			throw new FileNotFoundException("Server directory not found at " + dir + " or not a directory");
		}

		LoaderVersion loaderVersion = getLoaderVersion(args, versions);
		String gameVersion = getGameVersion(args, versions);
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

	private static String getGameVersion(ArgumentParser args, VersionCatalog versions) {
		return versions.getGameVersions().resolveVersion(args.get("mcversion"), args.has("snapshot"));
	}

	private static LoaderVersion getLoaderVersion(ArgumentParser args, VersionCatalog versions) {
		return new LoaderVersion(versions.getLoaderVersions().resolveVersion(args.get("loader"), false));
	}
}
