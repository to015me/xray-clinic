package com.server.xray.clinic.views.components;

import javax.swing.*;
import java.awt.*;

public class RoundedComboBox<E> extends JComboBox<E> {
    private int radius = 10;
    
    public RoundedComboBox(E[] items) {
        super(items);
        
        setOpaque(false);
        setFont(new Font("Segoe UI", Font.PLAIN, 13));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setRenderer(new ComboBoxRenderer());
    }
    
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        
        g2.setColor(Color.WHITE);
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
        
        g2.setColor(new Color(200, 200, 200));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        
        g2.dispose();
        super.paintComponent(g);
    }
    
    private class ComboBoxRenderer extends JPanel implements ListCellRenderer<Object> {
        private JLabel label;
        private JLabel iconLabel;
        
        public ComboBoxRenderer() {
            setLayout(new BorderLayout(8, 0));
            setOpaque(true);
            setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 5));
            
            label = new JLabel();
            label.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            label.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            
            iconLabel = new JLabel();
            iconLabel.setPreferredSize(new Dimension(20, 20));
            
            add(label, BorderLayout.CENTER);
            add(iconLabel, BorderLayout.EAST);
        }
        
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value,
                int index, boolean isSelected, boolean cellHasFocus) {
            
            String text = value != null ? value.toString() : "";
            label.setText(text);
            
            if (isSelected) {
                setBackground(new Color(227, 242, 253));
                label.setForeground(new Color(25, 118, 210));
            } else {
                setBackground(Color.WHITE);
                label.setForeground(new Color(33, 33, 33));
            }
            
            return this;
        }
    }
}