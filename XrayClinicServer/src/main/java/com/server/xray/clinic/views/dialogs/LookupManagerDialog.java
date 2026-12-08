package com.server.xray.clinic.views.dialogs;

import com.server.xray.clinic.network.ServerManager;
import com.server.xray.clinic.utils.Colors;
import com.server.xray.clinic.views.panels.LookupManagerPanel;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

public class LookupManagerDialog extends JDialog {

    public LookupManagerDialog(JFrame owner) {
        this(owner, null);
    }

    public LookupManagerDialog(JFrame owner, Runnable onChange) {
        super(owner, "Lookups", true);
        setSize(560, 620);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(new EmptyBorder(10, 10, 10, 10));
        root.setBackground(Colors.BG_MAIN);
        root.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        tabs.setFont(new Font("Segoe UI", Font.PLAIN, 14));

        tabs.addTab("\u0623\u0646\u0648\u0627\u0639 \u0627\u0644\u0635\u0648\u0631", new LookupManagerPanel(
            owner, ServerManager.getLookupDAO("image_type"), "\u0646\u0648\u0639 \u0627\u0644\u0635\u0648\u0631\u0629", onChange));
        tabs.addTab("\u0627\u0644\u0623\u0637\u0628\u0627\u0621 / \u0627\u0644\u0645\u0631\u0627\u0643\u0632", new LookupManagerPanel(
            owner, ServerManager.getLookupDAO("doctor_center"), "\u0627\u0644\u0637\u0628\u064A\u0628 / \u0627\u0644\u0645\u0631\u0643\u0632", onChange));
        tabs.addTab("\u0627\u0644\u0623\u062C\u0647\u0632\u0629", new LookupManagerPanel(
            owner, ServerManager.getLookupDAO("device"), "\u0627\u0644\u062C\u0647\u0627\u0632", onChange));
        tabs.addTab("\u0627\u0644\u0645\u0634\u0631\u0641\u0648\u0646", new LookupManagerPanel(
            owner, ServerManager.getLookupDAO("supervisor"), "\u0627\u0644\u0645\u0634\u0631\u0641", onChange));

        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);
    }
}
