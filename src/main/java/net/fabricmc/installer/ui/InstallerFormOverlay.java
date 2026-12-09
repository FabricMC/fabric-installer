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
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionListener;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.io.PrintWriter;
import java.io.StringWriter;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicProgressBarUI;

import net.fabricmc.installer.util.Localization;

public final class InstallerFormOverlay extends JPanel {
	private final CardLayout cards = new CardLayout();
	private final BlurredBackdrop overlay;
	private final JPanel status = new JPanel();
	private final JLabel progressLabel = new JLabel();

	public InstallerFormOverlay(JPanel form) {
		setLayout(cards);
		overlay = new BlurredBackdrop(form);
		overlay.setLayout(new GridBagLayout());

		status.setLayout(new BoxLayout(status, BoxLayout.Y_AXIS));
		status.setOpaque(false);
		overlay.add(status);

		add(form, "form");
		add(overlay, "status");
	}

	public void showProgress(String message) {
		status.removeAll();
		JProgressBar progress = new LoadingSpinner();
		progress.getAccessibleContext().setAccessibleName(message);
		addStatus(progress, 10);
		addStatus(progressLabel, 0);
		updateProgress(message);
		showStatus();
	}

	public void updateProgress(String message) {
		progressLabel.setText(message);
	}

	public void showForm() {
		cards.show(this, "form");
		status.removeAll();
		overlay.clearImage();
	}

	public void showError(String message, Throwable error) {
		status.removeAll();

		addErrorIcon();
		addStatus(new JLabel(message), 12);

		JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
		actions.setOpaque(false);
		JButton details = new JButton(Localization.BUNDLE.getString("prompt.error.details.show"));
		details.addActionListener(event -> showDetails(details, message, error));
		actions.add(details);
		JButton ok = new JButton(UIManager.getString("OptionPane.okButtonText"));
		InstallerTheme.primaryButton(ok);
		ok.addActionListener(event -> showForm());
		actions.add(ok);
		addStatus(actions, 0);
		showStatus();
	}

	public void showConfirmation(String message, String confirmLabel, Runnable onConfirm) {
		status.removeAll();

		addErrorIcon();
		JTextArea prompt = new JTextArea(message, 0, 36);
		prompt.setEditable(false);
		prompt.setOpaque(false);
		prompt.setLineWrap(true);
		prompt.setWrapStyleWord(true);
		prompt.setCaretPosition(0);
		prompt.setSize(prompt.getPreferredSize().width, Short.MAX_VALUE);
		JScrollPane promptScroll = new JScrollPane(prompt, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		promptScroll.setBorder(null);
		promptScroll.setOpaque(false);
		promptScroll.getViewport().setOpaque(false);
		Dimension size = promptScroll.getPreferredSize();
		promptScroll.setPreferredSize(new Dimension(size.width, Math.min(120, size.height)));
		addStatus(promptScroll, 12);

		JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
		actions.setOpaque(false);
		JButton cancel = new JButton(UIManager.getString("OptionPane.cancelButtonText"));
		ActionListener cancelConfirmation = event -> showForm();
		cancel.addActionListener(cancelConfirmation);
		JButton confirm = new JButton(confirmLabel);
		InstallerTheme.primaryButton(confirm);
		confirm.addActionListener(event -> {
			showForm();
			onConfirm.run();
		});
		actions.add(cancel);
		actions.add(confirm);
		KeyStroke escape = KeyStroke.getKeyStroke("ESCAPE");
		actions.registerKeyboardAction(cancelConfirmation, escape, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
		promptScroll.registerKeyboardAction(cancelConfirmation, escape, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
		addStatus(actions, 0);
		showStatus();
		cancel.requestFocusInWindow();
	}

	public void showSuccess(JComponent message) {
		showMessage(message, Localization.BUNDLE.getString("progress.done"), this::showForm);
	}

	public void showMessage(JComponent message, String buttonLabel, Runnable action) {
		status.removeAll();

		addStatus(message, 14);

		JButton button = new JButton(buttonLabel);
		InstallerTheme.primaryButton(button);
		button.addActionListener(event -> action.run());
		addStatus(button, 0);
		showStatus();
		button.requestFocusInWindow();
	}

	private void showStatus() {
		overlay.clearImage();
		cards.show(this, "status");
		status.revalidate();
		repaint();
	}

	private void addStatus(JComponent component, int gap) {
		component.setAlignmentX(CENTER_ALIGNMENT);
		status.add(component);

		if (gap > 0) {
			status.add(Box.createVerticalStrut(gap));
		}
	}

	private void addErrorIcon() {
		JLabel icon = new JLabel("!");
		icon.setFont(icon.getFont().deriveFont(Font.BOLD, 30f));
		InstallerTheme.setTextColor(icon, "Label", "Installer.error");
		addStatus(icon, 6);
	}

	public static void showDetails(Component parent, String message, Throwable error) {
		StringWriter stackTrace = new StringWriter();
		error.printStackTrace(new PrintWriter(stackTrace));
		JTextArea trace = new JTextArea(stackTrace.toString(), 14, 56);
		trace.setEditable(false);
		trace.setFont(new Font(Font.MONOSPACED, Font.PLAIN, trace.getFont().getSize()));
		trace.setTabSize(2);
		trace.setCaretPosition(0);

		Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
		JDialog dialog = new JDialog(owner, message, Dialog.ModalityType.DOCUMENT_MODAL);
		dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		JButton close = new JButton(Localization.BUNDLE.getString("window.close"));
		InstallerTheme.primaryButton(close);
		close.addActionListener(event -> dialog.dispose());
		JPanel footer = new JPanel(new BorderLayout());
		footer.add(close, BorderLayout.LINE_END);
		JPanel content = new JPanel(new BorderLayout(0, 12));
		content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		content.add(new JScrollPane(trace), BorderLayout.CENTER);
		content.add(footer, BorderLayout.SOUTH);
		dialog.setContentPane(content);
		dialog.getRootPane().setDefaultButton(close);
		dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
		dialog.pack();
		dialog.setLocationRelativeTo(dialog.getOwner());
		dialog.setVisible(true);
	}

	private static final class LoadingSpinner extends JProgressBar {
		private static final long ROTATION_NANOS = 1_800_000_000L;

		LoadingSpinner() {
			Dimension size = new Dimension(30, 30);
			setMinimumSize(size);
			setPreferredSize(size);
			setMaximumSize(size);
			setIndeterminate(true);
		}

		@Override
		public void updateUI() {
			setUI(new BasicProgressBarUI() {
				private final long started = System.nanoTime();

				@Override
				protected void setAnimationIndex(int index) {
					super.setAnimationIndex(index);
					progressBar.repaint();
				}

				@Override
				protected void paintIndeterminate(Graphics graphics, JComponent component) {
					Graphics2D drawing = (Graphics2D) graphics.create();
					drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					drawing.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					int diameter = 18;
					float left = (component.getWidth() - diameter) / 2f;
					float top = (component.getHeight() - diameter) / 2f;
					drawing.setColor(UIManager.getColor("Installer.border"));
					drawing.draw(new Ellipse2D.Float(left, top, diameter, diameter));
					drawing.setColor(UIManager.getColor("Component.linkColor"));
					long elapsed = (System.nanoTime() - started) % ROTATION_NANOS;
					float angle = 90 - 360f * elapsed / ROTATION_NANOS;
					drawing.draw(new Arc2D.Float(left, top, diameter, diameter, angle, -100, Arc2D.OPEN));
					drawing.dispose();
				}
			});
			setOpaque(false);
			setBorderPainted(false);
		}
	}
}
