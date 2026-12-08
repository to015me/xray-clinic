package com.server.xray.clinic.views.components;

import com.server.xray.clinic.utils.Colors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

public class RoundedTextField extends JTextField {
    private int radius = 10;
    private Color borderColor = new Color(200, 200, 200);
    private Color focusBorderColor = Colors.PRIMARY;
    private boolean focused = false;
    
    public RoundedTextField() {
        setOpaque(false);
        setBorder(new EmptyBorder(8, 12, 8, 12));
        setFont(new Font("Segoe UI", Font.PLAIN, 13));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setHorizontalAlignment(JTextField.RIGHT);
        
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
    
    public RoundedTextField(int radius) {
        this();
        this.radius = radius;
    }
    
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        
        g2.setColor(isEnabled() ? Color.WHITE : new Color(241, 245, 249));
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
    
    public void setRadius(int radius) {
        this.radius = radius;
        repaint();
    }
}