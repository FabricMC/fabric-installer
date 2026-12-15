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
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Properties;

import javax.swing.AbstractButton;
import javax.swing.ButtonModel;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.KeyStroke;
import javax.swing.Painter;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.DimensionUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.InsetsUIResource;
import javax.swing.plaf.nimbus.NimbusLookAndFeel;
import javax.swing.text.DefaultEditorKit;

import net.fabricmc.installer.util.OperatingSystem;

public final class InstallerTheme {
	private static final String OVERRIDES = "Nimbus.Overrides";
	private static final String PRIMARY = "Installer.primaryButton";
	private static final String BORDERLESS = "Installer.borderlessButton";
	private static final Painter<JComponent> EMPTY_PAINTER = (graphics, component, width, height) -> { };

	private InstallerTheme() {
	}

	public static void install(boolean dark) {
		Properties palette = new Properties();
		String resource = dark ? "theme/dark.properties" : "theme/light.properties";

		try (InputStream input = InstallerTheme.class.getResourceAsStream(resource)) {
			palette.load(input);
			UIManager.setLookAndFeel(new NimbusLookAndFeel());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} catch (UnsupportedLookAndFeelException e) {
			throw new IllegalStateException("Unable to initialize the installer theme", e);
		}

		UIDefaults defaults = UIManager.getLookAndFeelDefaults();
		defaults.putIfAbsent(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		palette.forEach((key, value) -> defaults.put(key, Color.decode((String) value)));

		Color foreground = uiColor("Installer.foreground");
		Color background = uiColor("Installer.background");
		Color field = uiColor("Installer.field");
		Color selection = uiColor("Installer.selectionBackground");
		Color selectedText = uiColor("Installer.selectionForeground");
		Painter<JComponent> scrollThumb = scrollThumb(color("Installer.scrollThumb"));
		Painter<JComponent> activeScrollThumb = scrollThumb(color("Installer.scrollThumbActive"));
		defaults.put("control", background);
		defaults.put("text", foreground);
		defaults.put("nimbusBase", uiColor("Installer.primary"));
		defaults.put("nimbusBlueGrey", uiColor("Installer.border"));
		defaults.put("nimbusFocus", uiColor("Installer.primary"));
		defaults.put("nimbusLightBackground", field);
		defaults.put("nimbusDisabledText", uiColor("Installer.disabledText"));
		defaults.put("nimbusSelectionBackground", selection);
		defaults.put("nimbusSelectedText", selectedText);
		defaults.putDefaults(new Object[]{
				"defaultFont", new FontUIResource(Font.SANS_SERIF, Font.PLAIN, 15),
				"textForeground", foreground,
				"Panel.background", background,
				"FileChooser.background", background,
				"FileChooser[Enabled].backgroundPainter", EMPTY_PAINTER,
				"TableHeader.background", uiColor("Installer.button"),
				"TableHeader.foreground", foreground,
				"Table.background", field,
				"Table.foreground", foreground,
				"Table.alternateRowColor", field,
				"Table[Enabled+Selected].textBackground", selection,
				"Table[Enabled+Selected].textForeground", selectedText,
				"OptionPane.background", background,
				"Label.foreground", foreground,
				"TextArea.foreground", foreground,
				"TextArea.background", field,
				"List.background", field,
				"List[Selected].textBackground", selection,
				"List[Selected].textForeground", selectedText,
				"Viewport.background", field,
				"Button.contentMargins", new InsetsUIResource(6, 14, 6, 14),
				"TextField.contentMargins", new InsetsUIResource(5, 9, 5, 9),
				"ComboBox.contentMargins", new InsetsUIResource(1, 5, 1, 4),
				"ComboBox:\"ComboBox.renderer\"[Selected].textForeground", foreground,
				"ComboBox:\"ComboBox.listRenderer\".background", field,
				"ComboBox:\"ComboBox.listRenderer\"[Selected].background", selection,
				"ComboBox:\"ComboBox.listRenderer\"[Selected].textForeground", selectedText,
				"ScrollBar.background", field,
				"ScrollBar.thumbHeight", 12,
				"ScrollBar.minimumThumbSize", new DimensionUIResource(24, 24),
				"ScrollBar.incrementButtonGap", 0,
				"ScrollBar.decrementButtonGap", 0,
				"ScrollBar.buttonSize", new DimensionUIResource(0, 0),
				"ScrollBar:\"ScrollBar.button\".size", 0,
				"ScrollBar:ScrollBarThumb[Enabled].backgroundPainter", scrollThumb,
				"ScrollBar:ScrollBarThumb[MouseOver].backgroundPainter", activeScrollThumb,
				"ScrollBar:ScrollBarThumb[Pressed].backgroundPainter", activeScrollThumb,
				"Separator[Enabled].backgroundPainter", (Painter<JComponent>) InstallerTheme::paintSeparator
		});

		replacePainters(defaults, "TableHeader:\"TableHeader.renderer\"[", "backgroundPainter", (graphics, component, width, height) -> {
			graphics.setColor(color("Installer.button"));
			graphics.fillRect(0, 0, width, height);
			graphics.setColor(color("Installer.border"));
			PixelGrid grid = new PixelGrid(graphics);
			double thickness = grid.thickness(1);
			graphics.fill(new Rectangle2D.Double(grid.x(width) - thickness, grid.y(0), thickness, grid.y(height) - grid.y(0)));
		});
		replacePainters(defaults, "Button[", "backgroundPainter", InstallerTheme::paintButton);
		replacePainters(defaults, "ToggleButton[", "backgroundPainter", InstallerTheme::paintButton);
		replacePainters(defaults, "TextField[", "backgroundPainter", InstallerTheme::paintField);
		replacePainters(defaults, "TextField[", "borderPainter", EMPTY_PAINTER);
		replacePainters(defaults, "EditorPane[", "backgroundPainter", EMPTY_PAINTER);
		replacePainters(defaults, "TextArea[", "backgroundPainter", (graphics, component, width, height) -> {
			graphics.setColor(field);
			graphics.fillRect(0, 0, width, height);
		});
		replacePainters(defaults, "ComboBox[", "backgroundPainter", InstallerTheme::paintField);
		replacePainters(defaults, "ComboBox:\"ComboBox.arrowButton\"[", "foregroundPainter", InstallerTheme::paintArrow);
		replacePainters(defaults, "CheckBox[", "iconPainter", InstallerTheme::paintCheckBox);
		replacePainters(defaults, "ScrollBar:ScrollBarTrack[", "backgroundPainter", EMPTY_PAINTER);
		replacePainters(defaults, "ScrollPane[", "borderPainter",
				(graphics, component, width, height) -> paintSurface(graphics, width, height, null, border(component), 10));

		if (OperatingSystem.CURRENT == OperatingSystem.MACOS) {
			for (String component : new String[]{"TextField", "TextArea", "EditorPane"}) {
				InputMap keys = (InputMap) defaults.get(component + ".focusInputMap");
				keys.put(KeyStroke.getKeyStroke("meta A"), DefaultEditorKit.selectAllAction);
				keys.put(KeyStroke.getKeyStroke("meta C"), DefaultEditorKit.copyAction);
				keys.put(KeyStroke.getKeyStroke("meta V"), DefaultEditorKit.pasteAction);
				keys.put(KeyStroke.getKeyStroke("meta X"), DefaultEditorKit.cutAction);
			}
		}
	}

	private static Painter<JComponent> scrollThumb(Color color) {
		return (graphics, component, width, height) -> {
			Graphics2D drawing = (Graphics2D) graphics.create();
			drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			drawing.setColor(color);
			int diameter = Math.min(width, height) - 4;
			drawing.fill(new PixelGrid(drawing).roundedRect(2, 2, width - 2, height - 2, diameter));
			drawing.dispose();
		};
	}

	public static void primaryButton(JButton button) {
		button.putClientProperty(PRIMARY, true);
		button.setFont(button.getFont().deriveFont(Font.BOLD));
		setTextColor(button, "Button", "Installer.primaryText");
	}

	public static void setTextColor(JComponent component, String region, String colorKey) {
		if (colorKey == null) {
			component.putClientProperty(OVERRIDES, null);
			return;
		}

		UIDefaults overrides = new UIDefaults();
		overrides.put(region + "[Enabled].textForeground", (UIDefaults.ActiveValue) defaults -> uiColor(colorKey));
		component.putClientProperty(OVERRIDES, overrides);
	}

	public static void linkButton(JButton button) {
		borderlessButton(button);
		setTextColor(button, "Button", "Component.linkColor");
	}

	public static JEditorPane messagePane(String body) {
		JEditorPane pane = new JEditorPane("text/html", "");
		pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true);
		pane.setOpaque(false);
		pane.setEditable(false);
		styleMessage(pane, body);
		pane.addPropertyChangeListener("UI", event -> styleMessage(pane, body));
		return pane;
	}

	private static void styleMessage(JEditorPane pane, String body) {
		Color foreground = color("Label.foreground");
		Color link = color("Component.linkColor");
		pane.setFont(UIManager.getFont("Label.font").deriveFont(Font.PLAIN));
		pane.setForeground(foreground);
		pane.setText(String.format(Locale.ROOT,
				"<html><head><style>body { font-family: sans-serif; color: #%06x; } a { color: #%06x; }</style></head><body>%s</body></html>",
				foreground.getRGB() & 0xFFFFFF, link.getRGB() & 0xFFFFFF, body));
	}

	static void borderlessButton(JButton button) {
		button.putClientProperty(BORDERLESS, true);
	}

	private static void replacePainters(UIDefaults defaults, String prefix, String suffix, Painter<JComponent> painter) {
		for (Object key : defaults.keySet()) {
			if (key instanceof String && ((String) key).startsWith(prefix) && ((String) key).endsWith(suffix)) {
				defaults.put(key, painter);
			}
		}
	}

	private static Color color(String key) {
		return UIManager.getColor(key);
	}

	private static Color uiColor(String key) {
		return new ColorUIResource(color(key));
	}

	private static Color border(JComponent component) {
		return color(component.isFocusOwner() ? "Installer.primary" : "Installer.border");
	}

	private static void paintSurface(Graphics2D graphics, int width, int height, Color fill, Color outline, int arc) {
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		PixelGrid grid = new PixelGrid(graphics);
		double thickness = grid.thickness(1);
		RoundRectangle2D outer = grid.roundedRect(0, 0, width, height, arc);
		double innerArc = Math.max(0, arc - 2 * thickness);
		RoundRectangle2D inner = new RoundRectangle2D.Double(outer.getX() + thickness, outer.getY() + thickness,
				outer.getWidth() - 2 * thickness, outer.getHeight() - 2 * thickness, innerArc, innerArc);

		graphics.setColor(outline);

		if (fill == null) {
			Path2D ring = new Path2D.Double(Path2D.WIND_EVEN_ODD);
			ring.append(outer, false);
			ring.append(inner, false);
			graphics.fill(ring);
		} else {
			graphics.fill(outer);
			graphics.setColor(fill);
			graphics.fill(inner);
		}
	}

	private static void paintButton(Graphics2D graphics, JComponent component, int width, int height) {
		ButtonModel model = ((AbstractButton) component).getModel();
		Color outline = border(component);
		Color fill = color("Installer.button");

		if (Boolean.TRUE.equals(component.getClientProperty(BORDERLESS)) && !component.isFocusOwner() && !model.isRollover()) {
			return;
		}

		if (!model.isEnabled()) {
			fill = color("Installer.background");
		} else if (Boolean.TRUE.equals(component.getClientProperty(PRIMARY))) {
			String key = "Installer.primary";

			if (model.isPressed()) {
				key = "Installer.primaryPressed";
			} else if (model.isRollover()) {
				key = "Installer.primaryHover";
			}

			fill = color(key);
			outline = component.isFocusOwner() ? color("Installer.foreground") : fill;
		} else if (model.isSelected() || model.isRollover() || model.isPressed()) {
			fill = color("Installer.selectionBackground");
		}

		paintSurface(graphics, width, height, fill, outline, 10);
	}

	private static void paintField(Graphics2D graphics, JComponent component, int width, int height) {
		paintSurface(graphics, width, height, color("Installer.field"), border(component), 10);
	}

	private static void paintArrow(Graphics2D graphics, JComponent component, int width, int height) {
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		graphics.setColor(color("Installer.secondaryText"));
		float center = width / 2f;
		float middle = height / 2f;
		Path2D chevron = new Path2D.Float();
		chevron.moveTo(center + 2, middle - 4);
		chevron.lineTo(center - 2, middle);
		chevron.lineTo(center + 2, middle + 4);
		graphics.draw(chevron);
	}

	private static void paintCheckBox(Graphics2D graphics, JComponent component, int width, int height) {
		ButtonModel model = ((AbstractButton) component).getModel();
		Graphics2D drawing = (Graphics2D) graphics.create();
		drawing.translate((width - 14) / 2f, (height - 14) / 2f);
		Color outline = model.isSelected() ? color("Installer.primary") : border(component);
		paintSurface(drawing, 14, 14, color("Installer.field"), outline, 4);

		if (model.isSelected()) {
			drawing.setColor(outline);
			drawing.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			Path2D check = new Path2D.Float();
			check.moveTo(3.5, 7);
			check.lineTo(6, 9.5);
			check.lineTo(10.5, 4.5);
			drawing.draw(check);
		}

		drawing.dispose();
	}

	private static void paintSeparator(Graphics2D graphics, JComponent component, int width, int height) {
		graphics.setColor(color("Installer.border"));
		PixelGrid grid = new PixelGrid(graphics);
		double thickness = grid.thickness(1);
		double top = grid.y((height - thickness) / 2);
		graphics.fill(new Rectangle2D.Double(grid.x(0), top, grid.x(width) - grid.x(0), thickness));
	}
}
