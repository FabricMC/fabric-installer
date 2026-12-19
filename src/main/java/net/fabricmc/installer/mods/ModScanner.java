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

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import mjson.Json;

import net.fabricmc.installer.launcher.LauncherProfiles.Profile;

public final class ModScanner {
	public static final int ICON_SIZE = 48;
	private static final int MAX_IMAGE_DIMENSION = 2048;
	private static final int MAX_METADATA_BYTES = 1024 * 1024;
	private static final int MAX_ICON_BYTES = 4 * 1024 * 1024;

	private ModScanner() {
	}

	/**
	 * Reads display metadata from the top-level JARs in the profile's mods directory.
	 */
	public static List<ModFile> read(Profile profile) throws IOException {
		Path directory = ModDirectory.getPath(profile);
		List<ModFile> mods = new ArrayList<>();

		if (Files.notExists(directory)) {
			return mods;
		}

		try (DirectoryStream<Path> jars = Files.newDirectoryStream(directory, "*.jar")) {
			for (Path jar : jars) {
				if (Thread.currentThread().isInterrupted()) {
					break;
				}

				if (ModDirectory.isModJar(jar)) {
					mods.add(readJar(jar));
				}
			}
		}

		mods.sort(Comparator.comparing(mod -> mod.path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER));
		return mods;
	}

	static ModFile readJar(Path path) {
		String filename = path.getFileName().toString();
		boolean fabric = false;

		try (ZipFile jar = new ZipFile(path.toFile())) {
			ZipEntry entry = jar.getEntry("fabric.mod.json");

			if (entry != null && !entry.isDirectory()) {
				fabric = true;
				Json metadata = Json.read(new String(readEntry(jar, entry, MAX_METADATA_BYTES), StandardCharsets.UTF_8));

				if (metadata != null && metadata.isObject()) {
					Json schema = metadata.at("schemaVersion");
					double schemaVersion = 0;

					if (schema != null) {
						schemaVersion = schema.isNumber() ? schema.asDouble() : -1;
					}

					if (schemaVersion == 0 || schemaVersion == 1) {
						String id = getString(metadata.at("id"), filename);
						String name = getString(metadata.at("name"), id);
						String version = getString(metadata.at("version"), null);
						String iconPath = schemaVersion == 0 ? "assets/" + id + "/icon.png" : selectIcon(metadata.at("icon"));
						return new ModFile(path, name, version, true, readIcon(jar, iconPath));
					}
				}
			}
		} catch (IOException | RuntimeException e) {
			// Keep the file visible even when its archive or metadata is unreadable.
		}

		return new ModFile(path, filename, null, fabric, null);
	}

	private static String selectIcon(Json icon) {
		if (icon == null) {
			return null;
		}

		if (!icon.isObject()) {
			return getString(icon, null);
		}

		TreeMap<Integer, String> sizes = new TreeMap<>();

		for (Map.Entry<String, Json> entry : icon.asJsonMap().entrySet()) {
			try {
				int size = Integer.parseInt(entry.getKey());
				String path = getString(entry.getValue(), null);

				if (size > 0 && path != null) {
					sizes.put(size, path);
				}
			} catch (NumberFormatException e) {
				// Ignore individual invalid size entries.
			}
		}

		Map.Entry<Integer, String> chosen = sizes.ceilingEntry(ICON_SIZE);

		if (chosen == null) {
			chosen = sizes.lastEntry();
		}

		return chosen == null ? null : chosen.getValue();
	}

	private static BufferedImage readIcon(ZipFile jar, String path) {
		ZipEntry entry = path == null ? null : jar.getEntry(path);

		if (entry == null || entry.isDirectory()) {
			return null;
		}

		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(readEntry(jar, entry, MAX_ICON_BYTES)))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

			if (!readers.hasNext()) {
				return null;
			}

			ImageReader reader = readers.next();

			try {
				reader.setInput(input, true, true);
				int dimension = Math.max(reader.getWidth(0), reader.getHeight(0));

				if (dimension > MAX_IMAGE_DIMENSION) {
					return null;
				}

				int subsampling = Math.max(1, dimension / ICON_SIZE);
				ImageReadParam parameters = reader.getDefaultReadParam();
				parameters.setSourceSubsampling(subsampling, subsampling, 0, 0);
				return scaleIcon(reader.read(0, parameters));
			} finally {
				reader.dispose();
			}
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static BufferedImage scaleIcon(BufferedImage image) {
		double scale = (double) ICON_SIZE / Math.max(image.getWidth(), image.getHeight());
		int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
		int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
		BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = scaled.createGraphics();

		try {
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, scale > 1
					? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
					: RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			graphics.drawImage(image, 0, 0, width, height, null);
		} finally {
			graphics.dispose();
		}

		return scaled;
	}

	private static byte[] readEntry(ZipFile jar, ZipEntry entry, int maxBytes) throws IOException {
		if (entry.getSize() > maxBytes) {
			throw new IOException("JAR entry is too large: " + entry.getName());
		}

		try (InputStream input = jar.getInputStream(entry)) {
			ByteArrayOutputStream output = new ByteArrayOutputStream();
			byte[] buffer = new byte[8192];
			int length;

			while ((length = input.read(buffer)) != -1) {
				if (output.size() + length > maxBytes) {
					throw new IOException("JAR entry is too large: " + entry.getName());
				}

				output.write(buffer, 0, length);
			}

			return output.toByteArray();
		}
	}

	private static String getString(Json value, String fallback) {
		if (value == null || !value.isString() || value.asString().isEmpty()) {
			return fallback;
		}

		return value.asString();
	}
}
