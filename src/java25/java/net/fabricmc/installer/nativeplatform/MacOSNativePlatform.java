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
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

final class MacOSNativePlatform implements NativePlatform {
	private static final String LAUNCHER_BUNDLE_ID = "com.mojang.minecraftlauncher";
	private static final String APPEARANCE_KEY = "AppleInterfaceStyle";
	private static final String DARK_APPEARANCE = "Dark";

	private static final Linker LINKER = Linker.nativeLinker();
	private static final SymbolLookup APP_KIT = SymbolLookup.libraryLookup(
			"/System/Library/Frameworks/AppKit.framework/AppKit", Arena.global());
	private static final MemorySegment GLOBAL_DEFAULTS_DOMAIN = APP_KIT.findOrThrow("NSGlobalDomain")
			.reinterpret(ADDRESS.byteSize()).get(ADDRESS, 0);
	private static final MethodHandle GET_CLASS = LINKER.downcallHandle(APP_KIT.findOrThrow("objc_getClass"),
			FunctionDescriptor.of(ADDRESS, ADDRESS));
	private static final MethodHandle REGISTER_SELECTOR = LINKER.downcallHandle(APP_KIT.findOrThrow("sel_registerName"),
			FunctionDescriptor.of(ADDRESS, ADDRESS));
	private static final MemorySegment MESSAGE_SEND = APP_KIT.findOrThrow("objc_msgSend");
	private static final MethodHandle SEND_OBJECT = LINKER.downcallHandle(MESSAGE_SEND,
			FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
	private static final MethodHandle SEND_OBJECT_WITH_ARGUMENT = LINKER.downcallHandle(MESSAGE_SEND,
			FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, ADDRESS));
	private static final MethodHandle SEND_BOOL_WITH_ARGUMENT = LINKER.downcallHandle(MESSAGE_SEND,
			FunctionDescriptor.of(JAVA_BYTE, ADDRESS, ADDRESS, ADDRESS));
	private static final MethodHandle SEND_COUNT = LINKER.downcallHandle(MESSAGE_SEND,
			FunctionDescriptor.of(JAVA_LONG, ADDRESS, ADDRESS));
	private static final MethodHandle SEND_VOID = LINKER.downcallHandle(MESSAGE_SEND,
			FunctionDescriptor.ofVoid(ADDRESS, ADDRESS));

	@Override
	public boolean isSystemDark() {
		try (Arena arena = Arena.ofConfined(); AutoreleasePool pool = new AutoreleasePool(arena)) {
			MemorySegment defaultsClass = classNamed(arena, "NSUserDefaults");
			MemorySegment defaults = (MemorySegment) SEND_OBJECT.invokeExact(defaultsClass, selector(arena, "standardUserDefaults"));
			MemorySegment preferences = (MemorySegment) SEND_OBJECT_WITH_ARGUMENT.invokeExact(defaults,
					selector(arena, "persistentDomainForName:"), GLOBAL_DEFAULTS_DOMAIN);
			MemorySegment appearance = (MemorySegment) SEND_OBJECT_WITH_ARGUMENT.invokeExact(preferences,
					selector(arena, "objectForKey:"), pool.createString(APPEARANCE_KEY));
			return (byte) SEND_BOOL_WITH_ARGUMENT.invokeExact(appearance, selector(arena, "isEqual:"), pool.createString(DARK_APPEARANCE)) != 0;
		} catch (Throwable failure) {
			if (failure instanceof Error error && !(error instanceof LinkageError)) {
				throw error;
			}

			return false;
		}
	}

	@Override
	public boolean isMojangLauncherOpen() {
		try (Arena arena = Arena.ofConfined(); AutoreleasePool pool = new AutoreleasePool(arena)) {
			MemorySegment bundleId = pool.createString(LAUNCHER_BUNDLE_ID);
			MemorySegment applicationClass = classNamed(arena, "NSRunningApplication");
			MemorySegment runningSelector = selector(arena, "runningApplicationsWithBundleIdentifier:");
			MemorySegment applications = (MemorySegment) SEND_OBJECT_WITH_ARGUMENT.invokeExact(applicationClass, runningSelector, bundleId);
			MemorySegment countSelector = selector(arena, "count");
			return (long) SEND_COUNT.invokeExact(applications, countSelector) > 0;
		} catch (Throwable failure) {
			if (failure instanceof Error error && !(error instanceof LinkageError)) {
				throw error;
			}

			return false;
		}
	}

	private static MemorySegment classNamed(Arena arena, String name) throws Throwable {
		return (MemorySegment) GET_CLASS.invokeExact(arena.allocateFrom(name));
	}

	private static MemorySegment selector(Arena arena, String name) throws Throwable {
		return (MemorySegment) REGISTER_SELECTOR.invokeExact(arena.allocateFrom(name));
	}

	private static final class AutoreleasePool implements AutoCloseable {
		private final Arena arena;
		private final MemorySegment drainSelector;
		private MemorySegment pool;

		private AutoreleasePool(Arena arena) throws Throwable {
			this.arena = arena;
			MemorySegment poolClass = classNamed(arena, "NSAutoreleasePool");
			MemorySegment newSelector = selector(arena, "new");
			drainSelector = selector(arena, "drain");
			pool = (MemorySegment) SEND_OBJECT.invokeExact(poolClass, newSelector);

			if (pool.equals(MemorySegment.NULL)) {
				throw new IllegalStateException("Could not create an autorelease pool");
			}
		}

		// The NSString can be used until this pool is drained.
		private MemorySegment createString(String value) throws Throwable {
			MemorySegment stringClass = classNamed(arena, "NSString");
			MemorySegment selector = selector(arena, "stringWithUTF8String:");
			return (MemorySegment) SEND_OBJECT_WITH_ARGUMENT.invokeExact(stringClass, selector, arena.allocateFrom(value));
		}

		@Override
		public void close() {
			MemorySegment pool = this.pool;

			if (pool.equals(MemorySegment.NULL)) {
				return;
			}

			this.pool = MemorySegment.NULL;

			try {
				SEND_VOID.invokeExact(pool, drainSelector);
			} catch (RuntimeException | Error failure) {
				throw failure;
			} catch (Throwable failure) {
				throw new IllegalStateException("Could not drain the autorelease pool", failure);
			}
		}
	}
}
