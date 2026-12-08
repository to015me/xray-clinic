package com.server.xray.clinic.views.panels;

import com.server.xray.clinic.models.DoctorReportRecord;
import com.server.xray.clinic.models.Patient;
import com.server.xray.clinic.network.ServerManager;
import com.server.xray.clinic.utils.AgeFormat;
import com.server.xray.clinic.utils.Colors;
import com.server.xray.clinic.utils.DateFmt;
import com.server.xray.clinic.utils.Logger;
import com.server.xray.clinic.utils.PdfReportGenerator;
import com.server.xray.clinic.views.dialogs.MedicalReportDialog;
import com.server.xray.clinic.views.dialogs.ModernDialog;
import com.server.xray.clinic.views.dialogs.PdfPreviewDialog;
import org.jdesktop.swingx.JXDatePicker;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class DoctorReportsPanel extends JPanel {

    private final Logger logger = Logger.getInstance();
    private JComboBox<String> doctorCombo;
    private JXDatePicker dpFrom, dpTo;
    private DefaultTableModel tableModel;
    private JTable table;
    private JLabel lblCount;
    private final List<DoctorReportRecord> records = new ArrayList<>();
    private String lastDoctor;
    private String lastFrom;
    private String lastTo;
    private boolean loading = false;

    public DoctorReportsPanel() {
        setLayout(new BorderLayout(10, 10));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setBorder(new EmptyBorder(15, 15, 15, 15));
        setBackground(Colors.BG_MAIN);

        add(createTopBar(), BorderLayout.NORTH);
        add(createTablePanel(), BorderLayout.CENTER);
        add(createBottomBar(), BorderLayout.SOUTH);

        loadDoctorNames();
    }

    /** يُستدعى من MainFrame عند إشعار تغيّر البيانات. */
    public void refresh() {
        // إعادة تحميل قائمة الأطباء أيضاً: بدونها لا يظهر أي طبيب أُضيف بعد بدء
        // التشغيل إلا بإعادة تشغيل البرنامج، فيبدو البحث باسمه وكأنه «توقّف».
        loadDoctorNames();
        if (lastDoctor != null && lastFrom != null && lastTo != null) {
            runFilter(lastDoctor, lastFrom, lastTo);
        }
    }

    private void loadDoctorNames() {
        setLoading(true);
        new SwingWorker<List<String>, Void>() {
            @Override protected List<String> doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    return ServerManager.getVisitDAO().getDistinctDoctorNames();
                }
            }
            @Override protected void done() {
                try {
                    List<String> names = get();
                    // setModel يمسح نص المحرّر، فنحفظ اختيار المستخدم ونعيده بعد التحديث
                    Object typed = doctorCombo.getEditor().getItem();
                    DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
                    for (String n : names) {
                        if (n != null && !n.trim().isEmpty()) model.addElement(n);
                    }
                    doctorCombo.setModel(model);
                    if (typed != null && !typed.toString().trim().isEmpty()) {
                        doctorCombo.getEditor().setItem(typed);
                    }
                } catch (Exception e) {
                    // كان صامتاً تماماً: أي فشل هنا يترك قائمة الأطباء فارغة
                    // فيظن المستخدم أن لا أطباء في النظام.
                    logger.error("فشل تحميل قائمة الأطباء", e);
                    ModernDialog.showError(getParentFrame(),
                        "تعذّر تحميل قائمة الأطباء: " + e.getMessage());
                } finally {
                    setLoading(false);
                }
            }
        }.execute();
    }

    private void runFilter(final String doctor, final String from, final String to) {
        if (loading) return;
        lastDoctor = doctor;
        lastFrom = from;
        lastTo = to;
        setLoading(true);
        new SwingWorker<List<DoctorReportRecord>, Void>() {
            @Override protected List<DoctorReportRecord> doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    return ServerManager.getVisitDAO().getReportsByDoctorAndRange(doctor, from, to);
                }
            }
            @Override protected void done() {
                try {
                    setRecords(get());
                } catch (Exception ex) {
                    ModernDialog.showError(getParentFrame(),
                        "\u062E\u0637\u0623 \u0641\u064A \u0627\u0644\u0627\u0633\u062A\u0639\u0644\u0627\u0645: " + ex.getMessage());
                } finally {
                    setLoading(false);
                }
            }
        }.execute();
    }

    private void setLoading(boolean value) {
        loading = value;
    }

    private JPanel createTopBar() {
        JPanel top = new JPanel(new BorderLayout(10, 10));
        top.setOpaque(false);
        top.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel title = new JLabel("\u062A\u0642\u0627\u0631\u064A\u0631 \u0627\u0644\u0623\u0637\u0628\u0627\u0621");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(Colors.TEXT_PRIMARY);

        lblCount = new JLabel("\u0639\u062F\u062F \u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A: 0  |  \u062A\u0642\u0627\u0631\u064A\u0631 \u062C\u0627\u0647\u0632\u0629: 0");
        lblCount.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        lblCount.setForeground(Colors.TEXT_SECONDARY);

        top.add(title, BorderLayout.NORTH);
        top.add(lblCount, BorderLayout.SOUTH);
        top.add(createFilterBar(), BorderLayout.CENTER);
        return top;
    }

    private JPanel createFilterBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        bar.setOpaque(false);
        bar.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel lblDoctor = new JLabel("\u0627\u0644\u0637\u0628\u064A\u0628:");
        lblDoctor.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        doctorCombo = new JComboBox<>();
        doctorCombo.setEditable(true);
        doctorCombo.setPreferredSize(new Dimension(200, 32));
        doctorCombo.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        JLabel lblFrom = new JLabel("\u0645\u0646:");
        lblFrom.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        JLabel lblTo = new JLabel("\u0625\u0644\u0649:");
        lblTo.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        dpFrom = makeDatePicker();
        dpTo = makeDatePicker();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
        Calendar cal = Calendar.getInstance();
        dpTo.setDate(cal.getTime());
        String to = f.format(cal.getTime());
        cal.add(Calendar.DAY_OF_MONTH, -30);
        dpFrom.setDate(cal.getTime());
        String from = f.format(cal.getTime());
        lastFrom = from;
        lastTo = to;

        JButton btnShow = new JButton("\u0639\u0631\u0636");
        styleButton(btnShow, Colors.PRIMARY, Color.WHITE);
        btnShow.addActionListener(e -> applyFilter());

        JButton btnPrintAll = new JButton("\u0637\u0628\u0627\u0639\u0629 \u0627\u0644\u0643\u0644");
        styleButton(btnPrintAll, Colors.SUCCESS, Color.WHITE);
        btnPrintAll.addActionListener(e -> printAll());

        JButton btnSavePdf = new JButton("\u062D\u0641\u0638 PDF");
        styleButton(btnSavePdf, new Color(100, 100, 100), Color.WHITE);
        btnSavePdf.addActionListener(e -> saveAsPdf());

        bar.add(lblDoctor);
        bar.add(doctorCombo);
        bar.add(lblFrom);
        bar.add(dpFrom);
        bar.add(lblTo);
        bar.add(dpTo);
        bar.add(btnShow);
        bar.add(btnPrintAll);
        bar.add(btnSavePdf);
        return bar;
    }

    private JXDatePicker makeDatePicker() {
        JXDatePicker dp = new JXDatePicker();
        dp.setFormats(DateFmt.of("yyyy-MM-dd"));
        dp.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dp.getEditor().setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dp.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        return dp;
    }

    private void styleButton(JButton b, Color bg, Color fg) {
        b.setBackground(bg);
        b.setForeground(fg);
        b.setFont(new Font("Segoe UI", Font.BOLD, 13));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
    }

    private void applyFilter() {
        Object sel = doctorCombo.getEditor().getItem();
        String doctor = sel != null ? sel.toString().trim() : "";
        if (doctor.isEmpty()) {
            ModernDialog.showWarning(getParentFrame(),
                "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0627\u0644\u0637\u0628\u064A\u0628 \u0623\u0648 \u0643\u062A\u0627\u0628\u0629 \u0627\u0633\u0645\u0647");
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
        String from = dpFrom.getDate() != null ? f.format(dpFrom.getDate()) : null;
        String to = dpTo.getDate() != null ? f.format(dpTo.getDate()) : null;
        if (from == null || to == null) {
            ModernDialog.showWarning(getParentFrame(),
                "\u0627\u0644\u0631\u062C\u0627\u0621 \u062A\u062D\u062F\u064A\u062F \u0627\u0644\u0641\u062A\u0631\u0629 \u0627\u0644\u0632\u0645\u0646\u064A\u0629 (\u0645\u0646 / \u0625\u0644\u0649)");
            return;
        }
        if (from.compareTo(to) > 0) {
            String tmp = from; from = to; to = tmp;
        }
        runFilter(doctor, from, to);
    }

    private void setRecords(List<DoctorReportRecord> list) {
        records.clear();
        records.addAll(list);
        tableModel.setRowCount(0);
        int ready = 0;
        for (DoctorReportRecord r : records) {
            boolean has = r.hasReport();
            if (has) ready++;
            tableModel.addRow(new Object[]{
                r.getPatientName() != null ? r.getPatientName() : "",
                r.getVisitDate() != null ? r.getVisitDate() : "",
                r.getReportType() != null ? r.getReportType() : "\u063A\u064A\u0631 \u0645\u062D\u062F\u062F",
                has ? "\u062A\u0642\u0631\u064A\u0631 \u062C\u0627\u0647\u0632" : "\u0628\u062F\u0648\u0646 \u062A\u0642\u0631\u064A\u0631"
            });
        }
        lblCount.setText("\u0639\u062F\u062F \u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A: " + records.size() +
            "  |  \u062A\u0642\u0627\u0631\u064A\u0631 \u062C\u0627\u0647\u0632\u0629: " + ready);
    }

    private JScrollPane createTablePanel() {
        String[] cols = { "\u0627\u0644\u0645\u0631\u064A\u0636", "\u062A\u0627\u0631\u064A\u062E \u0627\u0644\u0632\u064A\u0627\u0631\u0629",
            "\u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631", "\u0627\u0644\u062D\u0627\u0644\u0629" };
        tableModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };

        table = new JTable(tableModel);
        table.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        table.setRowHeight(32);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        table.getTableHeader().setBackground(new Color(245, 245, 245));
        table.setSelectionBackground(Colors.SELECTED_BG);
        // لون النص مع الخلفية الفاتحة: الافتراضي في FlatLaf أبيض فيختفي النص
        table.setSelectionForeground(Colors.TEXT_PRIMARY);
        table.setShowVerticalLines(false);
        table.setGridColor(new Color(240, 240, 240));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        for (int i = 0; i < table.getColumnCount(); i++) {
            DefaultTableCellRenderer rtl = new DefaultTableCellRenderer();
            rtl.setHorizontalAlignment(SwingConstants.RIGHT);
            rtl.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            table.getColumnModel().getColumn(i).setCellRenderer(rtl);
        }

        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) openSelectedReport();
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        scroll.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        scroll.getViewport().setBackground(Color.WHITE);
        return scroll;
    }

    private JPanel createBottomBar() {
        JLabel hint = new JLabel("\u0646\u0642\u0631\u0629 \u0645\u0632\u062F\u0648\u062C\u0629 \u0639\u0644\u0649 \u0627\u0644\u0635\u0641 \u0644\u0641\u062A\u062D \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0627\u0644\u0637\u0628\u064A - \u0627\u0644\u0637\u0628\u0627\u0639\u0629 \u062A\u0634\u0645\u0644 \u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A \u0630\u0627\u062A \u062A\u0642\u0631\u064A\u0631 \u0645\u062D\u0641\u0648\u0638 \u0641\u0642\u0637");
        hint.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        hint.setForeground(Colors.TEXT_HINT);
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        bar.setOpaque(false);
        bar.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        bar.add(hint);
        return bar;
    }

    private void openSelectedReport() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= records.size()) return;
        DoctorReportRecord r = records.get(row);
        Patient p = new Patient();
        p.setPatientName(r.getPatientName());
        p.setFatherName(r.getFatherName());
        p.setMotherName(r.getMotherName());
        p.setBirthDate(r.getBirthDate());
        String type = r.getReportType() != null ? r.getReportType() : "";
        new MedicalReportDialog(getParentFrame(), p, r.getVisitId(), type).setVisible(true);
    }

    private List<PdfReportGenerator.ReportBatchItem> buildPrintItems() {
        List<PdfReportGenerator.ReportBatchItem> items = new ArrayList<>();
        for (DoctorReportRecord r : records) {
            if (!r.hasReport()) continue;
            items.add(new PdfReportGenerator.ReportBatchItem(
                r.getPatientName() != null ? r.getPatientName() : "",
                r.getDoctorName() != null ? r.getDoctorName() : "",
                r.getVisitDate() != null ? r.getVisitDate() : "",
                computeAge(r.getBirthDate()),
                r.getReportContent()));
        }
        return items;
    }

    private void printAll() {
        List<PdfReportGenerator.ReportBatchItem> items = buildPrintItems();
        if (items.isEmpty()) {
            ModernDialog.showWarning(getParentFrame(),
                "\u0644\u0627 \u062A\u0648\u062C\u062F \u062A\u0642\u0627\u0631\u064A\u0631 \u0645\u062D\u0641\u0648\u0638\u0629 \u0644\u0644\u0637\u0628\u0627\u0639\u0629");
            return;
        }
        try {
            File tempPdf = PdfReportGenerator.generateBatchReportsPDF(items, 11f);
            String doctor = lastDoctor != null ? lastDoctor : "";
            PdfPreviewDialog.show(getParentFrame(), tempPdf,
                "\u062A\u0642\u0627\u0631\u064A\u0631 - " + doctor);
        } catch (Exception ex) {
            ModernDialog.showError(getParentFrame(),
                "\u0641\u0634\u0644 \u062A\u0648\u0644\u064A\u062F \u0627\u0644\u0645\u0644\u0641: " + ex.getMessage());
        }
    }

    private void saveAsPdf() {
        List<PdfReportGenerator.ReportBatchItem> items = buildPrintItems();
        if (items.isEmpty()) {
            ModernDialog.showWarning(getParentFrame(),
                "\u0644\u0627 \u062A\u0648\u062C\u062F \u062A\u0642\u0627\u0631\u064A\u0631 \u0645\u062D\u0641\u0648\u0638\u0629");
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("\u062D\u0641\u0638 \u0643\u0648\u062F PDF");
        String doctor = lastDoctor != null ? lastDoctor : "\u0623\u0637\u0628\u0627\u0621";
        fc.setSelectedFile(new File(doctor.replaceAll("[\\\\/:*?\"<>|]", "_") + ".pdf"));
        javax.swing.filechooser.FileNameExtensionFilter pdfFilter =
            new javax.swing.filechooser.FileNameExtensionFilter("PDF Files", "pdf");
        fc.setFileFilter(pdfFilter);
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File out = fc.getSelectedFile();
        if (!out.getName().toLowerCase().endsWith(".pdf")) {
            out = new File(out.getAbsolutePath() + ".pdf");
        }
        try {
            File tempPdf = PdfReportGenerator.generateBatchReportsPDF(items, 11f);
            java.nio.file.Files.copy(tempPdf.toPath(), out.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            tempPdf.delete();
            ModernDialog.showSuccess(getParentFrame(),
                "\u062A\u0645 \u062D\u0641\u0638 \u0627\u0644\u0645\u0644\u0641 \u0628\u0646\u062C\u0627\u062D:\n" + out.getAbsolutePath());
        } catch (Exception ex) {
            ModernDialog.showError(getParentFrame(),
                "\u0641\u0634\u0644 \u062D\u0641\u0638 \u0645\u0644\u0641 PDF: " + ex.getMessage());
        }
    }

    /**
     * عمر المريض بالسنوات والأشهر والأيام.
     *
     * كان يُرجع نصاً فارغاً عندما تكون السنوات صفراً، فيظهر تقرير الرضيع بلا
     * عمر إطلاقاً — وهو أهم ما يحتاجه الطبيب في صور الأطفال.
     */
    private String computeAge(String birthDate) {
        return AgeFormat.describe(birthDate);
    }

    private JFrame getParentFrame() {
        Component c = this;
        while (c != null && !(c instanceof JFrame)) c = c.getParent();
        return (JFrame) c;
    }
}
