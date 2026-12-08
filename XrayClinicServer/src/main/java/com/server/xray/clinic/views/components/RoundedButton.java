package com.server.xray.clinic.views.components;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

public class RoundedButton extends JButton {
    private int radius = 10;
    private Color bgColor;
    private Color hoverColor;
    private Color textColor;
    private boolean isHovered = false;
    
    public RoundedButton(String text, Color bg, Color hover, Color textColor) {
        super(text);
        this.bgColor = bg;
        this.hoverColor = hover;
        this.textColor = textColor;
        
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setFont(new Font("Segoe UI", Font.BOLD, 13));
        setForeground(textColor);
        setCursor(new Cursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent evt) {
                isHovered = true;
                repaint();
            }
            public void mouseExited(MouseEvent evt) {
                isHovered = false;
                repaint();
            }
        });
    }
    
    public RoundedButton(String text, Icon icon, Color bg, Color hover, Color textColor) {
        super(text, icon);
        this.bgColor = bg;
        this.hoverColor = hover;
        this.textColor = textColor;
        
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setFont(new Font("Segoe UI", Font.BOLD, 13));
        setForeground(textColor);
        setCursor(new Cursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent evt) {
                isHovered = true;
                repaint();
            }
            public void mouseExited(MouseEvent evt) {
                isHovered = false;
                repaint();
            }
        });
    }
    
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        
        g2.setColor(isHovered ? hoverColor : bgColor);
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
        
        g2.dispose();
        super.paintComponent(g);
    }
}