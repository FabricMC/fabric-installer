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

package net.fabricmc.installer.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import mjson.Json;

import net.fabricmc.installer.util.Utils;

public final class LauncherProfiles {
	private static final String FABRIC_LOADER_LIBRARY = "net.fabricmc:fabric-loader:";

	private LauncherProfiles() {
	}

	public static List<Profile> read(Path minecraftDirectory) throws IOException {
		Path directory = minecraftDirectory.toAbsolutePath().normalize();
		Path versionsDirectory = directory.resolve("versions");
		Map<String, FabricStatus> fabricStatuses = new HashMap<>();
		List<Profile> result = new ArrayList<>();

		for (LauncherType launcherType : LauncherType.values()) {
			Path source = directory.resolve(launcherType.profileJsonName);

			if (Files.notExists(source)) {
				continue;
			}

			Json profiles = readObject(source).at("profiles");

			if (profiles == null || profiles.isNull()) {
				continue;
			}

			if (!profiles.isObject()) {
				throw new IOException("Invalid profiles in " + source);
			}

			for (Map.Entry<String, Json> entry : profiles.asJsonMap().entrySet()) {
				Json profile = entry.getValue();

				if (!profile.isObject()) {
					continue;
				}

				String id = entry.getKey();
				String name = getString(profile, "name");
				String versionId = getString(profile, "lastVersionId");
				String gameDir = getString(profile, "gameDir");
				Path gameDirectory;

				try {
					gameDirectory = gameDir == null || gameDir.isEmpty() ? directory : directory.resolve(gameDir).normalize();
				} catch (InvalidPathException e) {
					throw new IOException("Invalid game directory for launcher profile " + id + " in " + source, e);
				}

				FabricStatus fabricStatus = fabricStatuses.computeIfAbsent(versionId, version -> detectFabric(versionsDirectory, version));
				result.add(new Profile(source, id, name == null || name.isEmpty() ? id : name, versionId, gameDirectory, fabricStatus));
			}
		}

		return result;
	}

	private static FabricStatus detectFabric(Path versionsDirectory, String versionId) {
		Set<String> visited = new HashSet<>();

		while (versionId != null && !versionId.isEmpty()) {
			if (!visited.add(versionId)) {
				return FabricStatus.UNKNOWN;
			}

			Json version;

			try {
				Path versionDirectory = versionsDirectory.resolve(versionId).normalize();

				if (!versionsDirectory.equals(versionDirectory.getParent()) || !versionId.equals(versionDirectory.getFileName().toString())) {
					return FabricStatus.UNKNOWN;
				}

				version = readObject(versionDirectory.resolve(versionId + ".json"));
			} catch (IOException | InvalidPathException e) {
				return FabricStatus.UNKNOWN;
			}

			Json libraries = version.at("libraries");

			if (libraries != null && !libraries.isArray()) {
				return FabricStatus.UNKNOWN;
			}

			if (libraries != null) {
				for (Json library : libraries.asJsonList()) {
					String name = library.isObject() ? getString(library, "name") : null;

					if (name != null && name.startsWith(FABRIC_LOADER_LIBRARY) && name.length() > FABRIC_LOADER_LIBRARY.length()) {
						return FabricStatus.FABRIC;
					}
				}
			}

			Json parent = version.at("inheritsFrom");

			if (parent == null) {
				return FabricStatus.NOT_FABRIC;
			}

			versionId = parent.isString() ? parent.asString() : null;
		}

		return FabricStatus.UNKNOWN;
	}

	private static Json readObject(Path path) throws IOException {
		String contents = Utils.readString(path);
		Json json;

		try {
			json = Json.read(contents);
		} catch (RuntimeException e) {
			throw new IOException("Invalid JSON in " + path, e);
		}

		if (json == null || !json.isObject()) {
			throw new IOException("Expected a JSON object in " + path);
		}

		return json;
	}

	private static String getString(Json object, String key) {
		Json value = object.at(key);
		return value != null && value.isString() ? value.asString() : null;
	}

	public enum FabricStatus {
		FABRIC,
		NOT_FABRIC,
		UNKNOWN
	}

	public static final class Profile {
		public final Path source;
		public final String id;
		public final String name;
		public final String versionId;
		public final Path gameDirectory;
		public final FabricStatus fabricStatus;

		private Profile(Path source, String id, String name, String versionId, Path gameDirectory, FabricStatus fabricStatus) {
			this.source = source;
			this.id = id;
			this.name = name;
			this.versionId = versionId;
			this.gameDirectory = gameDirectory;
			this.fabricStatus = fabricStatus;
		}
	}
}
