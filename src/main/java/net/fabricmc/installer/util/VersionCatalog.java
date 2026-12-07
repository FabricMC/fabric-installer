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

package net.fabricmc.installer.util;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import mjson.Json;

public final class VersionCatalog {
	private final VersionList gameVersions;
	private final VersionList loaderVersions;

	private VersionCatalog(VersionList gameVersions, VersionList loaderVersions) {
		this.gameVersions = gameVersions;
		this.loaderVersions = loaderVersions;
	}

	public static VersionCatalog load() {
		try {
			VersionList loaderVersions = loadVersions("loader", "v2/versions/loader");
			VersionList gameVersions = loadVersions("game", "v2/versions/game");
			return new VersionCatalog(gameVersions, loaderVersions);
		} catch (IOException | RuntimeException e) {
			throw new RuntimeException("Unable to load metadata", e);
		}
	}

	private static VersionList loadVersions(String name, String path) throws IOException {
		return new VersionList(name, FabricService.queryMetaJson(path));
	}

	public VersionList getGameVersions() {
		return gameVersions;
	}

	public VersionList getLoaderVersions() {
		return loaderVersions;
	}

	public static final class VersionList {
		private final String name;
		private final List<String> allVersions;
		private final List<String> stableVersions;

		VersionList(String name, Json metadata) {
			this.name = name;
			List<String> allVersions = new ArrayList<>();
			List<String> stableVersions = new ArrayList<>();

			for (Json entry : metadata.asJsonList()) {
				String version = entry.at("version").asString();
				allVersions.add(version);

				if (entry.at("stable").asBoolean()) {
					stableVersions.add(version);
				}
			}

			this.allVersions = Collections.unmodifiableList(allVersions);
			this.stableVersions = Collections.unmodifiableList(stableVersions);
		}

		public List<String> getVersions(boolean includeSnapshots) {
			return includeSnapshots ? allVersions : stableVersions;
		}

		public String getLatestVersion(boolean includeSnapshots) {
			List<String> versions = getVersions(includeSnapshots);

			if (versions.isEmpty()) {
				versions = allVersions;
			}

			if (versions.isEmpty()) {
				throw new IllegalStateException("No " + name + " versions available");
			}

			return versions.get(0);
		}

		public String resolveVersion(String version, boolean includeSnapshots) {
			if (version == null || version.isEmpty() || version.equalsIgnoreCase("latest")) {
				return getLatestVersion(includeSnapshots);
			}

			if (!allVersions.contains(version)) {
				throw new IllegalArgumentException(String.format("unknown %s version: %s", name, version));
			}

			return version;
		}
	}
}
