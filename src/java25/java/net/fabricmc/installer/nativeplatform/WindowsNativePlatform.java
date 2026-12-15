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

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.io.File;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

final class WindowsNativePlatform implements NativePlatform {
	private static final String LAUNCHER_MUTEX_NAME = "MojangLauncher";
	private static final String PERSONALIZE_KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize";
	private static final String APPS_USE_LIGHT_THEME = "AppsUseLightTheme";

	private static final MemorySegment HKEY_CURRENT_USER = MemorySegment.ofAddress(0x80000001);
	private static final int RRF_RT_REG_DWORD = 0x00000010;
	private static final int ERROR_SUCCESS = 0;
	private static final int DARK_APP_THEME = 0;

	private static final int TRUE = 1;
	private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
	private static final int DWMWA_WINDOW_CORNER_PREFERENCE = 33;
	private static final int DWMWCP_ROUND = 2;

	private static final int SYNCHRONIZE = 0x00100000;
	private static final int ERROR_ACCESS_DENIED = 5;
	private static final String LAST_ERROR = "GetLastError";
	private static final StructLayout CALL_STATE = Linker.Option.captureStateLayout();
	private static final VarHandle CAPTURED_LAST_ERROR = CALL_STATE.varHandle(MemoryLayout.PathElement.groupElement(LAST_ERROR));
	private static final Linker LINKER = Linker.nativeLinker();
	private static final SymbolLookup KERNEL32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
	private static final SymbolLookup ADVAPI32 = SymbolLookup.libraryLookup("advapi32", Arena.global());
	private static final MethodHandle OPEN_MUTEX = LINKER.downcallHandle(KERNEL32.findOrThrow("OpenMutexW"),
			FunctionDescriptor.of(ADDRESS, JAVA_INT, JAVA_INT, ADDRESS), Linker.Option.captureCallState(LAST_ERROR));
	private static final MethodHandle CLOSE_HANDLE = LINKER.downcallHandle(KERNEL32.findOrThrow("CloseHandle"),
			FunctionDescriptor.of(JAVA_INT, ADDRESS));
	private static final MethodHandle REG_GET_VALUE = LINKER.downcallHandle(ADVAPI32.findOrThrow("RegGetValueW"),
			FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS));

	@Override
	public File chooseDirectory(String windowTitle, String title, File initialDirectory, Supplier<File> fallback) {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment window = findWindow(arena, windowTitle);

			if (!window.equals(MemorySegment.NULL)) {
				return WindowsFolderPicker.show(arena, window, title, initialDirectory);
			}
		} catch (Throwable failure) {
			if (failure instanceof Error error && !(error instanceof LinkageError)) {
				throw error;
			}

			failure.printStackTrace();
		}

		return fallback.get();
	}

	@Override
	public boolean isSystemDark() {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment key = arena.allocateFrom(PERSONALIZE_KEY, StandardCharsets.UTF_16LE);
			MemorySegment name = arena.allocateFrom(APPS_USE_LIGHT_THEME, StandardCharsets.UTF_16LE);
			MemorySegment value = arena.allocate(JAVA_INT);
			MemorySegment size = arena.allocateFrom(JAVA_INT, (int) JAVA_INT.byteSize());
			int status = (int) REG_GET_VALUE.invokeExact(HKEY_CURRENT_USER, key, name, RRF_RT_REG_DWORD,
					MemorySegment.NULL, value, size);

			if (status == ERROR_SUCCESS) {
				return value.get(JAVA_INT, 0) == DARK_APP_THEME;
			}
		} catch (Throwable failure) {
			if (failure instanceof Error error && !(error instanceof LinkageError)) {
				throw error;
			}
		}

		return NativePlatform.super.isSystemDark();
	}

	@Override
	public boolean isMojangLauncherOpen() {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment name = arena.allocateFrom(LAUNCHER_MUTEX_NAME, StandardCharsets.UTF_16LE);
			MemorySegment callState = arena.allocate(CALL_STATE);

			try (OwnedHandle mutex = openMutex(name, callState)) {
				// The mutex may belong to a launcher running with higher privileges.
				return mutex != null || getLastError(callState) == ERROR_ACCESS_DENIED;
			}
		} catch (Throwable failure) {
			if (failure instanceof Error error && !(error instanceof LinkageError)) {
				throw error;
			}

			return false;
		}
	}

	@Override
	public boolean requestRoundedCorners(String windowTitle) {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment window = findWindow(arena, windowTitle);

			if (window.equals(MemorySegment.NULL)) {
				return false;
			}

			SymbolLookup dwm = SymbolLookup.libraryLookup("dwmapi", arena);
			MethodHandle setAttribute = LINKER.downcallHandle(dwm.findOrThrow("DwmSetWindowAttribute"),
					FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT));
			setWindowAttribute(arena, setAttribute, window, DWMWA_USE_IMMERSIVE_DARK_MODE, TRUE);
			return setWindowAttribute(arena, setAttribute, window, DWMWA_WINDOW_CORNER_PREFERENCE, DWMWCP_ROUND);
		} catch (Throwable failure) {
			if (failure instanceof Error error && !(error instanceof LinkageError)) {
				throw error;
			}
		}

		return false;
	}

	private static boolean setWindowAttribute(Arena arena, MethodHandle setAttribute, MemorySegment window, int attribute, int value) throws Throwable {
		MemorySegment data = arena.allocateFrom(JAVA_INT, value);
		int result = (int) setAttribute.invokeExact(window, attribute, data, (int) data.byteSize());
		return result == 0;
	}

	private static MemorySegment findWindow(Arena arena, String windowTitle) throws Throwable {
		SymbolLookup user32 = SymbolLookup.libraryLookup("user32", arena);
		MethodHandle findWindow = LINKER.downcallHandle(user32.findOrThrow("FindWindowExW"),
				FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS));
		MethodHandle getProcessId = LINKER.downcallHandle(user32.findOrThrow("GetWindowThreadProcessId"),
				FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS));
		MemorySegment title = arena.allocateFrom(windowTitle, StandardCharsets.UTF_16LE);
		MemorySegment processId = arena.allocate(JAVA_INT);
		long currentProcess = ProcessHandle.current().pid();
		MemorySegment window = MemorySegment.NULL;

		// Another installer may be open with the same localized title, check the pid.
		while (true) {
			window = (MemorySegment) findWindow.invokeExact(MemorySegment.NULL, window, MemorySegment.NULL, title);

			if (window.equals(MemorySegment.NULL)) {
				return MemorySegment.NULL;
			}

			int threadId = (int) getProcessId.invokeExact(window, processId);

			if (threadId != 0 && Integer.toUnsignedLong(processId.get(JAVA_INT, 0)) == currentProcess) {
				return window;
			}
		}
	}

	private static OwnedHandle openMutex(MemorySegment name, MemorySegment callState) throws Throwable {
		MemorySegment handle = (MemorySegment) OPEN_MUTEX.invokeExact(callState, SYNCHRONIZE, 0, name);
		return handle.equals(MemorySegment.NULL) ? null : new OwnedHandle(handle);
	}

	private static int getLastError(MemorySegment callState) {
		return (int) CAPTURED_LAST_ERROR.get(callState, 0L);
	}

	private static final class OwnedHandle implements AutoCloseable {
		private MemorySegment handle;

		private OwnedHandle(MemorySegment handle) {
			this.handle = handle;
		}

		@Override
		public void close() {
			MemorySegment handle = this.handle;

			if (handle.equals(MemorySegment.NULL)) {
				return;
			}

			this.handle = MemorySegment.NULL;

			try {
				int closed = (int) CLOSE_HANDLE.invokeExact(handle);

				if (closed == 0) {
					throw new IllegalStateException("CloseHandle failed");
				}
			} catch (RuntimeException | Error failure) {
				throw failure;
			} catch (Throwable failure) {
				throw new IllegalStateException("Could not close the Windows handle", failure);
			}
		}
	}
}
