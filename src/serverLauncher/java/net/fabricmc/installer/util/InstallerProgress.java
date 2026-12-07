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

package net.fabricmc.installer.util;

import java.text.MessageFormat;
import java.util.Locale;

public interface InstallerProgress {
	InstallerProgress CONSOLE = new InstallerProgress() {
		@Override
		public void updateProgress(String text) {
			System.out.println(text);
		}

		@Override
		public void error(Throwable throwable) {
			throw new RuntimeException(throwable);
		}
	};

	void updateProgress(String text);

	/**
	 * Reports an English message that the full installer can translate using the supplied key.
	 */
	default void updateProgress(String translationKey, String englishMessage, Object... arguments) {
		updateProgress(arguments.length == 0 ? englishMessage : new MessageFormat(englishMessage, Locale.ROOT).format(arguments));
	}

	void error(Throwable throwable);
}
