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

package net.fabricmc.installer.nativeplatform;

import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.io.File;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

final class WindowsFolderPicker {
	private static final String CLSID_FILE_OPEN_DIALOG = "{DC1C5A9C-E88A-4DDE-A5A1-60F82A20AEF7}";
	private static final String IID_FILE_OPEN_DIALOG = "{D57C7288-D4AD-4768-BE02-9D969532D960}";
	private static final String IID_SHELL_ITEM = "{43826D1E-E718-42EE-BC55-A1E261C37BFE}";
	private static final int FOS_PICKFOLDERS = 0x20;
	private static final int FOS_FORCEFILESYSTEM = 0x40;
	private static final int SIGDN_FILESYSPATH = 0x80058000;
	private static final int HRESULT_CANCELLED = 0x800704C7;

	// COM vtable slots
	private static final int SHOW = 3;
	private static final int SET_OPTIONS = 9;
	private static final int GET_OPTIONS = 10;
	private static final int SET_FOLDER = 12;
	private static final int SET_TITLE = 17;
	private static final int GET_RESULT = 20;
	private static final int SHELL_ITEM_GET_DISPLAY_NAME = 5;

	private static final SymbolLookup SHELL32 = SymbolLookup.libraryLookup("shell32", Arena.global());
	private static final MethodHandle CREATE_ITEM = Linker.nativeLinker().downcallHandle(SHELL32.findOrThrow("SHCreateItemFromParsingName"),
			FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS));

	private WindowsFolderPicker() {
	}

	static File show(Arena arena, MemorySegment owner, String title, File initialDirectory) throws Throwable {
		try (Com com = Com.initialize(arena);
				Com.Object dialog = com.createInstance(CLSID_FILE_OPEN_DIALOG, IID_FILE_OPEN_DIALOG)) {
			int options = dialog.getInt(GET_OPTIONS);
			dialog.call(SET_OPTIONS, options | FOS_PICKFOLDERS | FOS_FORCEFILESYSTEM);
			dialog.call(SET_TITLE, com.string(title));

			if (initialDirectory != null) {
				try (Com.Object folder = shellItem(arena, com, initialDirectory)) {
					dialog.call(SET_FOLDER, folder.pointer());
				}
			}

			int result = dialog.invoke(SHOW, owner);

			if (result == HRESULT_CANCELLED) {
				return null;
			}

			Com.check(result);

			try (Com.Object item = dialog.getObject(GET_RESULT)) {
				return new File(item.getTaskAllocatedString(SHELL_ITEM_GET_DISPLAY_NAME, SIGDN_FILESYSPATH));
			}
		}
	}

	private static Com.Object shellItem(Arena arena, Com com, File directory) throws Throwable {
		MemorySegment path = com.string(directory.getPath());
		MemorySegment out = arena.allocate(ADDRESS);
		Com.check((int) CREATE_ITEM.invokeExact(path, NULL, com.guid(IID_SHELL_ITEM), out));
		return com.takeObject(out);
	}
}
