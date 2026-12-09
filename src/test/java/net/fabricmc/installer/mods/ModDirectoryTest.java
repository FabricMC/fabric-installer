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

package net.fabricmc.installer.mods;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import mjson.Json;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.fabricmc.installer.launcher.LauncherProfiles;
import net.fabricmc.installer.launcher.LauncherProfiles.Profile;

public class ModDirectoryTest {
	@Rule
	public final TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void copiesToTheSelectedProfileAndPreservesFilenameCollisions() throws IOException {
		Path root = temporaryFolder.getRoot().toPath();
		Profile profile = createProfile(root);
		Path directory = ModDirectory.getPath(profile);
		Path sourceDirectory = temporaryFolder.newFolder("downloads").toPath();
		Path first = Files.write(sourceDirectory.resolve("first.jar"), new byte[] {1});
		Path second = Files.write(sourceDirectory.resolve("second.jar"), new byte[] {2});

		ModDirectory.addFile(profile, first);
		Files.write(first, new byte[] {3});
		assertThrows(FileAlreadyExistsException.class, () -> ModDirectory.addFile(profile, first));
		ModDirectory.addFile(profile, second);

		assertEquals(root.resolve("custom/mods"), directory);
		assertArrayEquals(new byte[] {1}, Files.readAllBytes(directory.resolve("first.jar")));
		assertArrayEquals(new byte[] {2}, Files.readAllBytes(directory.resolve("second.jar")));
		assertArrayEquals(new byte[] {3}, Files.readAllBytes(first));
		assertFalse(Files.exists(root.resolve("mods")));

		try (Stream<Path> files = Files.list(directory)) {
			assertEquals(2, files.count());
		}
	}

	@Test
	public void removesSelectedJarsOnlyInsideTheProfileDirectory() throws IOException {
		Path root = temporaryFolder.getRoot().toPath();
		Profile profile = createProfile(root);
		Path directory = Files.createDirectories(ModDirectory.getPath(profile));
		Path unrelated = Files.write(root.resolve("outside.jar"), new byte[] {1});
		Path selected = Files.write(directory.resolve("selected.jar"), new byte[] {2});
		Path retained = Files.write(directory.resolve("retained.jar"), new byte[] {3});
		Path textFile = Files.write(directory.resolve("readme.txt"), new byte[] {4});

		assertThrows(IOException.class, () -> ModDirectory.removeFile(profile, unrelated));
		ModDirectory.removeFile(profile, selected);
		assertThrows(IOException.class, () -> ModDirectory.removeFile(profile, textFile));

		assertFalse(Files.exists(selected));
		assertTrue(Files.exists(retained));
		assertTrue(Files.exists(unrelated));
		assertTrue(Files.exists(textFile));
	}

	private static Profile createProfile(Path root) throws IOException {
		Json profiles = Json.object("profiles", Json.object("profile", Json.object("gameDir", "custom")));
		Files.write(root.resolve("launcher_profiles.json"), profiles.toString().getBytes(StandardCharsets.UTF_8));
		return LauncherProfiles.read(root).get(0);
	}
}
