package com.server.xray.clinic.views;

import com.server.xray.clinic.network.ServerManager;
import com.server.xray.clinic.utils.Logger;
import com.server.xray.clinic.utils.SingleInstance;
import com.server.xray.clinic.views.panels.PatientInfoPanel;
import com.formdev.flatlaf.FlatLightLaf;
import javax.swing.*;
import java.awt.*;

public class MainFrame extends JFrame {
    private Logger logger = Logger.getInstance();
    private ServerManager serverManager;
    private JLabel statusLabel;
    private JButton startStopButton;
    private JLabel clientsCountLabel;
    private JLabel backupLabel;

    /**
     * واجهة النسخ الاحتياطي (الزر ومؤشر الحالة) مخفية مؤقتاً بطلب صاحب المشروع
     * حتى تفعيلها لاحقاً. النسخ نفسه يعمل في الخلفية دائماً (BackupManager) ولا
     * يتأثر بهذا المفتاح. لإظهار الواجهة: true.
     */
    private static final boolean SHOW_BACKUP_UI = false;
    
    
    
    public MainFrame() {
        logger.info("بدء تشغيل تطبيق السيرفر");
        
        serverManager = ServerManager.getInstance();
        
        // تحديث السجل
        serverManager.setLogCallback(message -> {
            logger.info(message);
        });
        
        // تحديث عدد العملاء
        serverManager.setClientCountCallback(count -> {
            SwingUtilities.invokeLater(() -> {
                clientsCountLabel.setText("العملاء المتصلين: " + count);
            });
        });
        
        setTitle("عيادة الأشعة - سيرفر");
        Toolkit toolkit = Toolkit.getDefaultToolkit();
        Dimension screenSize = toolkit.getScreenSize();
        setSize(screenSize.width - 100, screenSize.height - 50);
        // EXIT_ON_CLOSE يستدعي System.exit مباشرةً دون المرور بـ dispose()،
        // فلا يُغلق اتصال قاعدة البيانات ولا يُختَم WAL — وملف clinic.db-wal
        // كان ينمو عبر كل تشغيل. نتولّى الإغلاق بأنفسنا.
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) {
                dispose();
                System.exit(0);
            }
        });
        setLocationRelativeTo(null);
        applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        createTopBar();
        createTabbedPane();
        
        // تشغيل السيرفر تلقائياً
        startServerAutomatically();

        // شبكة أمان: لو أُنهي التطبيق دون المرور بزر الإغلاق (إطفاء ويندوز مثلاً)
        // نضمن ختم WAL وإغلاق قاعدة البيانات بشكل سليم.
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdownOnce));
        
        logger.info("تم تحميل الواجهة الرئيسية");
    }
    
    private void createTopBar() {
        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        topPanel.setBackground(new Color(250, 250, 250));
        topPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        // معلومات السيرفر
        JPanel infoPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 20, 5));
        infoPanel.setOpaque(false);
        infoPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        statusLabel = new JLabel("● السيرفر يعمل");
        statusLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        statusLabel.setForeground(new Color(76, 175, 80));
        infoPanel.add(statusLabel);
        
        clientsCountLabel = new JLabel("العملاء المتصلين: 0");
        clientsCountLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        infoPanel.add(clientsCountLabel);
        
        JLabel ipLabel = new JLabel("IP: " + serverManager.getLocalIP() + ":" + serverManager.getServerPort());
        ipLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        ipLabel.setForeground(new Color(25, 118, 210));
        ipLabel.setToolTipText("جميع عناوين IP: " + String.join(" | ", serverManager.getAllLocalIPs()));
        infoPanel.add(ipLabel);
        
        JButton btnLookups = new JButton("\u0625\u062F\u0627\u0631\u0629 \u0627\u0644\u0642\u0648\u0627\u0626\u0645");
        btnLookups.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnLookups.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnLookups.setFocusPainted(false);
        btnLookups.addActionListener(e ->
            new com.server.xray.clinic.views.dialogs.LookupManagerDialog(this).setVisible(true));
        infoPanel.add(btnLookups);

        JButton btnTemplates = new JButton("\u0627\u0644\u0642\u0648\u0627\u0626\u0645 \u0627\u0644\u062C\u0627\u0647\u0632\u0629");
        btnTemplates.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        btnTemplates.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnTemplates.setFocusPainted(false);
        btnTemplates.addActionListener(e ->
            new com.server.xray.clinic.views.dialogs.ReportTemplateDialog(this).setVisible(true));
        infoPanel.add(btnTemplates);

        // حالة النسخ الاحتياطي ظاهرة دائماً: فشلٌ صامت فيه لا يُكتشف إلا يوم الحاجة إليه
        if (SHOW_BACKUP_UI) {
            com.server.xray.clinic.database.BackupManager backups = ServerManager.getBackupManager();
            JButton btnBackup = new JButton("النسخ الاحتياطي");
            btnBackup.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            btnBackup.setCursor(new Cursor(Cursor.HAND_CURSOR));
            btnBackup.setFocusPainted(false);
            btnBackup.addActionListener(e ->
                new com.server.xray.clinic.views.dialogs.BackupDialog(this, backups).setVisible(true));
            infoPanel.add(btnBackup);

            backupLabel = new JLabel();
            backupLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            infoPanel.add(backupLabel);
            backups.addListener(s -> SwingUtilities.invokeLater(() -> showBackupStatus(s)));
        }

        // زر الإيقاف/التشغيل
        startStopButton = new JButton("إيقاف السيرفر");
        startStopButton.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        startStopButton.setBackground(new Color(244, 67, 54));
        startStopButton.setForeground(Color.WHITE);
        startStopButton.setFocusPainted(false);
        startStopButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        startStopButton.addActionListener(e -> toggleServer());
        
        topPanel.add(infoPanel, BorderLayout.CENTER);
        topPanel.add(startStopButton, BorderLayout.EAST);
        
        add(topPanel, BorderLayout.NORTH);
    }
    
    private void showBackupStatus(com.server.xray.clinic.database.BackupManager.Status s) {
        backupLabel.setText("النسخة الاحتياطية: "
            + com.server.xray.clinic.views.dialogs.BackupDialog.describe(s));
        boolean stale = s == null
            || System.currentTimeMillis() - s.when.getTime() > 36L * 60 * 60 * 1000;
        boolean bad = s == null || !s.ok || Boolean.FALSE.equals(s.externalOk) || stale;
        backupLabel.setForeground(bad ? new Color(211, 47, 47) : new Color(56, 142, 60));
        backupLabel.setToolTipText(s != null ? s.message : null);
    }

    private void toggleServer() {
        if (serverManager.isRunning()) {
            int choice = JOptionPane.showConfirmDialog(this,
                "إيقاف السيرفر سيفصل جميع الأجهزة المتصلة فوراً.\nهل أنت متأكد؟",
                "تأكيد إيقاف السيرفر",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
            if (choice != JOptionPane.YES_OPTION) return;
            serverManager.stopServer();
            startStopButton.setText("تشغيل السيرفر");
            startStopButton.setBackground(new Color(76, 175, 80));
            statusLabel.setText("● السيرفر متوقف");
            statusLabel.setForeground(Color.RED);
            logger.info("تم إيقاف السيرفر يدوياً");
        } else {
            boolean started = serverManager.startServer(serverManager.getServerPort());
            if (started) {
                startStopButton.setText("إيقاف السيرفر");
                startStopButton.setBackground(new Color(244, 67, 54));
                statusLabel.setText("● السيرفر يعمل");
                statusLabel.setForeground(new Color(76, 175, 80));
            } else {
                statusLabel.setText("● فشل تشغيل السيرفر");
                statusLabel.setForeground(Color.RED);
                showStartError();
            }
        }
    }

    private void showStartError() {
        String err = serverManager.getLastStartError();
        JOptionPane.showMessageDialog(this,
            err != null ? err : "تعذر تشغيل السيرفر لسبب غير معروف.",
            "خطأ في تشغيل السيرفر",
            JOptionPane.ERROR_MESSAGE);
    }
    
    private void startServerAutomatically() {
        int port = serverManager.getServerPort();
        boolean started = serverManager.startServer(port);
        if (started) {
            logger.info("تم تشغيل السيرفر تلقائياً على المنفذ " + port);
        } else {
            logger.error("فشل تشغيل السيرفر تلقائياً");
            statusLabel.setText("● فشل تشغيل السيرفر");
            statusLabel.setForeground(Color.RED);
            SwingUtilities.invokeLater(this::showStartError);
        }
    }
    
    private void createTabbedPane() {
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        tabbedPane.putClientProperty("JTabbedPane.tabType", "card");
        tabbedPane.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        
        PatientInfoPanel patientPanel = new PatientInfoPanel();
        com.server.xray.clinic.views.panels.VisitsPanel visitsPanel =
            new com.server.xray.clinic.views.panels.VisitsPanel();
        com.server.xray.clinic.views.panels.DoctorReportsPanel doctorReportsPanel =
            new com.server.xray.clinic.views.panels.DoctorReportsPanel();

        tabbedPane.addTab("المرضى", patientPanel);
        tabbedPane.addTab("الزيارات", visitsPanel);
        tabbedPane.addTab("تقارير الأطباء", doctorReportsPanel);

        ServerManager.addLocalDataListener(type -> SwingUtilities.invokeLater(() -> {
            if ("patients".equals(type)) patientPanel.refreshPatientList();
            else if ("visits".equals(type) || "xrays".equals(type)) {
                visitsPanel.loadVisits();
                doctorReportsPanel.refresh();
            }
        }));

        tabbedPane.addChangeListener(e -> {
            int idx = tabbedPane.getSelectedIndex();
            if (idx == 0) patientPanel.refreshPatientList();
            else if (idx == 1) visitsPanel.loadVisits();
            else if (idx == 2) doctorReportsPanel.refresh();
        });

        add(tabbedPane, BorderLayout.CENTER);
    }
    
    @Override
    public void dispose() {
        // إيقاف السيرفر وإغلاق قاعدة البيانات عند إنهاء التطبيق
        shutdownOnce();
        super.dispose();
    }

    private boolean shutdownDone = false;

    /** الإغلاق قد يُطلب من dispose ومن خطّاف الإنهاء معاً؛ ننفّذه مرة واحدة. */
    private synchronized void shutdownOnce() {
        if (shutdownDone) return;
        shutdownDone = true;
        serverManager.shutdown();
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
        
        // حارس النسخة الواحدة قبل أي عمل: نسخة ثانية تفتح نفس ملف قاعدة البيانات
        // باتصال مستقل، فتكتب عمليتان نفس الملف. يسبق تهيئة القاعدة عمداً.
        if (!SingleInstance.acquire("server")) {
            JOptionPane.showMessageDialog(null,
                "برنامج السيرفر يعمل مسبقاً على هذا الجهاز."
                + "\nابحث عن نافذته في شريط المهام.",
                "البرنامج يعمل بالفعل",
                JOptionPane.INFORMATION_MESSAGE);
            System.exit(0);
        }

        // تهيئة قاعدة البيانات (فتح + جداول + فهارس + ترحيل مع نسخة احتياطية) قد
        // تستغرق ثوانيَ عند أول تشغيل على قرص ويندوز 7 بطيء. كانت تجري على خيط
        // الواجهة قبل أي setVisible، فلا تظهر نافذة إطلاقاً ويبدو التطبيق ميتاً —
        // فينقر المستخدم الأيقونة ثانية ويفتح نسخة أخرى على نفس قاعدة البيانات.
        final JWindow splash = createSplash();
        SwingUtilities.invokeLater(() -> splash.setVisible(true));

        Thread starter = new Thread(() -> {
            ServerManager.getInstance();          // العمل الثقيل خارج خيط الواجهة
            SwingUtilities.invokeLater(() -> {
                splash.dispose();
                new MainFrame().setVisible(true);
            });
        }, "xrayclinic-startup");
        starter.start();
    }

    /** نافذة انتظار بسيطة تُطمئن المستخدم أثناء تهيئة قاعدة البيانات. */
    private static JWindow createSplash() {
        JWindow window = new JWindow();
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(25, 118, 210), 2),
            BorderFactory.createEmptyBorder(24, 32, 24, 32)));
        panel.setBackground(Color.WHITE);
        panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel title = new JLabel("عيادة الأشعة", SwingConstants.CENTER);
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(new Color(25, 118, 210));

        JLabel status = new JLabel(
            "جارٍ تجهيز قاعدة البيانات...", SwingConstants.CENTER);
        status.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        JProgressBar bar = new JProgressBar();
        bar.setIndeterminate(true);

        panel.add(title, BorderLayout.NORTH);
        panel.add(status, BorderLayout.CENTER);
        panel.add(bar, BorderLayout.SOUTH);

        window.setContentPane(panel);
        window.pack();
        window.setLocationRelativeTo(null);
        return window;
    }
}