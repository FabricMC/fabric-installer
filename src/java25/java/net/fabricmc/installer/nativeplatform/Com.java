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
import static java.nio.charset.StandardCharsets.UTF_16LE;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

final class Com implements AutoCloseable {
	private static final int CLSCTX_INPROC_SERVER = 1;
	private static final int RELEASE = 2;
	private static final Linker LINKER = Linker.nativeLinker();
	private static final SymbolLookup OLE32 = SymbolLookup.libraryLookup("ole32", Arena.global());
	private static final MethodHandle INITIALIZE = LINKER.downcallHandle(OLE32.findOrThrow("OleInitialize"),
			FunctionDescriptor.of(JAVA_INT, ADDRESS));
	private static final MethodHandle UNINITIALIZE = LINKER.downcallHandle(OLE32.findOrThrow("OleUninitialize"),
			FunctionDescriptor.ofVoid());
	private static final MethodHandle IID_FROM_STRING = LINKER.downcallHandle(OLE32.findOrThrow("IIDFromString"),
			FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS));
	private static final MethodHandle CREATE_INSTANCE = LINKER.downcallHandle(OLE32.findOrThrow("CoCreateInstance"),
			FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS));
	private static final MethodHandle FREE = LINKER.downcallHandle(OLE32.findOrThrow("CoTaskMemFree"),
			FunctionDescriptor.ofVoid(ADDRESS));

	private final Arena arena;
	private boolean closed;

	private Com(Arena arena) throws Throwable {
		this.arena = arena;
		check((int) INITIALIZE.invokeExact(NULL));
	}

	static Com initialize(Arena arena) throws Throwable {
		return new Com(arena);
	}

	Object createInstance(String classId, String interfaceId) throws Throwable {
		MemorySegment out = arena.allocate(ADDRESS);
		check((int) CREATE_INSTANCE.invokeExact(guid(classId), NULL, CLSCTX_INPROC_SERVER, guid(interfaceId), out));
		return takeObject(out);
	}

	Object takeObject(MemorySegment out) {
		return new Object(out.get(ADDRESS, 0));
	}

	MemorySegment guid(String value) throws Throwable {
		MemorySegment guid = arena.allocate(16, 4);
		check((int) IID_FROM_STRING.invokeExact(string(value), guid));
		return guid;
	}

	MemorySegment string(String value) {
		return arena.allocateFrom(value, UTF_16LE);
	}

	static void check(int result) {
		if (result < 0) {
			throw new IllegalStateException("COM call failed with HRESULT 0x" + Integer.toHexString(result));
		}
	}

	@Override
	public void close() {
		if (closed) {
			return;
		}

		closed = true;

		try {
			UNINITIALIZE.invokeExact();
		} catch (Throwable failure) {
			throw new IllegalStateException("OleUninitialize failed", failure);
		}
	}

	final class Object implements AutoCloseable {
		private MemorySegment pointer;

		private Object(MemorySegment pointer) {
			this.pointer = pointer;
		}

		MemorySegment pointer() {
			if (pointer.equals(NULL) || closed) {
				throw new IllegalStateException("COM object is closed");
			}

			return pointer;
		}

		private MethodHandle method(int slot, MemoryLayout... arguments) {
			MemorySegment table = pointer().reinterpret(ADDRESS.byteSize()).get(ADDRESS, 0);
			MemorySegment function = table.reinterpret((slot + 1) * ADDRESS.byteSize()).getAtIndex(ADDRESS, slot);
			FunctionDescriptor descriptor = FunctionDescriptor.of(JAVA_INT, arguments).insertArgumentLayouts(0, ADDRESS);
			return LINKER.downcallHandle(function, descriptor).bindTo(pointer);
		}

		int invoke(int slot, MemorySegment argument) throws Throwable {
			return (int) method(slot, ADDRESS).invokeExact(argument);
		}

		void call(int slot, MemorySegment argument) throws Throwable {
			check(invoke(slot, argument));
		}

		void call(int slot, int argument) throws Throwable {
			check((int) method(slot, JAVA_INT).invokeExact(argument));
		}

		int getInt(int slot) throws Throwable {
			MemorySegment out = arena.allocate(JAVA_INT);
			call(slot, out);
			return out.get(JAVA_INT, 0);
		}

		Object getObject(int slot) throws Throwable {
			MemorySegment out = arena.allocate(ADDRESS);
			call(slot, out);
			return takeObject(out);
		}

		String getTaskAllocatedString(int slot, int argument) throws Throwable {
			MemorySegment out = arena.allocate(ADDRESS);
			check((int) method(slot, JAVA_INT, ADDRESS).invokeExact(argument, out));
			MemorySegment value = out.get(ADDRESS, 0);

			try {
				return value.reinterpret(Long.MAX_VALUE).getString(0, UTF_16LE);
			} finally {
				FREE.invokeExact(value);
			}
		}

		@Override
		public void close() {
			if (pointer.equals(NULL)) {
				return;
			}

			try {
				method(RELEASE).invoke();
			} catch (Throwable failure) {
				throw new IllegalStateException("IUnknown.Release failed", failure);
			} finally {
				pointer = NULL;
			}
		}
	}
}
