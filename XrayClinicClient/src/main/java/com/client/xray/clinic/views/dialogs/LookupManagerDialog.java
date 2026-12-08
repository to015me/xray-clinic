package com.client.xray.clinic.views.dialogs;

import com.client.xray.clinic.network.ClientManager;
import com.client.xray.clinic.utils.Colors;
import com.client.xray.clinic.views.panels.LookupManagerPanel;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public class LookupManagerDialog extends JDialog {

    private final ClientManager clientManager;
    private final JTabbedPane tabs;
    private final List<LookupManagerPanel> panels = new ArrayList<>();
    private BiConsumer<String, String> lookupHandler;

    public LookupManagerDialog(JFrame owner) {
        this(owner, null);
    }

    public LookupManagerDialog(JFrame owner, Runnable onChange) {
        super(owner, "Lookups", true);
        this.clientManager = ClientManager.getInstance();

        setSize(560, 620);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(new EmptyBorder(10, 10, 10, 10));
        root.setBackground(Colors.BG_MAIN);
        root.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        tabs = new JTabbedPane();
        tabs.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        tabs.setFont(new Font("Segoe UI", Font.PLAIN, 14));

        LookupManagerPanel imageTypePanel = new LookupManagerPanel(owner, "image_type", "\u0646\u0648\u0639 \u0627\u0644\u0635\u0648\u0631\u0629", onChange);
        LookupManagerPanel doctorCenterPanel = new LookupManagerPanel(owner, "doctor_center", "\u0627\u0644\u0637\u0628\u064A\u0628 / \u0627\u0644\u0645\u0631\u0643\u0632", onChange);
        LookupManagerPanel devicePanel = new LookupManagerPanel(owner, "device", "\u0627\u0644\u062C\u0647\u0627\u0632", onChange);
        LookupManagerPanel supervisorPanel = new LookupManagerPanel(owner, "supervisor", "\u0627\u0644\u0645\u0634\u0631\u0641", onChange);

        panels.add(imageTypePanel);
        panels.add(doctorCenterPanel);
        panels.add(devicePanel);
        panels.add(supervisorPanel);

        tabs.addTab("\u0623\u0646\u0648\u0627\u0639 \u0627\u0644\u0635\u0648\u0631", imageTypePanel);
        tabs.addTab("\u0627\u0644\u0623\u0637\u0628\u0627\u0621 / \u0627\u0644\u0645\u0631\u0627\u0643\u0632", doctorCenterPanel);
        tabs.addTab("\u0627\u0644\u0623\u062C\u0647\u0632\u0629", devicePanel);
        tabs.addTab("\u0627\u0644\u0645\u0634\u0631\u0641\u0648\u0646", supervisorPanel);

        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);

        lookupHandler = (cmd, data) -> {
            SwingUtilities.invokeLater(() -> {
                int idx = tabs.getSelectedIndex();
                if (idx >= 0 && idx < panels.size()) {
                    panels.get(idx).handleLookupResponse(cmd, data);
                }
            });
        };
        clientManager.addResponseHandler(lookupHandler);

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                clientManager.removeResponseHandler(lookupHandler);
            }
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                clientManager.removeResponseHandler(lookupHandler);
            }
        });

        tabs.addChangeListener(e -> {
            int idx = tabs.getSelectedIndex();
            if (idx >= 0 && idx < panels.size()) {
                panels.get(idx).reload();
            }
        });

        panels.get(0).reload();
    }
}
