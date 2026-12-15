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

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;

final class PixelGrid {
	private final AffineTransform transform;

	PixelGrid(Graphics2D graphics) {
		transform = graphics.getTransform();
	}

	double x(double x) {
		return snap(x, transform.getScaleX(), transform.getTranslateX());
	}

	double y(double y) {
		return snap(y, transform.getScaleY(), transform.getTranslateY());
	}

	private static double snap(double position, double scale, double offset) {
		if (scale == 0) {
			return position;
		}

		double pixel = Math.ceil(position * scale + offset - 0.5);
		return (pixel - offset) / scale;
	}

	double thickness(double size) {
		double scale = Math.abs(transform.getScaleX());
		return scale == 0 ? size : Math.max(1, Math.round(size * scale)) / scale;
	}

	RoundRectangle2D roundedRect(double left, double top, double right, double bottom, double arc) {
		double x = x(left);
		double y = y(top);
		return new RoundRectangle2D.Double(x, y, x(right) - x, y(bottom) - y, arc, arc);
	}
}
