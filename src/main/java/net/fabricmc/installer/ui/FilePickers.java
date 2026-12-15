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

package net.fabricmc.installer.ui;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.io.FilenameFilter;
import java.util.Locale;

import javax.swing.JFileChooser;

import net.fabricmc.installer.nativeplatform.NativePlatform;
import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.OperatingSystem;

public final class FilePickers {
	private static final String MAC_DIRECTORY_MODE = "apple.awt.fileDialogForDirectories";

	private FilePickers() {
	}

	public static File chooseInstallDirectory(Frame owner, File initialDirectory) {
		String title = Localization.BUNDLE.getString("prompt.select.location");

		if (OperatingSystem.CURRENT == OperatingSystem.MACOS) {
			return showFileDialog(owner, title, initialDirectory, true, null);
		}

		return NativePlatform.get().chooseDirectory(owner.getTitle(), title, existingDirectory(initialDirectory),
				() -> chooseSwingDirectory(owner, title, initialDirectory));
	}

	private static File chooseSwingDirectory(Frame owner, String title, File initialDirectory) {
		JFileChooser chooser = new JFileChooser(initialDirectory);
		chooser.setDialogTitle(title);
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		chooser.setAcceptAllFileFilterUsed(false);
		return chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION ? chooser.getSelectedFile() : null;
	}

	public static File chooseLoaderJar(Frame owner) {
		return showFileDialog(owner, "Select Fabric Loader JAR", new File("."), false,
				(directory, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
	}

	public static File[] chooseModJars(Frame owner) {
		return showFileDialog(owner, Localization.BUNDLE.getString("mods.add"), new File(System.getProperty("user.home", ".")),
				false, true, (directory, name) -> name.endsWith(".jar"));
	}

	private static File existingDirectory(File initialDirectory) {
		File directory = initialDirectory.getAbsoluteFile();

		while (directory != null && !directory.isDirectory()) {
			directory = directory.getParentFile();
		}

		return directory;
	}

	private static File showFileDialog(Frame owner, String title, File initialDirectory, boolean directories, FilenameFilter filter) {
		File[] selection = showFileDialog(owner, title, initialDirectory, directories, false, filter);
		return selection.length == 0 ? null : selection[0];
	}

	private static File[] showFileDialog(Frame owner, String title, File initialDirectory, boolean directories, boolean multiple, FilenameFilter filter) {
		FileDialog dialog = new FileDialog(owner, title, FileDialog.LOAD);
		File directory = existingDirectory(initialDirectory);

		if (directory != null) {
			dialog.setDirectory(directory.getPath());
		}

		dialog.setFilenameFilter(filter);
		dialog.setMultipleMode(multiple);

		boolean mac = OperatingSystem.CURRENT == OperatingSystem.MACOS;
		String previousMode = mac ? System.setProperty(MAC_DIRECTORY_MODE, Boolean.toString(directories)) : null;

		try {
			dialog.setVisible(true);
			return dialog.getFiles();
		} finally {
			if (mac) {
				if (previousMode == null) {
					System.clearProperty(MAC_DIRECTORY_MODE);
				} else {
					System.setProperty(MAC_DIRECTORY_MODE, previousMode);
				}
			}

			dialog.dispose();
		}
	}
}
