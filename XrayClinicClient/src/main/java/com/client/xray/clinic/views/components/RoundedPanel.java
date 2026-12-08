package com.client.xray.clinic.views.components;

import com.client.xray.clinic.utils.Colors;
import javax.swing.*;
import java.awt.*;

public class RoundedPanel extends JPanel {
    private int radius = 15;
    private Color borderColor = Colors.BORDER;
    private Color backgroundColor = Colors.CARD_BG;
    private boolean showShadow = true;
    
    public RoundedPanel() {
        setOpaque(false);
    }
    
    public RoundedPanel(int radius) {
        this.radius = radius;
        setOpaque(false);
    }
    
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        
        if (showShadow) {
            g2.setColor(Colors.CARD_SHADOW);
            g2.fillRoundRect(2, 2, getWidth() - 3, getHeight() - 3, radius, radius);
        }
        
        g2.setColor(backgroundColor);
        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        
        g2.setColor(borderColor);
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        
        g2.dispose();
        super.paintComponent(g);
    }
    
    public void setColors(Color bg, Color border) {
        this.backgroundColor = bg;
        this.borderColor = border;
        repaint();
    }
    
    public void setShowShadow(boolean showShadow) {
        this.showShadow = showShadow;
        repaint();
    }
    
    public void setRadius(int radius) {
        this.radius = radius;
        repaint();
    }
}