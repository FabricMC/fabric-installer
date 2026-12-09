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

final class WindowsNativePlatform implements NativePlatform {
	private static final String LAUNCHER_MUTEX_NAME = "MojangLauncher";

	private static final int SYNCHRONIZE = 0x00100000;
	private static final int ERROR_ACCESS_DENIED = 5;
	private static final String LAST_ERROR = "GetLastError";
	private static final StructLayout CALL_STATE = Linker.Option.captureStateLayout();
	private static final VarHandle CAPTURED_LAST_ERROR = CALL_STATE.varHandle(MemoryLayout.PathElement.groupElement(LAST_ERROR));
	private static final SymbolLookup KERNEL32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
	private static final MethodHandle OPEN_MUTEX = Linker.nativeLinker().downcallHandle(KERNEL32.findOrThrow("OpenMutexW"),
			FunctionDescriptor.of(ADDRESS, JAVA_INT, JAVA_INT, ADDRESS), Linker.Option.captureCallState(LAST_ERROR));
	private static final MethodHandle CLOSE_HANDLE = Linker.nativeLinker().downcallHandle(KERNEL32.findOrThrow("CloseHandle"),
			FunctionDescriptor.of(JAVA_INT, ADDRESS));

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
