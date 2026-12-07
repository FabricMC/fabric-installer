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

import java.util.Arrays;

import mjson.Json;
import org.junit.Assert;
import org.junit.Test;

import net.fabricmc.installer.util.VersionCatalog.VersionList;

import static org.junit.Assert.*;

public class VersionCatalogTest {
	@Test
	public void defaultsToFirstStableVersionInMetadataOrder() {
		VersionList versions = new VersionList("loader", Json.array(
				Json.object("version", "0.21.0-beta", "stable", false),
				Json.object("version", "0.20.1", "stable", true),
				Json.object("version", "0.20.0", "stable", true)));

		assertEquals(Arrays.asList("0.20.1", "0.20.0"), versions.getVersions(false));
		assertEquals("0.20.1", versions.getLatestVersion(false));
		assertEquals("0.20.1", versions.resolveVersion("latest", false));
		assertEquals("0.21.0-beta", versions.resolveVersion("latest", true));
		assertEquals("0.21.0-beta", versions.resolveVersion("0.21.0-beta", false));
	}

	@Test
	public void fallsBackToFirstVersionWhenThereAreNoStableVersions() {
		VersionList versions = new VersionList("loader", Json.array(
				Json.object("version", "0.21.0-beta", "stable", false),
				Json.object("version", "0.21.0-alpha", "stable", false)));

		assertEquals("0.21.0-beta", versions.getLatestVersion(false));
	}
}
