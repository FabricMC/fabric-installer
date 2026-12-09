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

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import net.fabricmc.installer.launcher.LauncherProfiles.Profile;

public final class ModDirectory {
	private ModDirectory() {
	}

	public static Path getPath(Profile profile) {
		return profile.gameDirectory.resolve("mods");
	}

	public static void addFile(Profile profile, Path source) throws IOException {
		Path directory = Files.createDirectories(getPath(profile));

		if (!isModJar(source)) {
			throw new IOException("Not a mod JAR: " + source);
		}

		Path destination = directory.resolve(source.getFileName());

		if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) {
			throw new FileAlreadyExistsException(destination.toString());
		}

		Path temporary = Files.createTempFile(directory, ".fabric-installer-", ".tmp");

		try {
			Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
			Files.move(temporary, destination);
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	public static void removeFile(Profile profile, Path file) throws IOException {
		Path directory = getPath(profile);
		Path path = file.toAbsolutePath().normalize();

		if (!directory.equals(path.getParent()) || !isJarName(path) || Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
			throw new IOException("Not a mod file in " + directory + ": " + file);
		}

		Files.deleteIfExists(path);
	}

	static boolean isModJar(Path file) throws IOException {
		return isJarName(file) && Files.isRegularFile(file) && !Files.isHidden(file);
	}

	private static boolean isJarName(Path file) {
		String name = file.getFileName().toString();
		return name.endsWith(".jar") && !name.startsWith(".");
	}
}
