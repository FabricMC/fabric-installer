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

import net.fabricmc.installer.util.OperatingSystem;

final class NativePlatformProvider {
	private static final NativePlatform FALLBACK = new NativePlatform() {
	};
	static final NativePlatform INSTANCE = create();

	private NativePlatformProvider() {
	}

	private static NativePlatform create() {
		try {
			return switch (OperatingSystem.CURRENT) {
			case WINDOWS -> new WindowsNativePlatform();
			case MACOS -> new MacOSNativePlatform();
			default -> FALLBACK;
			};
		} catch (LinkageError | RuntimeException exception) {
			return FALLBACK;
		}
	}
}
