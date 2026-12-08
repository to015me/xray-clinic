package com.server.xray.clinic.views.dialogs;

import com.server.xray.clinic.database.BackupManager;
import com.server.xray.clinic.utils.DateFmt;
import javax.swing.*;
import java.awt.*;
import java.io.File;

/** إدارة النسخ الاحتياطي: الحالة، المجلد الخارجي، نسخ فوري، فتح المجلد. */
public class BackupDialog extends JDialog {
    private final BackupManager backups;
    private final JLabel lblStatus = new JLabel();
    private final JLabel lblExternal = new JLabel();
    private final JButton btnNow = new JButton("نسخ الآن");

    public BackupDialog(JFrame owner, BackupManager backups) {
        super(owner, "النسخ الاحتياطي", true);
        this.backups = backups;

        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        p.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0; g.fill = GridBagConstraints.HORIZONTAL; g.anchor = GridBagConstraints.LINE_START;
        g.insets = new Insets(4, 0, 4, 0); g.weightx = 1;

        Font bold = new Font("Segoe UI", Font.BOLD, 13);
        Font plain = new Font("Segoe UI", Font.PLAIN, 12);

        JLabel t1 = new JLabel("آخر نسخة:"); t1.setFont(bold);
        p.add(t1, g);
        lblStatus.setFont(plain);
        p.add(lblStatus, g);

        JLabel t2 = new JLabel("المجلد المحلي (آخر " + BackupManager.KEEP_DAYS + " يوماً):"); t2.setFont(bold);
        p.add(t2, g);
        JLabel local = new JLabel(backups.getLocalDir().getAbsolutePath()); local.setFont(plain);
        p.add(local, g);

        JLabel t3 = new JLabel("المجلد الخارجي (فلاشة / قرص آخر) — يحمي من عطل قرص هذا الجهاز:"); t3.setFont(bold);
        p.add(t3, g);
        lblExternal.setFont(plain);
        p.add(lblExternal, g);

        JPanel extButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        extButtons.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JButton btnChoose = new JButton("اختيار مجلد خارجي...");
        JButton btnClear = new JButton("إلغاء المجلد الخارجي");
        extButtons.add(btnChoose);
        extButtons.add(btnClear);
        p.add(extButtons, g);

        JLabel help = new JLabel("<html><div style='width:430px'>"
            + "للاستعادة: أغلق برنامج السيرفر، ثم انسخ ملف النسخة المطلوبة مكان clinic.db "
            + "في " + backups.getLocalDir().getParentFile().getParentFile().getAbsolutePath()
            + " واحذف clinic.db-wal و clinic.db-shm إن وُجدا، ثم شغّل البرنامج."
            + "</div></html>");
        help.setFont(plain);
        help.setForeground(new Color(97, 97, 97));
        g.insets = new Insets(12, 0, 4, 0);
        p.add(help, g);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        bottom.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JButton btnOpen = new JButton("فتح مجلد النسخ");
        JButton btnClose = new JButton("إغلاق");
        bottom.add(btnNow);
        bottom.add(btnOpen);
        bottom.add(btnClose);
        g.insets = new Insets(12, 0, 0, 0);
        p.add(bottom, g);

        btnChoose.addActionListener(e -> chooseExternal());
        btnClear.addActionListener(e -> setExternal(null));
        btnNow.addActionListener(e -> runNow());
        btnOpen.addActionListener(e -> {
            try {
                File dir = backups.getLocalDir();
                if (!dir.exists()) dir.mkdirs();
                Desktop.getDesktop().open(dir);
            } catch (Exception ex) {
                ModernDialog.showError(owner, "تعذّر فتح المجلد: " + ex.getMessage());
            }
        });
        btnClose.addActionListener(e -> dispose());

        setContentPane(p);
        refresh();
        pack();
        setLocationRelativeTo(owner);
    }

    private void refresh() {
        lblStatus.setText(describe(backups.getLastStatus()));
        File ext = backups.getExternalDir();
        lblExternal.setText(ext == null ? "غير مضبوط" : ext.getAbsolutePath());
    }

    /** نص قصير لحالة النسخ — يُستخدم هنا وفي شريط السيرفر. */
    public static String describe(BackupManager.Status s) {
        if (s == null) return "لا توجد أي نسخة احتياطية بعد";
        String when = DateFmt.of("yyyy-MM-dd HH:mm").format(s.when);
        if (!s.ok) return "فشلت (" + when + "): " + s.message;
        String ext = s.externalOk == null ? "" : (s.externalOk ? " + خارجية" : " — الخارجية فشلت!");
        return when + ext;
    }

    private void chooseExternal() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("اختر مجلد النسخ الخارجي");
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        File cur = backups.getExternalDir();
        if (cur != null) fc.setCurrentDirectory(cur);
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dir = fc.getSelectedFile();
            // نفس القرص الذي عليه القاعدة لا يحمي من عطل القرص
            File local = backups.getLocalDir();
            if (sameRoot(dir, local)) {
                boolean go = ModernDialog.showConfirm((JFrame) getOwner(), "تنبيه", "متابعة", "إلغاء",
                    "هذا المجلد على نفس قرص قاعدة البيانات (" + root(local) + ").\n"
                    + "لن يحمي من عطل هذا القرص. يُفضَّل فلاشة أو قرص آخر.\n\nمتابعة على أي حال؟");
                if (!go) return;
            }
            setExternal(dir);
            runNow();
        }
    }

    private static String root(File f) {
        File r = f.getAbsoluteFile().toPath().getRoot() == null ? null
               : f.getAbsoluteFile().toPath().getRoot().toFile();
        return r == null ? "" : r.getPath();
    }

    private static boolean sameRoot(File a, File b) {
        return root(a).equalsIgnoreCase(root(b));
    }

    private void setExternal(File dir) {
        try {
            backups.setExternalDir(dir);
        } catch (Exception ex) {
            ModernDialog.showError((JFrame) getOwner(), "تعذّر حفظ الإعداد: " + ex.getMessage());
        }
        refresh();
    }

    private void runNow() {
        btnNow.setEnabled(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<BackupManager.Status, Void>() {
            @Override protected BackupManager.Status doInBackground() {
                return backups.backupNow("يدوي");
            }
            @Override protected void done() {
                btnNow.setEnabled(true);
                setCursor(Cursor.getDefaultCursor());
                refresh();
                try {
                    BackupManager.Status s = get();
                    boolean allOk = s.ok && !Boolean.FALSE.equals(s.externalOk);
                    if (allOk) ModernDialog.showSuccess((JFrame) getOwner(), s.message);
                    else ModernDialog.showError((JFrame) getOwner(), s.message);
                } catch (Exception ex) {
                    ModernDialog.showError((JFrame) getOwner(), "فشل النسخ: " + ex.getMessage());
                }
            }
        }.execute();
    }
}
