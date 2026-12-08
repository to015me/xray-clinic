package com.server.xray.clinic.views.dialogs;

import com.server.xray.clinic.utils.Colors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyEvent;

public class ModernDialog {
    
    public enum DialogType {
        SUCCESS, ERROR, INFO, WARNING
    }
    
    public static boolean showConfirm(Window parent, String message) {
        return showConfirm(parent, "\u062A\u0623\u0643\u064A\u062F \u0627\u0644\u062D\u0630\u0641", "\u062A\u0623\u0643\u064A\u062F \u0627\u0644\u062D\u0630\u0641", "\u0625\u0644\u063A\u0627\u0621", message);
    }
    
    public static boolean showConfirm(Window parent, String title, String confirmText, String cancelText, String message) {
        JDialog dialog = createBaseDialog(parent);
        dialog.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        JPanel mainPanel = createMainPanel();
        
        JPanel headerPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        headerPanel.setOpaque(false);
        headerPanel.add(new JLabel(title));
        
        JTextArea messageArea = createMessageArea(message);
        
        JButton btnConfirm = new JButton(confirmText);
        btnConfirm.setBackground(Colors.ERROR);
        btnConfirm.setForeground(Color.WHITE);
        
        JButton btnCancel = new JButton(cancelText);
        btnCancel.setBackground(Colors.BORDER);
        
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        buttonPanel.setOpaque(false);
        buttonPanel.add(btnConfirm);
        buttonPanel.add(btnCancel);
        
        mainPanel.add(headerPanel, BorderLayout.NORTH);
        mainPanel.add(messageArea, BorderLayout.CENTER);
        mainPanel.add(buttonPanel, BorderLayout.SOUTH);
        
        dialog.setContentPane(mainPanel);
        dialog.pack();
        dialog.setMinimumSize(new Dimension(380, dialog.getHeight()));
        dialog.setLocationRelativeTo(parent);
        
        final boolean[] result = {false};
        btnConfirm.addActionListener(e -> { result[0] = true; dialog.dispose(); });
        btnCancel.addActionListener(e -> dialog.dispose());
        
        dialog.getRootPane().setDefaultButton(btnConfirm);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        SwingUtilities.invokeLater(() -> btnConfirm.requestFocusInWindow());
        
        dialog.setVisible(true);
        return result[0];
    }
    
    public static void show(Window parent, String message, DialogType type) {
        JDialog dialog = createBaseDialog(parent);
        dialog.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        JPanel mainPanel = createMainPanel();
        
        Color color;
        String title;
        
        switch (type) {
            case SUCCESS:
                color = Colors.SUCCESS;
                title = "\u062A\u0645 \u0628\u0646\u062C\u0627\u062D";
                break;
            case ERROR:
                color = Colors.ERROR;
                title = "\u062E\u0637\u0623";
                break;
            case WARNING:
                color = Colors.WARNING;
                title = "\u062A\u062D\u0630\u064A\u0631";
                break;
            default:
                color = Colors.INFO;
                title = "\u0645\u0639\u0644\u0648\u0645\u0629";
                break;
        }
        
        JPanel headerPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        headerPanel.setOpaque(false);
        headerPanel.add(new JLabel(title));
        
        JTextArea messageArea = createMessageArea(message);
        
        JButton okButton = new JButton("\u0645\u0648\u0627\u0641\u0642");
        okButton.setBackground(color);
        okButton.setForeground(Color.WHITE);
        okButton.addActionListener(e -> dialog.dispose());
        
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        buttonPanel.setOpaque(false);
        buttonPanel.add(okButton);
        
        mainPanel.add(headerPanel, BorderLayout.NORTH);
        mainPanel.add(messageArea, BorderLayout.CENTER);
        mainPanel.add(buttonPanel, BorderLayout.SOUTH);
        
        dialog.setContentPane(mainPanel);
        dialog.pack();
        dialog.setMinimumSize(new Dimension(350, dialog.getHeight()));
        dialog.setLocationRelativeTo(parent);
        
        dialog.getRootPane().setDefaultButton(okButton);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        SwingUtilities.invokeLater(() -> okButton.requestFocusInWindow());
        
        dialog.setVisible(true);
    }
    
    private static JDialog createBaseDialog(Window parent) {
        JDialog dialog = new JDialog(parent, "", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        dialog.setBackground(new Color(0, 0, 0, 0));
        return dialog;
    }
    
    private static JPanel createMainPanel() {
        JPanel panel = new JPanel(new BorderLayout(20, 25)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                for (int i = 0; i < 5; i++) {
                    g2.setColor(new Color(0, 0, 0, 5 * (5 - i)));
                    g2.fillRoundRect(i, i, getWidth() - (2 * i), getHeight() - (2 * i), 20, 20);
                }
                g2.setColor(Color.WHITE);
                g2.fillRoundRect(2, 2, getWidth() - 4, getHeight() - 4, 20, 20);
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(25, 25, 20, 25));
        return panel;
    }
    
    private static JTextArea createMessageArea(String message) {
        JTextArea area = new JTextArea(message);
        area.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        area.setForeground(Colors.TEXT_HINT);
        area.setEditable(false);
        area.setOpaque(false);
        area.setWrapStyleWord(true);
        area.setLineWrap(true);
        area.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        area.setBorder(new EmptyBorder(10, 0, 10, 0));
        area.setFocusable(false);
        return area;
    }
    
    public static void showSuccess(Window parent, String message) {
        show(parent, message, DialogType.SUCCESS);
    }
    
    public static void showError(Window parent, String message) {
        show(parent, message, DialogType.ERROR);
    }
    
    public static void showInfo(Window parent, String message) {
        show(parent, message, DialogType.INFO);
    }
    
    public static void showWarning(Window parent, String message) {
        show(parent, message, DialogType.WARNING);
    }

    public static String showInput(Component parent, String title, String message) {
        return JOptionPane.showInputDialog(parent, message, title, JOptionPane.PLAIN_MESSAGE);
    }

    public static String showInput(Component parent, String message) {
        return showInput(parent, "\u0625\u0636\u0627\u0641\u0629 \u062c\u062f\u064a\u062f\u0629", message);
    }
}