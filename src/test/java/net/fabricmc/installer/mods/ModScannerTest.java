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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.imageio.ImageIO;

import mjson.Json;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.fabricmc.installer.launcher.LauncherProfiles;
import net.fabricmc.installer.launcher.LauncherProfiles.Profile;

public class ModScannerTest {
	@Rule
	public final TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void readsVersionZeroWithTheLegacyIconPath() throws IOException {
		Path path = temporaryFolder.getRoot().toPath().resolve("legacy.jar");
		String metadata = Json.object("id", "legacy", "name", "Legacy Mod", "version", "old").toString();
		writeJar(path, metadata, "assets/legacy/icon.png", image(16, 0xff006600));

		ModFile mod = ModScanner.readJar(path);

		assertTrue(mod.fabric);
		assertEquals("Legacy Mod", mod.name);
		assertEquals("old", mod.version);
		assertNotNull(mod.icon);
		assertEquals(48, mod.icon.getWidth());
		assertEquals(48, mod.icon.getHeight());
		assertEquals(0xff006600, mod.icon.getRGB(0, 0));
	}

	@Test
	public void readsVersionOneWithEitherIconFormat() throws IOException {
		Path root = temporaryFolder.getRoot().toPath();
		Path sized = root.resolve("sized.jar");
		Path single = root.resolve("single.jar");
		Path fallback = root.resolve("fallback.jar");
		Json base = Json.object("id", "example", "version", "1.0", "schemaVersion", 1);
		writeJar(sized, base.dup().set("icon", Json.object("32", "small.png", "64", "best.png", "128", "big.png")).toString(),
				"best.png", image(64, 0xff884400));
		writeJar(single, base.dup().set("icon", "icon.png").toString(), "icon.png", image(16, 0xff990099));
		writeJar(fallback, base.dup().set("icon", Json.object("16", "small.png", "32", "fallback.png")).toString(),
				"fallback.png", image(32, 0xff224488));

		ModFile sizedMod = ModScanner.readJar(sized);
		ModFile singleMod = ModScanner.readJar(single);
		ModFile fallbackMod = ModScanner.readJar(fallback);

		assertEquals("example", sizedMod.name);
		assertEquals("1.0", sizedMod.version);
		assertNotNull(sizedMod.icon);
		assertEquals(0xff884400, sizedMod.icon.getRGB(0, 0));
		assertNotNull(singleMod.icon);
		assertEquals(0xff990099, singleMod.icon.getRGB(0, 0));
		assertNotNull(fallbackMod.icon);
		assertEquals(0xff224488, fallbackMod.icon.getRGB(0, 0));
	}

	@Test
	public void keepsUnsupportedAndUnreadableFilesVisibleWithoutInterpretingTheirMetadata() throws IOException {
		Path root = temporaryFolder.getRoot().toPath();
		Path future = root.resolve("future.jar");
		Path malformed = root.resolve("malformed.jar");
		Path plain = root.resolve("plain.jar");
		Path brokenJar = root.resolve("broken.jar");
		writeJar(future, Json.object("schemaVersion", 2, "name", "Ignore me", "version", "2.0", "icon", "icon.png").toString(),
				"icon.png", image(16, 0xff123456));
		writeJar(malformed, "{ broken", null, null);
		writeJar(plain, null, null, null);
		Files.write(brokenJar, new byte[] {0});

		ModFile futureMod = ModScanner.readJar(future);
		ModFile malformedMod = ModScanner.readJar(malformed);

		assertTrue(futureMod.fabric);
		assertEquals("future.jar", futureMod.name);
		assertNull(futureMod.version);
		assertNull(futureMod.icon);
		assertTrue(malformedMod.fabric);
		assertEquals("malformed.jar", malformedMod.name);
		assertFalse(ModScanner.readJar(plain).fabric);
		assertFalse(ModScanner.readJar(brokenJar).fabric);
	}

	@Test
	public void scansOnlyJarFilesInTheProfilesOwnModsDirectory() throws IOException {
		Path root = temporaryFolder.getRoot().toPath();
		Json profiles = Json.object("profiles", Json.object("custom", Json.object("gameDir", "instance")));
		Files.write(root.resolve("launcher_profiles.json"), profiles.toString().getBytes(StandardCharsets.UTF_8));
		Profile profile = LauncherProfiles.read(root).get(0);
		Path modDirectory = profile.gameDirectory.resolve("mods");
		assertTrue(ModScanner.read(profile).isEmpty());
		assertFalse(Files.exists(modDirectory));

		Files.createDirectories(modDirectory.resolve("nested"));
		Path mod = modDirectory.resolve("installed.jar");
		writeJar(mod, null, null, null);
		writeJar(modDirectory.resolve("nested/ignored.jar"), null, null, null);
		writeJar(modDirectory.resolve("disabled.jar.disabled"), null, null, null);
		writeJar(modDirectory.resolve(".hidden.jar"), null, null, null);
		Files.createDirectories(root.resolve("mods"));
		writeJar(root.resolve("mods/default-profile.jar"), null, null, null);

		List<ModFile> mods = ModScanner.read(profile);

		assertEquals(1, mods.size());
		assertEquals(mod, mods.get(0).path);
	}

	private static byte[] image(int size, int color) throws IOException {
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();

		try {
			graphics.setColor(new Color(color, true));
			graphics.fillRect(0, 0, size, size);
		} finally {
			graphics.dispose();
		}

		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		ImageIO.write(image, "png", bytes);
		return bytes.toByteArray();
	}

	private static void writeJar(Path path, String metadata, String iconPath, byte[] icon) throws IOException {
		try (ZipOutputStream jar = new ZipOutputStream(Files.newOutputStream(path))) {
			if (metadata != null) {
				jar.putNextEntry(new ZipEntry("fabric.mod.json"));
				jar.write(metadata.getBytes(StandardCharsets.UTF_8));
				jar.closeEntry();
			}

			if (iconPath != null) {
				jar.putNextEntry(new ZipEntry(iconPath));
				jar.write(icon);
				jar.closeEntry();
			}
		}
	}
}
