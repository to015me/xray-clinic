package com.server.xray.clinic.views.components;

import com.server.xray.clinic.utils.Colors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

public class RoundedSearchField extends JTextField {
    private int radius = 20;
    private Color borderColor = Colors.BORDER;
    private Color focusBorderColor = Colors.PRIMARY;
    private Color bgColor = Colors.SEARCH_BG;
    private boolean focused = false;
    
    public RoundedSearchField() {
        setOpaque(false);
        setBorder(new EmptyBorder(8, 40, 8, 15));
        setFont(new Font("Segoe UI", Font.PLAIN, 13));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent evt) {
                focused = true;
                repaint();
            }
            @Override
            public void focusLost(java.awt.event.FocusEvent evt) {
                focused = false;
                repaint();
            }
        });
    }
    
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        
        g2.setColor(bgColor);
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
        
        if (focused) {
            g2.setColor(focusBorderColor);
            g2.setStroke(new BasicStroke(2f));
        } else {
            g2.setColor(borderColor);
            g2.setStroke(new BasicStroke(1f));
        }
        g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        
        g2.dispose();
        super.paintComponent(g);
    }
}