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

import static org.junit.Assert.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import mjson.Json;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.fabricmc.installer.launcher.LauncherProfiles.FabricStatus;
import net.fabricmc.installer.launcher.LauncherProfiles.Profile;

public class LauncherProfilesTest {
	@Rule
	public final TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void listsBothLauncherFilesAndDetectsFabricFromTheVersion() throws IOException {
		Path root = temporaryFolder.getRoot().toPath();
		Path gameDirectory = temporaryFolder.newFolder("my-pack").toPath();
		Path desktopProfiles = root.resolve("launcher_profiles.json");
		Path storeProfiles = root.resolve("launcher_profiles_microsoft_store.json");
		writeProfiles(desktopProfiles, Json.object("shared-id",
				Json.object("name", "My pack", "lastVersionId", "renamed-version", "gameDir", gameDirectory.toString())));
		writeProfiles(storeProfiles, Json.object("shared-id",
				Json.object("name", "Vanilla", "lastVersionId", "1.21.1")));
		writeVersion(root, "renamed-version",
				Json.object("libraries", Json.array(Json.object("name", "net.fabricmc:fabric-loader:0.16.14"))));
		writeVersion(root, "1.21.1",
				Json.object("libraries", Json.array(Json.object("name", "com.mojang:logging:1.0.0"))));

		List<Profile> profiles = LauncherProfiles.read(root);

		assertEquals(2, profiles.size());
		Profile fabric = profiles.get(0);
		assertEquals(desktopProfiles, fabric.source);
		assertEquals("shared-id", fabric.id);
		assertEquals("My pack", fabric.name);
		assertEquals("renamed-version", fabric.versionId);
		assertEquals(gameDirectory, fabric.gameDirectory);
		assertEquals(FabricStatus.FABRIC, fabric.fabricStatus);

		Profile vanilla = profiles.get(1);
		assertEquals(storeProfiles, vanilla.source);
		assertEquals("shared-id", vanilla.id);
		assertEquals(root, vanilla.gameDirectory);
		assertEquals(FabricStatus.NOT_FABRIC, vanilla.fabricStatus);
	}

	@Test
	public void detectsFabricThroughAnInheritedVersion() throws IOException {
		Path root = temporaryFolder.getRoot().toPath();
		writeProfiles(root.resolve("launcher_profiles.json"), Json.object("custom",
				Json.object("lastVersionId", "custom-version", "gameDir", "instances/custom")));
		writeVersion(root, "custom-version", Json.object("inheritsFrom", "fabric-base"));
		writeVersion(root, "fabric-base",
				Json.object("libraries", Json.array(Json.object("name", "net.fabricmc:fabric-loader:0.16.14"))));

		Profile profile = LauncherProfiles.read(root).get(0);

		assertEquals("custom", profile.name);
		assertEquals(root.resolve("instances/custom"), profile.gameDirectory);
		assertEquals(FabricStatus.FABRIC, profile.fabricStatus);
	}

	@Test
	public void reportsUnknownForMissingMalformedOrCyclicVersionMetadata() throws IOException {
		Path root = temporaryFolder.getRoot().toPath();
		Path profileFile = root.resolve("launcher_profiles.json");
		writeVersion(root, "cycle-a", Json.object("inheritsFrom", "cycle-b"));
		writeVersion(root, "cycle-b", Json.object("inheritsFrom", "cycle-a"));
		Path malformed = root.resolve("versions/malformed/malformed.json");
		Files.createDirectories(malformed.getParent());
		Files.write(malformed, "{broken".getBytes(StandardCharsets.UTF_8));

		for (String versionId : new String[] {"missing", "malformed", "cycle-a"}) {
			writeProfiles(profileFile, Json.object("custom", Json.object("lastVersionId", versionId)));

			Profile profile = LauncherProfiles.read(root).get(0);

			assertEquals(versionId, profile.versionId);
			assertEquals(FabricStatus.UNKNOWN, profile.fabricStatus);
		}
	}

	private static void writeProfiles(Path path, Json profiles) throws IOException {
		Files.write(path, Json.object("profiles", profiles).toString().getBytes(StandardCharsets.UTF_8));
	}

	private static void writeVersion(Path root, String versionId, Json version) throws IOException {
		Path directory = root.resolve("versions").resolve(versionId);
		Files.createDirectories(directory);
		Files.write(directory.resolve(versionId + ".json"), version.toString().getBytes(StandardCharsets.UTF_8));
	}
}
