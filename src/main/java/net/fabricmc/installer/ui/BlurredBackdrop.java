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

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;

import javax.swing.JPanel;

final class BlurredBackdrop extends JPanel {
	private static final int BLUR_RADIUS = 7;
	private static final ConvolveOp HORIZONTAL_BLUR = createBlur(true);
	private static final ConvolveOp VERTICAL_BLUR = createBlur(false);

	private final JPanel form;
	private BufferedImage backdrop;
	private Color backdropBackground;

	BlurredBackdrop(JPanel form) {
		this.form = form;
	}

	void clearImage() {
		backdrop = null;
	}

	@Override
	protected void paintComponent(Graphics graphics) {
		int width = getWidth();
		int height = getHeight();
		Color background = getBackground();

		if (width <= 0 || height <= 0) return;

		if (backdrop == null || backdrop.getWidth() != width || backdrop.getHeight() != height || !background.equals(backdropBackground)) {
			backdrop = createBackdrop(width, height, background);
			backdropBackground = background;
		}

		graphics.drawImage(backdrop, 0, 0, null);
	}

	private BufferedImage createBackdrop(int width, int height, Color background) {
		// Pad the form so convolution never leaves sharp pixels at the visible edges.
		BufferedImage image = new BufferedImage(width + 2 * BLUR_RADIUS, height + 2 * BLUR_RADIUS, BufferedImage.TYPE_INT_RGB);
		Graphics2D preview = image.createGraphics();
		preview.setColor(background);
		preview.fillRect(0, 0, image.getWidth(), image.getHeight());
		preview.translate(BLUR_RADIUS, BLUR_RADIUS);

		// The hidden card supplies the backdrop while keeping its controls out of focus traversal.
		form.validate();
		form.printAll(preview);
		preview.dispose();

		BufferedImage blurred = VERTICAL_BLUR.filter(HORIZONTAL_BLUR.filter(image, null), null)
				.getSubimage(BLUR_RADIUS, BLUR_RADIUS, width, height);
		Graphics2D drawing = blurred.createGraphics();
		drawing.setColor(new Color(background.getRed(), background.getGreen(), background.getBlue(), 205));
		drawing.fillRect(0, 0, width, height);
		drawing.dispose();
		return blurred;
	}

	private static ConvolveOp createBlur(boolean horizontal) {
		int size = 2 * BLUR_RADIUS + 1;
		float[] weights = new float[size];
		float total = (BLUR_RADIUS + 1) * (BLUR_RADIUS + 1);

		for (int index = 0; index < size; index++) {
			weights[index] = (BLUR_RADIUS + 1 - Math.abs(index - BLUR_RADIUS)) / total;
		}

		Kernel kernel = horizontal ? new Kernel(size, 1, weights) : new Kernel(1, size, weights);
		return new ConvolveOp(kernel, ConvolveOp.EDGE_NO_OP, null);
	}
}
