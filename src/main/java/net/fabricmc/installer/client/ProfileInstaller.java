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

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import mjson.Json;

import net.fabricmc.installer.util.OperatingSystem;
import net.fabricmc.installer.util.Reference;
import net.fabricmc.installer.util.Utils;

public class ProfileInstaller {
	private static final DateFormat ISO_8601 = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ");

	private final Path mcDir;

	public ProfileInstaller(Path mcDir) {
		this.mcDir = mcDir;
	}

	/**
	 * Returns the default Minecraft directory for the current platform.
	 */
	public static Path findDefaultInstallDir() {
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

	public List<LauncherType> getInstalledLauncherTypes() {
		return Arrays.stream(LauncherType.values())
				.filter(launcherType -> Files.exists(mcDir.resolve(launcherType.profileJsonName)))
				.collect(Collectors.toList());
	}

	public void setupProfile(String name, String gameVersion, LauncherType launcherType) throws IOException {
		Path launcherProfiles = mcDir.resolve(launcherType.profileJsonName);

		if (!Files.exists(launcherProfiles)) {
			throw new FileNotFoundException("Could not find " + launcherType.profileJsonName);
		}

		System.out.println("Creating profile");

		Json jsonObject = Json.read(Utils.readString(launcherProfiles));

		Json profiles = jsonObject.at("profiles");

		if (profiles == null) {
			profiles = Json.object();
			jsonObject.set("profiles", profiles);
		}

		String profileName = Reference.LOADER_NAME + "-" + gameVersion;

		Json profile = profiles.at(profileName);

		if (profile == null) {
			profile = createProfile(profileName);
			profiles.set(profileName, profile);
		}

		profile.set("lastVersionId", name);

		Utils.writeToFile(launcherProfiles, jsonObject.toString());

		// Create the mods directory
		Path modsDir = mcDir.resolve("mods");

		if (Files.notExists(modsDir)) {
			Files.createDirectories(modsDir);
		}
	}

	private static Json createProfile(String name) {
		Json jsonObject = Json.object();
		jsonObject.set("name", name);
		jsonObject.set("type", "custom");
		jsonObject.set("created", ISO_8601.format(new Date()));
		jsonObject.set("lastUsed", ISO_8601.format(new Date()));
		jsonObject.set("icon", getProfileIcon());
		return jsonObject;
	}

	private static String getProfileIcon() {
		try (InputStream is = ProfileInstaller.class.getClassLoader().getResourceAsStream("profile_icon.png")) {
			byte[] ret = new byte[4096];
			int offset = 0;
			int len;

			while ((len = is.read(ret, offset, ret.length - offset)) != -1) {
				offset += len;
				if (offset == ret.length) ret = Arrays.copyOf(ret, ret.length * 2);
			}

			return "data:image/png;base64," + Base64.getEncoder().encodeToString(Arrays.copyOf(ret, offset));
		} catch (IOException e) {
			e.printStackTrace();
		}

		return "TNT"; // Fallback to TNT icon if we cant load Fabric icon.
	}

	public enum LauncherType {
		WIN32("launcher_profiles.json"),
		MICROSOFT_STORE("launcher_profiles_microsoft_store.json");

		public final String profileJsonName;

		LauncherType(String profileJsonName) {
			this.profileJsonName = profileJsonName;
		}
	}
}
