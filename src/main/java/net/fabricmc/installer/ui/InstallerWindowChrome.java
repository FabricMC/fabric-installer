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

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.awt.geom.RoundRectangle2D;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.event.MouseInputAdapter;

import net.fabricmc.installer.nativeplatform.NativePlatform;
import net.fabricmc.installer.util.Localization;
import net.fabricmc.installer.util.OperatingSystem;

public final class InstallerWindowChrome extends JPanel {
	static final boolean NATIVE_TITLE_BAR = OperatingSystem.CURRENT == OperatingSystem.MACOS
			&& Integer.getInteger("java.specification.version", 0) >= 17;
	private static final int RESIZE_MARGIN = 5;
	private static final int CONTROL_INSET = 13;
	private static final int DRAG_HEIGHT = 56;
	private static final int CORNER_DIAMETER = 20;

	private final JFrame window;

	public InstallerWindowChrome(JFrame window, JPanel sidebar, JPanel pages) {
		super(new BorderLayout());
		this.window = window;

		JPanel content = new JPanel(new BorderLayout());
		content.add(sidebar, BorderLayout.WEST);
		content.add(pages, BorderLayout.CENTER);

		if (NATIVE_TITLE_BAR) {
			window.getRootPane().putClientProperty("apple.awt.fullWindowContent", true);
			window.getRootPane().putClientProperty("apple.awt.transparentTitleBar", true);
			window.getRootPane().putClientProperty("apple.awt.windowTitleVisible", false);
			add(content, BorderLayout.CENTER);
			return;
		}

		window.setUndecorated(true);
		JPanel controls = new JPanel(new FlowLayout(FlowLayout.TRAILING, 3, 0));
		controls.setOpaque(false);
		controls.add(windowButton(WindowIcon.MINIMIZE, "window.minimize",
				() -> window.setExtendedState(window.getExtendedState() | JFrame.ICONIFIED)));
		controls.add(windowButton(WindowIcon.CLOSE, "window.close",
				() -> window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING))));

		JPanel dragArea = new JPanel();
		dragArea.setOpaque(false);

		JComponent resizeArea = new JComponent() {
			@Override
			public boolean contains(int x, int y) {
				return window.isResizable() && super.contains(x, y)
						&& (resizeDirection(x, getWidth()) != 0 || resizeDirection(y, getHeight()) != 0);
			}
		};

		JLayeredPane layers = new JLayeredPane() {
			@Override
			public Dimension getPreferredSize() {
				return content.getPreferredSize();
			}

			@Override
			public void doLayout() {
				content.setBounds(0, 0, getWidth(), getHeight());
				dragArea.setBounds(0, 0, getWidth(), DRAG_HEIGHT);
				resizeArea.setBounds(0, 0, getWidth(), getHeight());
				Dimension size = controls.getPreferredSize();
				controls.setBounds(getWidth() - size.width - CONTROL_INSET, CONTROL_INSET, size.width, size.height);
			}
		};
		layers.add(content, JLayeredPane.DEFAULT_LAYER);
		layers.add(dragArea, JLayeredPane.PALETTE_LAYER);
		layers.add(controls, JLayeredPane.MODAL_LAYER);
		layers.add(resizeArea, JLayeredPane.DRAG_LAYER);
		add(layers, BorderLayout.CENTER);

		WindowDrag drag = new WindowDrag(resizeArea);

		for (Component surface : new Component[]{resizeArea, dragArea}) {
			surface.addMouseListener(drag);
			surface.addMouseMotionListener(drag);
		}
	}

	public void enableRoundedCorners() {
		// A custom window shape prevents Windows from rounding the corners itself.
		if (NATIVE_TITLE_BAR || NativePlatform.get().requestRoundedCorners(window.getTitle())) {
			return;
		}

		updateWindowShape();
		window.addComponentListener(new ComponentAdapter() {
			@Override
			public void componentResized(ComponentEvent event) {
				updateWindowShape();
			}
		});
		window.addPropertyChangeListener("graphicsConfiguration", event -> SwingUtilities.invokeLater(this::updateWindowShape));
	}

	private void updateWindowShape() {
		GraphicsDevice device = window.getGraphicsConfiguration().getDevice();

		if (device.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT)) {
			window.setShape(new RoundRectangle2D.Float(0, 0, window.getWidth(), window.getHeight(), CORNER_DIAMETER, CORNER_DIAMETER));
		} else if (window.getShape() != null) {
			window.setShape(null);
		}
	}

	private static JButton windowButton(WindowIcon icon, String labelKey, Runnable action) {
		JButton button = new JButton(icon);
		String label = Localization.BUNDLE.getString(labelKey);
		button.getAccessibleContext().setAccessibleName(label);
		button.setToolTipText(label);
		button.setPreferredSize(new Dimension(32, 28));
		InstallerTheme.borderlessButton(button);
		button.addActionListener(event -> action.run());
		return button;
	}

	private final class WindowDrag extends MouseInputAdapter {
		private final JComponent resizeArea;
		private Point start;
		private Rectangle initialBounds;
		private int horizontal;
		private int vertical;

		WindowDrag(JComponent resizeArea) {
			this.resizeArea = resizeArea;
		}

		@Override
		public void mouseMoved(MouseEvent event) {
			if (event.getComponent() == resizeArea) {
				int x = resizeDirection(event.getX(), resizeArea.getWidth());
				int y = resizeDirection(event.getY(), resizeArea.getHeight());
				resizeArea.setCursor(Cursor.getPredefinedCursor(resizeCursor(x, y)));
			}
		}

		@Override
		public void mousePressed(MouseEvent event) {
			if (!SwingUtilities.isLeftMouseButton(event)) {
				return;
			}

			horizontal = 0;
			vertical = 0;

			if (event.getComponent() == resizeArea) {
				if (!window.isResizable()) {
					return;
				}

				horizontal = resizeDirection(event.getX(), resizeArea.getWidth());
				vertical = resizeDirection(event.getY(), resizeArea.getHeight());

				if (horizontal == 0 && vertical == 0) {
					return;
				}
			}

			start = event.getLocationOnScreen();
			initialBounds = window.getBounds();
		}

		@Override
		public void mouseDragged(MouseEvent event) {
			if (start == null) {
				return;
			}

			int dx = event.getXOnScreen() - start.x;
			int dy = event.getYOnScreen() - start.y;

			if (horizontal == 0 && vertical == 0) {
				window.setLocation(initialBounds.x + dx, initialBounds.y + dy);
				return;
			}

			Dimension minimum = window.getMinimumSize();
			int width = Math.max(minimum.width, initialBounds.width + horizontal * dx);
			int height = Math.max(minimum.height, initialBounds.height + vertical * dy);
			int x = horizontal < 0 ? initialBounds.x + initialBounds.width - width : initialBounds.x;
			int y = vertical < 0 ? initialBounds.y + initialBounds.height - height : initialBounds.y;
			window.setBounds(x, y, width, height);
		}

		@Override
		public void mouseReleased(MouseEvent event) {
			if (SwingUtilities.isLeftMouseButton(event)) {
				start = null;
			}
		}
	}

	private static int resizeDirection(int position, int size) {
		if (position < RESIZE_MARGIN) {
			return -1;
		}

		return position >= size - RESIZE_MARGIN ? 1 : 0;
	}

	private static int resizeCursor(int horizontal, int vertical) {
		if (horizontal == 0) {
			if (vertical == 0) {
				return Cursor.DEFAULT_CURSOR;
			}

			return vertical < 0 ? Cursor.N_RESIZE_CURSOR : Cursor.S_RESIZE_CURSOR;
		}

		if (vertical == 0) {
			return horizontal < 0 ? Cursor.W_RESIZE_CURSOR : Cursor.E_RESIZE_CURSOR;
		}

		if (horizontal < 0) {
			return vertical < 0 ? Cursor.NW_RESIZE_CURSOR : Cursor.SW_RESIZE_CURSOR;
		}

		return vertical < 0 ? Cursor.NE_RESIZE_CURSOR : Cursor.SE_RESIZE_CURSOR;
	}

	private enum WindowIcon implements Icon {
		MINIMIZE, CLOSE;

		@Override
		public int getIconWidth() {
			return 12;
		}

		@Override
		public int getIconHeight() {
			return 12;
		}

		@Override
		public void paintIcon(Component component, Graphics graphics, int x, int y) {
			Graphics2D drawing = (Graphics2D) graphics.create();
			drawing.translate(x, y);
			drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			drawing.setColor(component.getForeground());

			if (this == MINIMIZE) {
				PixelGrid grid = new PixelGrid(drawing);
				double thickness = grid.thickness(1.5);
				double top = grid.y(6 - thickness / 2);
				drawing.fill(new RoundRectangle2D.Double(grid.x(1), top, grid.x(11) - grid.x(1), thickness, thickness, thickness));
			} else {
				drawing.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				drawing.drawLine(3, 3, 9, 9);
				drawing.drawLine(9, 3, 3, 9);
			}

			drawing.dispose();
		}
	}
}
