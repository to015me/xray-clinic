package com.client.xray.clinic.views;

import com.client.xray.clinic.network.ClientManager;
import com.client.xray.clinic.utils.Logger;
import com.client.xray.clinic.utils.SingleInstance;
import com.client.xray.clinic.views.panels.PatientInfoPanel;
import com.client.xray.clinic.views.panels.VisitsPanel;
import com.client.xray.clinic.views.panels.DoctorReportsPanel;
import com.client.xray.clinic.views.dialogs.LookupManagerDialog;
import com.client.xray.clinic.views.dialogs.ReportTemplateDialog;
import com.formdev.flatlaf.FlatLightLaf;
import javax.swing.*;
import java.awt.*;
import java.util.prefs.Preferences;

public class MainFrame extends JFrame {
    private Logger logger = Logger.getInstance();
    private ClientManager clientManager;
    private JLabel statusLabel;
    private JButton connectButton;
    private JTextField serverField;
    private JTextField portField;
    private PatientInfoPanel patientPanel;
    private VisitsPanel visitsPanel;
    private DoctorReportsPanel doctorReportsPanel;
    private static final Preferences PREFS = Preferences.userNodeForPackage(MainFrame.class);

    public MainFrame() {
        logger.info("بدء تشغيل تطبيق العميل");

        clientManager = ClientManager.getInstance();
        clientManager.addDisconnectionListener(message -> {
            SwingUtilities.invokeLater(() -> {
                statusLabel.setText("\u25CF " + message);
                statusLabel.setForeground(Color.ORANGE);
            });
        });
        clientManager.setConnectionCallback(connected -> {
            SwingUtilities.invokeLater(() -> {
                if (connected) {
                    connectButton.setText("\u0642\u0637\u0639 \u0627\u0644\u0627\u062A\u0635\u0627\u0644");
                    statusLabel.setText("\u25CF \u0645\u062A\u0635\u0644");
                    statusLabel.setForeground(new Color(76, 175, 80));
                    if (doctorReportsPanel != null) doctorReportsPanel.reloadDoctorNames();
                } else {
                    connectButton.setText("\u0627\u062A\u0635\u0627\u0644");
                    statusLabel.setText("\u25CF \u063A\u064A\u0631 \u0645\u062A\u0635\u0644");
                    statusLabel.setForeground(Color.RED);
                }
            });
        });

        setTitle("\u0639\u064A\u0627\u062F\u0629 \u0627\u0644\u0623\u0634\u0639\u0629 - \u0639\u0645\u064A\u0644");
        Toolkit toolkit = Toolkit.getDefaultToolkit();
        Dimension screenSize = toolkit.getScreenSize();
        setSize(screenSize.width - 100, screenSize.height - 50);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        createTopBar();
        createTabbedPane();
        toggleConnection("9999");
        logger.info("\u062A\u0645 \u062A\u062D\u0645\u064A\u0644 \u0627\u0644\u0648\u0627\u062C\u0647\u0629 \u0627\u0644\u0631\u0626\u064A\u0633\u064A\u0629");
    }

    private void createTopBar() {
        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        topPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JPanel connectionPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 5));
        connectionPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        connectionPanel.add(new JLabel("\u0639\u0646\u0648\u0627\u0646 \u0627\u0644\u0633\u064A\u0631\u0641\u0631:"));

        serverField = new JTextField(PREFS.get("serverIp", "192.168.1.1"), 15);
        connectionPanel.add(serverField);

        portField = new JTextField(PREFS.get("serverPort", "9999"), 5);
        connectionPanel.add(portField);

        connectButton = new JButton("\u0627\u062A\u0635\u0627\u0644");
        connectButton.addActionListener(e -> toggleConnection(portField.getText()));
        connectionPanel.add(connectButton);

        JButton btnLookups = new JButton("\u0625\u062F\u0627\u0631\u0629 \u0627\u0644\u0642\u0648\u0627\u0626\u0645");
        btnLookups.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnLookups.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnLookups.setFocusPainted(false);
        btnLookups.addActionListener(e -> {
            if (!clientManager.isConnected()) {
                JOptionPane.showMessageDialog(this, "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u0644\u0627\u062A\u0635\u0627\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631 \u0623\u0648\u0644\u0627\u064B");
                return;
            }
            new LookupManagerDialog(this).setVisible(true);
        });
        connectionPanel.add(btnLookups);

        JButton btnTemplates = new JButton("\u0627\u0644\u0642\u0648\u0627\u0626\u0645 \u0627\u0644\u062C\u0627\u0647\u0632\u0629");
        btnTemplates.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnTemplates.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnTemplates.setFocusPainted(false);
        btnTemplates.addActionListener(e -> {
            if (!clientManager.isConnected()) {
                JOptionPane.showMessageDialog(this, "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u0644\u0627\u062A\u0635\u0627\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631 \u0623\u0648\u0644\u0627\u064B");
                return;
            }
            new ReportTemplateDialog(this).setVisible(true);
        });
        connectionPanel.add(btnTemplates);

        statusLabel = new JLabel("\u25CF \u063A\u064A\u0631 \u0645\u062A\u0635\u0644");
        statusLabel.setForeground(Color.RED);
        connectionPanel.add(statusLabel);

        topPanel.add(connectionPanel, BorderLayout.CENTER);
        add(topPanel, BorderLayout.NORTH);
    }

    private void toggleConnection(String portText) {
        if (clientManager.isReconnecting()) {
            clientManager.disconnect();
            connectButton.setText("\u0627\u062A\u0635\u0627\u0644");
            statusLabel.setText("\u25CF \u063A\u064A\u0631 \u0645\u062A\u0635\u0644");
            statusLabel.setForeground(Color.RED);
        } else if (!clientManager.isConnected()) {
            try {
                int port = Integer.parseInt(portText);
                String ip = serverField.getText().trim();
                connectButton.setEnabled(false);
                connectButton.setText("\u062C\u0627\u0631\u064A \u0627\u0644\u0627\u062A\u0635\u0627\u0644...");
                statusLabel.setText("\u25CF \u062C\u0627\u0631\u064A \u0627\u0644\u0627\u062A\u0635\u0627\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631...");
                statusLabel.setForeground(Color.ORANGE);

                final int finalPort = port;
                new Thread(() -> {
                    addClientFirewallRule(finalPort);
                    boolean connected = clientManager.connect(ip, finalPort);
                    SwingUtilities.invokeLater(() -> {
                        connectButton.setEnabled(true);
                        if (connected) {
                            connectButton.setText("\u0642\u0637\u0639 \u0627\u0644\u0627\u062A\u0635\u0627\u0644");
                            statusLabel.setText("\u25CF \u0645\u062A\u0635\u0644");
                            statusLabel.setForeground(new Color(76, 175, 80));
                            PREFS.put("serverIp", ip);
                            PREFS.put("serverPort", String.valueOf(finalPort));
                            patientPanel.loadPatientsFromServer();
                        } else {
                            connectButton.setText("\u0627\u062A\u0635\u0627\u0644");
                            statusLabel.setText("\u25CF \u0641\u0634\u0644 \u0627\u0644\u0627\u062A\u0635\u0627\u0644 \u0625\u0644\u0649 " + ip + ":" + finalPort);
                            statusLabel.setForeground(Color.RED);
                            statusLabel.setToolTipText("<html>تأكد من:<br>- السيرفر يعمل على الجهاز المقصود<br>- العنوان والمنفذ صحيحان<br>- جدار الحماية مفتوح على السيرفر<br>- الجهازان على نفس الشبكة</html>");
                        }
                    });
                }, "connect-thread").start();
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(this, "\u0631\u0642\u0645 \u0627\u0644\u0645\u0646\u0641\u0630 \u063A\u064A\u0631 \u0635\u0627\u0644\u062D");
            }
        } else {
            clientManager.disconnect();
            connectButton.setText("\u0627\u062A\u0635\u0627\u0644");
            statusLabel.setText("\u25CF \u063A\u064A\u0631 \u0645\u062A\u0635\u0644");
            statusLabel.setForeground(Color.RED);
        }
    }

    private void addClientFirewallRule(int port) {
        try {
            String ruleName = "XrayClinicClient-" + port;
            ProcessBuilder pb = new ProcessBuilder(
                "netsh", "advfirewall", "firewall", "add", "rule",
                "name=" + ruleName,
                "dir=out", "action=allow", "protocol=tcp",
                "remoteport=" + port, "enable=yes"
            );
            pb.redirectErrorStream(true);
            Process p = pb.start();
            p.waitFor();
        } catch (Exception ignored) {}
    }

    private void createTabbedPane() {
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        tabbedPane.putClientProperty("JTabbedPane.tabType", "card");
        tabbedPane.setFont(new Font("Segoe UI", Font.PLAIN, 14));

        patientPanel = new PatientInfoPanel();
        visitsPanel = new VisitsPanel();
        doctorReportsPanel = new DoctorReportsPanel();

        tabbedPane.addTab("\u0627\u0644\u0645\u0631\u0636\u0649", patientPanel);
        tabbedPane.addTab("\u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A", visitsPanel);
        tabbedPane.addTab("\u062A\u0642\u0627\u0631\u064A\u0631 \u0627\u0644\u0623\u0637\u0628\u0627\u0621", doctorReportsPanel);

        tabbedPane.addChangeListener(e -> {
            int idx = tabbedPane.getSelectedIndex();
            if (idx == 1 && clientManager.isConnected()) {
                visitsPanel.loadVisits();
            } else if (idx == 2 && clientManager.isConnected()) {
                doctorReportsPanel.refresh();
            }
        });

        add(tabbedPane, BorderLayout.CENTER);
    }

    public static void main(String[] args) {
        // تحييد اللغة الإقليمية لعمليات التنسيق فقط.
        // بدونها يُنتج SimpleDateFormat و String.format أرقاماً عربية-هندية (٠١٢٣)
        // على ويندوز العربي، فتفشل كل مقارنات التواريخ النصية مع قاعدة البيانات.
        // فئة DISPLAY تبقى كما هي فلا يتأثر شكل الواجهة.
        java.util.Locale.setDefault(java.util.Locale.Category.FORMAT, java.util.Locale.ROOT);

        FlatLightLaf.setup();

        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("Component.focusWidth", 2);

        // حارس النسخة الواحدة: نسختان على الجهاز نفسه تفتحان اتصالين مستقلين
        // بالسيرفر، فيتضاعف عدّاد العملاء لديه وتتكرّر قواعد جدار الحماية.
        if (!SingleInstance.acquire("client")) {
            JOptionPane.showMessageDialog(null,
                "برنامج العميل يعمل مسبقاً على هذا الجهاز."
                + "\nابحث عن نافذته في شريط المهام.",
                "البرنامج يعمل بالفعل",
                JOptionPane.INFORMATION_MESSAGE);
            System.exit(0);
        }

        SwingUtilities.invokeLater(() -> {
            new MainFrame().setVisible(true);
        });
    }
}
