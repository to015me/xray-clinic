package com.server.xray.clinic.views.panels;

import com.server.xray.clinic.database.dao.VisitDAO;
import com.server.xray.clinic.models.Patient;
import com.server.xray.clinic.models.Visit;
import com.server.xray.clinic.models.XrayImage;
import com.server.xray.clinic.network.ServerManager;
import com.server.xray.clinic.utils.Colors;
import com.server.xray.clinic.utils.DateFmt;
import com.server.xray.clinic.utils.Logger;
import com.server.xray.clinic.utils.ReportMarkup;
import com.server.xray.clinic.views.components.RoundedButton;
import com.server.xray.clinic.views.components.RoundedPanel;
import com.server.xray.clinic.views.components.RoundedSearchField;
import com.server.xray.clinic.views.dialogs.ModernDialog;
import com.server.xray.clinic.views.dialogs.PatientImagesDialog;
import org.jdesktop.swingx.JXDatePicker;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.regex.Pattern;

public class VisitsPanel extends JPanel {

    private Logger logger = Logger.getInstance();

    private DefaultTableModel tableModel;
    private JTable table;
    private TableRowSorter<DefaultTableModel> sorter;
    private RoundedSearchField searchField;
    @SuppressWarnings("rawtypes")
    private JComboBox imageTypeCombo;
    private JLabel lblCount;
    private RoundedButton btnRefresh, btnDelete;

    private JToggleButton fltAll, fltToday, fltYesterday, fltWeek, fltMonth, fltCustom;
    private JXDatePicker dpFrom, dpTo;

    // ===== لوحة تفاصيل الزيارة (Master–Detail) =====
    private JPanel detailsCards;              // CardLayout: "empty" / "details"
    private CardLayout detailsCardLayout;
    private JLabel dName, dFather, dMother, dAge, dPhone;
    private DefaultTableModel imagesModel;
    private JLabel dTotals;
    private JLabel dReportType;
    private JTextArea dReportArea;
    private RoundedButton btnOpenImages, btnOpenReport, btnOpenReceipt;
    private Patient detailsPatient;
    private Visit detailsVisit;
    private int detailsSeq = 0;               // حماية من تسابق النقرات السريعة
    private int pendingReselectId = -1;       // لإعادة تحديد الزيارة بعد تحديث الجدول

    public VisitsPanel() {
        setLayout(new BorderLayout(10, 10));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setBorder(new EmptyBorder(15, 15, 15, 15));
        setBackground(Colors.BG_MAIN);

        add(createTopBar(), BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(10, 0));
        center.setOpaque(false);
        center.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        center.add(createTablePanel(), BorderLayout.CENTER);
        center.add(createDetailsPanel(), BorderLayout.WEST);
        add(center, BorderLayout.CENTER);

        add(createBottomBar(), BorderLayout.SOUTH);

        loadVisits();
        loadImageTypes();
    }

    private void loadImageTypes() {
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    return ServerManager.getImageTypeDAO().getAll();
                }
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                try {
                    List<String> types = get();
                    if (types != null) {
                        // \u0646\u0645\u0648\u0630\u062c \u062c\u062f\u064a\u062f \u064a\u064f\u0631\u0643\u064e\u0651\u0628 \u0645\u0631\u0629 \u0648\u0627\u062d\u062f\u0629: addItem \u0639\u0646\u0635\u0631\u0627\u064b \u0639\u0646\u0635\u0631\u0627\u064b \u0643\u0627\u0646 \u064a\u0637\u0644\u0642
                        // \u0645\u0633\u062a\u0645\u0639 \u0627\u0644\u0642\u0627\u0626\u0645\u0629 (applyFilter) \u0645\u0639 \u0643\u0644 \u0646\u0648\u0639\u060c \u0641\u064a\u064f\u0639\u0627\u062f \u062a\u0635\u0641\u064a\u0629 \u062c\u062f\u0648\u0644
                        // \u0627\u0644\u0632\u064a\u0627\u0631\u0627\u062a \u0643\u0644\u0647 \u0639\u0634\u0631\u0627\u062a \u0627\u0644\u0645\u0631\u0627\u062a \u2014 \u0642\u064a\u0633 3.5 \u062b\u0627\u0646\u064a\u0629 \u062a\u062c\u0645\u0651\u062f \u0639\u0644\u0649 \u0648\u064a\u0646\u062f\u0648\u0632 7.
                        Object current = imageTypeCombo.getSelectedItem();
                        javax.swing.DefaultComboBoxModel<Object> model = new javax.swing.DefaultComboBoxModel<>();
                        model.addElement("\u0627\u0644\u0643\u0644");
                        for (String t : types) {
                            if (t != null && !t.trim().isEmpty()) {
                                model.addElement(t.trim());
                            }
                        }
                        model.setSelectedItem(current != null ? current : "\u0627\u0644\u0643\u0644");
                        imageTypeCombo.setModel(model);
                    }
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0623\u0646\u0648\u0627\u0639 \u0627\u0644\u0635\u0648\u0631", ex);
                }
            }
        }.execute();
    }

    private JPanel createTopBar() {
        JPanel top = new JPanel(new BorderLayout(10, 0));
        top.setOpaque(false);
        top.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel title = new JLabel("\u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(Colors.TEXT_PRIMARY);

        JPanel searchPanel = new JPanel(new BorderLayout(10, 0));
        searchPanel.setOpaque(false);
        searchPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        searchField = new RoundedSearchField();
        searchField.setPreferredSize(new Dimension(300, 38));
        searchField.putClientProperty("JTextField.placeholderText", "\u0628\u062D\u062B \u0639\u0646 \u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064A\u0636 / \u0627\u0644\u062A\u0627\u0631\u064A\u062E...");
        searchField.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent e) { filterTimer.restart(); }
        });

        lblCount = new JLabel("(0)");
        lblCount.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        lblCount.setForeground(Colors.TEXT_SECONDARY);

        searchPanel.add(searchField, BorderLayout.CENTER);
        searchPanel.add(lblCount, BorderLayout.WEST);

        top.add(title, BorderLayout.EAST);
        top.add(searchPanel, BorderLayout.CENTER);

        JPanel wrapper = new JPanel(new BorderLayout(0, 8));
        wrapper.setOpaque(false);
        wrapper.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        wrapper.add(top, BorderLayout.NORTH);
        wrapper.add(createDateFilterBar(), BorderLayout.SOUTH);
        return wrapper;
    }

    private JPanel createDateFilterBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        bar.setOpaque(false);
        bar.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel lblImageType = new JLabel("\u0628\u062D\u062B \u0639\u0646 \u0646\u0648\u0639 \u0627\u0644\u0635\u0648\u0631\u0629:");
        lblImageType.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblImageType.setForeground(Colors.TEXT_SECONDARY);
        imageTypeCombo = new JComboBox<>();
        imageTypeCombo.setEditable(true);
        imageTypeCombo.setPreferredSize(new Dimension(200, 30));
        imageTypeCombo.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        imageTypeCombo.addItem("\u0627\u0644\u0643\u0644");
        imageTypeCombo.setSelectedItem("\u0627\u0644\u0643\u0644");
        imageTypeCombo.getEditor().getEditorComponent().addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent e) { filterTimer.restart(); }
        });
        imageTypeCombo.addActionListener(e -> applyFilter());

        fltAll       = makeFilterToggle("\u0627\u0644\u0643\u0644");
        fltToday     = makeFilterToggle("\u0627\u0644\u064A\u0648\u0645");
        fltYesterday = makeFilterToggle("\u0623\u0645\u0633");
        fltWeek      = makeFilterToggle("\u0622\u062E\u0631 \u0623\u0633\u0628\u0648\u0639");
        fltMonth     = makeFilterToggle("\u0622\u062E\u0631 \u0634\u0647\u0631");
        fltCustom    = makeFilterToggle("\u0641\u062A\u0631\u0629 \u0645\u062D\u062F\u062F\u0629");

        ButtonGroup group = new ButtonGroup();
        JToggleButton[] all = { fltAll, fltToday, fltYesterday, fltWeek, fltMonth, fltCustom };
        for (JToggleButton b : all) {
            group.add(b);
            bar.add(b);
            b.addActionListener(e -> onDateFilterChanged());
        }
        fltAll.setSelected(true);

        bar.add(Box.createHorizontalStrut(12));
        bar.add(lblImageType);
        bar.add(imageTypeCombo);

        JLabel lblFrom = new JLabel("\u0645\u0646:");
        lblFrom.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        JLabel lblTo = new JLabel("\u0625\u0644\u0649:");
        lblTo.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        dpFrom = makeFilterDatePicker();
        dpTo = makeFilterDatePicker();

        bar.add(Box.createHorizontalStrut(8));
        bar.add(lblFrom);
        bar.add(dpFrom);
        bar.add(lblTo);
        bar.add(dpTo);

        return bar;
    }

    private JToggleButton makeFilterToggle(String text) {
        JToggleButton b = new JToggleButton(text);
        b.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        b.setFocusPainted(false);
        b.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return b;
    }

    private JXDatePicker makeFilterDatePicker() {
        JXDatePicker dp = new JXDatePicker();
        dp.setFormats(DateFmt.of("yyyy-MM-dd"));
        dp.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        dp.getEditor().setFont(new Font("Segoe UI", Font.PLAIN, 12));
        dp.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        dp.addActionListener(e -> {
            if (!fltCustom.isSelected()) fltCustom.setSelected(true);
            onDateFilterChanged();
        });
        return dp;
    }

    private void onDateFilterChanged() {
        boolean custom = fltCustom.isSelected();
        dpFrom.setEnabled(custom);
        dpTo.setEnabled(custom);
        applyFilter();
    }

    private String[] currentDateRange() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        String today = f.format(cal.getTime());

        if (fltToday != null && fltToday.isSelected()) {
            return new String[]{ today, today };
        }
        if (fltYesterday != null && fltYesterday.isSelected()) {
            cal.add(java.util.Calendar.DAY_OF_MONTH, -1);
            String y = f.format(cal.getTime());
            return new String[]{ y, y };
        }
        if (fltWeek != null && fltWeek.isSelected()) {
            cal.add(java.util.Calendar.DAY_OF_MONTH, -6);
            return new String[]{ f.format(cal.getTime()), today };
        }
        if (fltMonth != null && fltMonth.isSelected()) {
            cal.add(java.util.Calendar.MONTH, -1);
            return new String[]{ f.format(cal.getTime()), today };
        }
        if (fltCustom != null && fltCustom.isSelected()) {
            String from = dpFrom.getDate() != null ? f.format(dpFrom.getDate()) : null;
            String to = dpTo.getDate() != null ? f.format(dpTo.getDate()) : null;
            if (from == null && to == null) return null;
            if (from != null && to != null && from.compareTo(to) > 0) {
                String tmp = from; from = to; to = tmp;
            }
            return new String[]{ from, to };
        }
        return null;
    }

    private JScrollPane createTablePanel() {
        String[] cols = {
            "\u0627\u0644\u0645\u0631\u064A\u0636",
            "\u0627\u0644\u062A\u0627\u0631\u064A\u062E",
            "\u0627\u0644\u0648\u0642\u062A",
            "\u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631",
            "\u0639\u062F\u062F \u0627\u0644\u0635\u0648\u0631",
            "\u0623\u0646\u0648\u0627\u0639 \u0627\u0644\u0635\u0648\u0631",
            "\u0631\u0642\u0645 \u0627\u0644\u0632\u064A\u0627\u0631\u0629"
        };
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

        sorter = new TableRowSorter<>(tableModel);
        table.setRowSorter(sorter);

        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) openSelectedVisit();
            }
        });

        // نقرة واحدة: عرض التفاصيل فوراً في اللوحة الجانبية
        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int id = getSelectedVisitId();
            if (id >= 0) loadDetails(id);
            else showEmptyDetails();
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        scroll.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        scroll.getViewport().setBackground(Color.WHITE);
        return scroll;
    }

    private JPanel createBottomBar() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 8));
        panel.setOpaque(false);
        panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        btnRefresh = new RoundedButton("\u062A\u062D\u062F\u064A\u062B",
            Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        btnDelete = new RoundedButton("\u062D\u0630\u0641",
            Colors.ERROR, new Color(211, 47, 47), Color.WHITE);

        btnRefresh.addActionListener(e -> loadVisits());
        btnDelete.addActionListener(e -> deleteSelected());

        panel.add(btnRefresh);
        panel.add(btnDelete);

        return panel;
    }

    /** إضافة صف إلى بيانات النموذج دون إطلاق حدث — يُطلق fireTableDataChanged مرة واحدة بعد الكل. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void addRowSilently(Object[] values) {
        java.util.Vector dataVector = tableModel.getDataVector();
        dataVector.add(new java.util.Vector<Object>(java.util.Arrays.asList(values)));
    }

    public void loadVisits() {
        new SwingWorker<List<VisitDAO.VisitSummary>, Void>() {
            @Override
            protected List<VisitDAO.VisitSummary> doInBackground() throws Exception {
                // استعلام واحد يجلب الزيارة + اسم المريض + عدد الصور (لا N+1 ولا وصول للقاعدة من الـ EDT)
                synchronized (ServerManager.getDatabaseLock()) {
                    return ServerManager.getVisitDAO().getAllSummaries();
                }
            }

            @Override
            protected void done() {
                try {
                    List<VisitDAO.VisitSummary> summaries = get();
                    tableModel.setRowCount(0);
                    SimpleDateFormat dateFmt = new SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
                    SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT);

                    if (summaries != null) {
                        for (VisitDAO.VisitSummary v : summaries) {
                            String patientName = v.patientName != null
                                ? v.patientName
                                : "\u0645\u0631\u064A\u0636 #" + v.patientId;
                            String date = v.createdAt != null ? dateFmt.format(v.createdAt) : "";
                            String time = v.createdAt != null ? timeFmt.format(v.createdAt) : "";
                            String reportType = v.reportType != null
                                ? v.reportType
                                : "\u063A\u064A\u0631 \u0645\u062D\u062F\u062F";

                            String imageTypes = v.imageTypes != null ? v.imageTypes : "";

                            // 7 قيم لتطابق أعمدة الجدول السبعة. تُضاف إلى بيانات النموذج
                            // مباشرةً بلا حدث لكل صف: addRow يطلق حدثاً يعالجه مرشِّح
                            // الجدول لكل صف من آلاف الزيارات.
                            addRowSilently(new Object[]{
                                patientName,
                                date,
                                time,
                                reportType,
                                v.imageCount,
                                imageTypes,
                                v.visitId
                            });
                        }
                    }
                    tableModel.fireTableDataChanged();
                    applyFilter();
                    reselectPendingVisit();
                    logger.info("\u062A\u0645 \u062A\u062D\u0645\u064A\u0644 " + tableModel.getRowCount() + " \u0632\u064A\u0627\u0631\u0629");
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A", ex);
                }
            }
        }.execute();
    }

    /**
     * خنق إعادة الفلترة.
     *
     * كانت تُعاد عند كل ضغطة زر: RowFilter.regexFilter يفحص كل أعمدة كل صف عبر
     * تعبير نمطي، على خيط الواجهة. مع آلاف الزيارات يتأخّر ظهور كل حرف تكتبه
     * الموظفة. لوحة المرضى تخنق بحثها بـ 200ms أصلاً، وهذه تطابقها الآن.
     */
    private final javax.swing.Timer filterTimer = createFilterTimer();

    private javax.swing.Timer createFilterTimer() {
        javax.swing.Timer t = new javax.swing.Timer(200, e -> applyFilter());
        t.setRepeats(false);
        return t;
    }

    private void applyFilter() {
        String q = searchField.getText().trim();
        String imageTypeQuery = "";
        if (imageTypeCombo != null) {
            Object selected = imageTypeCombo.getSelectedItem();
            imageTypeQuery = selected != null ? selected.toString().trim() : "";
        }
        boolean isImageTypeFilter = !imageTypeQuery.isEmpty() && !"\u0627\u0644\u0643\u0644".equals(imageTypeQuery);
        String[] range = currentDateRange();

        java.util.List<RowFilter<Object, Object>> filters = new java.util.ArrayList<>();

        if (!q.isEmpty()) {
            // أعمدة نصّية محدّدة بدل كل الأعمدة: البحث بلا تحديد كان يطابق
            // أرقام الزيارة والمريض المخفية فيعطي نتائج لا يفهمها المستخدم
            filters.add(RowFilter.regexFilter("(?i)" + Pattern.quote(q), 0, 1, 2, 3, 5));
        }

        if (isImageTypeFilter) {
            final String imgQ = imageTypeQuery;
            filters.add(new RowFilter<Object, Object>() {
                @Override
                public boolean include(Entry<? extends Object, ? extends Object> entry) {
                    String imageTypes = (String) entry.getValue(5);
                    if (imageTypes == null) return false;
                    return imageTypes.toLowerCase().contains(imgQ.toLowerCase());
                }
            });
        }

        if (range != null) {
            final String from = range[0];
            final String to = range[1];
            filters.add(new RowFilter<Object, Object>() {
                @Override
                public boolean include(Entry<? extends Object, ? extends Object> entry) {
                    String date = (String) entry.getValue(1);
                    if (date == null || date.isEmpty()) return false;
                    if (from != null && date.compareTo(from) < 0) return false;
                    if (to != null && date.compareTo(to) > 0) return false;
                    return true;
                }
            });
        }

        if (filters.isEmpty()) {
            sorter.setRowFilter(null);
        } else {
            sorter.setRowFilter(RowFilter.andFilter(filters));
        }
        lblCount.setText("(" + table.getRowCount() + ")");
    }

    private int getSelectedVisitId() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return -1;
        int modelRow = table.convertRowIndexToModel(viewRow);
        return (int) tableModel.getValueAt(modelRow, 6);
    }

    private String getSelectedPatientName() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return null;
        int modelRow = table.convertRowIndexToModel(viewRow);
        return (String) tableModel.getValueAt(modelRow, 0);
    }

    private void openSelectedVisit() {
        int visitId = getSelectedVisitId();
        if (visitId < 0) return;

        // النقرة المفردة (التي تسبق المزدوجة دائماً) تكون قد حمّلت بيانات اللوحة الجانبية —
        // إذا كانت جاهزة لنفس الزيارة نفتح مباشرة بدون أي قراءة إضافية
        if (detailsVisit != null && detailsPatient != null && detailsVisit.getId() == visitId) {
            openImagesFromDetails();
            return;
        }

        // وإلا: قراءة في الخلفية (لا وصول لقاعدة البيانات من الـ EDT)
        new SwingWorker<Patient, Void>() {
            @Override
            protected Patient doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    Visit v = ServerManager.getVisitDAO().getById(visitId);
                    if (v == null) return null;
                    return ServerManager.getPatientDAO().getById(v.getPatientId());
                }
            }

            @Override
            protected void done() {
                try {
                    Patient patient = get();
                    if (patient == null) {
                        ModernDialog.showError((JFrame) SwingUtilities.getWindowAncestor(VisitsPanel.this),
                            "\u062A\u0639\u0630\u0631 \u062A\u062D\u0645\u064A\u0644 \u0628\u064A\u0627\u0646\u0627\u062A \u0627\u0644\u0632\u064A\u0627\u0631\u0629");
                        return;
                    }
                    JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(VisitsPanel.this);
                    new PatientImagesDialog(owner, patient, visitId).setVisible(true);
                    // بعد إغلاق نافذة التعديل: حدّث الجدول والتفاصيل وأعد تحديد نفس الزيارة
                    pendingReselectId = visitId;
                    loadVisits();
                    loadDetails(visitId);
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u0641\u062A\u062D \u0646\u0627\u0641\u0630\u0629 \u0627\u0644\u0632\u064A\u0627\u0631\u0629", ex);
                    ModernDialog.showError((JFrame) SwingUtilities.getWindowAncestor(VisitsPanel.this),
                        "\u0641\u0634\u0644 \u0641\u062A\u062D \u0646\u0627\u0641\u0630\u0629 \u0627\u0644\u0632\u064A\u0627\u0631\u0629");
                }
            }
        }.execute();
    }

    private void deleteSelected() {
        int visitId = getSelectedVisitId();
        String name = getSelectedPatientName();
        if (visitId < 0) {
            ModernDialog.showWarning((JFrame) SwingUtilities.getWindowAncestor(this),
                "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0632\u064A\u0627\u0631\u0629 \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644");
            return;
        }
        boolean confirmed = ModernDialog.showConfirm((JFrame) SwingUtilities.getWindowAncestor(this),
            "\u0647\u0644 \u0623\u0646\u062A \u0645\u062A\u0623\u0643\u062F \u0645\u0646 \u062D\u0630\u0641 \u0632\u064A\u0627\u0631\u0629 " + name + "\u061F\n\u0633\u064A\u062A\u0645 \u062D\u0630\u0641 \u062C\u0645\u064A\u0639 \u0635\u0648\u0631 \u0627\u0644\u0623\u0634\u0639\u0629 \u0627\u0644\u0645\u0631\u062A\u0628\u0637\u0629 \u0628\u0647\u0630\u0647 \u0627\u0644\u0632\u064A\u0627\u0631\u0629 \u0623\u064A\u0636\u0627\u064B.");
        if (!confirmed) return;

        // خارج خيط الواجهة وفي معاملة واحدة: زيارة بعشر صور كانت أحد عشر
        // التزاماً منفصلاً، كلٌّ منها fsync على خيط الواجهة — تجمّد مرئي عند كل حذف.
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    ServerManager.inTransaction(() -> {
                        List<XrayImage> imgs = ServerManager.getXrayImageDAO().getByVisitId(visitId);
                        if (imgs != null) {
                            for (XrayImage img : imgs) {
                                ServerManager.getXrayImageDAO().delete(img.getId());
                            }
                        }
                        ServerManager.getVisitDAO().delete(visitId);
                    });
                }
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    // إشعار العملاء المتصلين بالتغيير (الحذف تم من واجهة السيرفر)
                    // إشعار واحد لكل نوع بيانات: العملاء المتصلون يحتاجون "xrays" أيضاً.
                    ServerManager.notifyDataChanged("visits");
                    ServerManager.notifyDataChanged("xrays");
                    showEmptyDetails();
                    ModernDialog.showSuccess((JFrame) SwingUtilities.getWindowAncestor(VisitsPanel.this),
                        "\u062A\u0645 \u062D\u0630\u0641 \u0627\u0644\u0632\u064A\u0627\u0631\u0629 \u0628\u0646\u062C\u0627\u062D");
                } catch (Exception ex) {
                    logger.error("فشل حذف الزيارة", ex);
                    ModernDialog.showError((JFrame) SwingUtilities.getWindowAncestor(VisitsPanel.this),
                        "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u062D\u0630\u0641");
                }
            }
        }.execute();
    }

    // ==================== لوحة تفاصيل الزيارة ====================

    private JPanel createDetailsPanel() {
        detailsCardLayout = new CardLayout();
        detailsCards = new JPanel(detailsCardLayout);
        detailsCards.setOpaque(false);
        detailsCards.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        detailsCards.setPreferredSize(new Dimension(360, 0));

        detailsCards.add(buildEmptyCard(), "empty");
        detailsCards.add(buildDetailsCard(), "details");
        detailsCardLayout.show(detailsCards, "empty");
        return detailsCards;
    }

    private JPanel buildEmptyCard() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        JLabel hint = new JLabel("\u0627\u062E\u062A\u0631 \u0632\u064A\u0627\u0631\u0629 \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644 \u0644\u0639\u0631\u0636 \u062A\u0641\u0627\u0635\u064A\u0644\u0647\u0627");
        hint.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        hint.setForeground(Colors.TEXT_SECONDARY);
        p.add(hint);
        return p;
    }

    private JPanel buildDetailsCard() {
        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        // ----- (1) بطاقة المريض -----
        RoundedPanel patientCard = newCard("\u0628\u064A\u0627\u0646\u0627\u062A \u0627\u0644\u0645\u0631\u064A\u0636");
        JPanel grid = new JPanel(new GridLayout(0, 1, 0, 4));
        grid.setOpaque(false);
        grid.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        dName   = addInfoRow(grid, "\u0627\u0644\u0627\u0633\u0645:");
        dFather = addInfoRow(grid, "\u0627\u0633\u0645 \u0627\u0644\u0623\u0628:");
        dMother = addInfoRow(grid, "\u0627\u0633\u0645 \u0627\u0644\u0623\u0645:");
        dAge    = addInfoRow(grid, "\u0627\u0644\u0639\u0645\u0631:");
        dPhone  = addInfoRow(grid, "\u0627\u0644\u0647\u0627\u062A\u0641:");
        patientCard.add(grid, BorderLayout.CENTER);
        stack.add(patientCard);
        stack.add(Box.createVerticalStrut(10));

        // ----- (2) صور الزيارة -----
        RoundedPanel imagesCard = newCard("\u0635\u0648\u0631 \u0627\u0644\u0632\u064A\u0627\u0631\u0629");
        String[] cols = {
            "\u0627\u0644\u0635\u0648\u0631\u0629",
            "\u0627\u0644\u0633\u0639\u0631",
            "\u0627\u0644\u0645\u062F\u0641\u0648\u0639",
            "\u0627\u0644\u0645\u062A\u0628\u0642\u064A"
        };
        imagesModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable imgTable = new JTable(imagesModel);
        imgTable.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        imgTable.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        imgTable.setRowHeight(26);
        imgTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        imgTable.setFocusable(false);
        imgTable.setRowSelectionAllowed(false);
        for (int i = 0; i < imgTable.getColumnCount(); i++) {
            DefaultTableCellRenderer rtl = new DefaultTableCellRenderer();
            rtl.setHorizontalAlignment(SwingConstants.RIGHT);
            rtl.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            imgTable.getColumnModel().getColumn(i).setCellRenderer(rtl);
        }
        imgTable.getColumnModel().getColumn(0).setPreferredWidth(140);
        JScrollPane imgScroll = new JScrollPane(imgTable);
        imgScroll.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        imgScroll.setPreferredSize(new Dimension(0, 130));
        imgScroll.getViewport().setBackground(Color.WHITE);
        imagesCard.add(imgScroll, BorderLayout.CENTER);

        dTotals = new JLabel(" ");
        dTotals.setFont(new Font("Segoe UI", Font.BOLD, 12));
        dTotals.setForeground(Colors.TEXT_PRIMARY);
        dTotals.setBorder(new EmptyBorder(6, 2, 0, 2));
        imagesCard.add(dTotals, BorderLayout.SOUTH);
        stack.add(imagesCard);
        stack.add(Box.createVerticalStrut(10));

        // ----- (3) التقرير -----
        RoundedPanel reportCard = newCard("\u0627\u0644\u062A\u0642\u0631\u064A\u0631");
        dReportType = new JLabel(" ");
        dReportType.setFont(new Font("Segoe UI", Font.BOLD, 12));
        dReportType.setForeground(Colors.PRIMARY);
        dReportType.setBorder(new EmptyBorder(0, 2, 6, 2));
        // نضيف نوع التقرير داخل لوحة الشمال أسفل العنوان (الإضافة المباشرة لـ NORTH كانت ستستبدل العنوان)
        JPanel repNorth = (JPanel) reportCard.getClientProperty("northPanel");
        repNorth.add(dReportType, BorderLayout.CENTER);

        dReportArea = new JTextArea();
        dReportArea.setEditable(false);
        dReportArea.setLineWrap(true);
        dReportArea.setWrapStyleWord(true);
        dReportArea.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dReportArea.setForeground(Colors.TEXT_PRIMARY);
        dReportArea.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        dReportArea.setBorder(new EmptyBorder(4, 6, 4, 6));
        JScrollPane repScroll = new JScrollPane(dReportArea);
        repScroll.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        repScroll.setPreferredSize(new Dimension(0, 140));
        reportCard.add(repScroll, BorderLayout.CENTER);
        stack.add(reportCard);
        stack.add(Box.createVerticalStrut(10));

        // ----- (4) أزرار الإجراءات -----
        JPanel actions = new JPanel(new GridLayout(1, 3, 8, 0));
        actions.setOpaque(false);
        actions.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        btnOpenImages = new RoundedButton("\u0641\u062A\u062D \u0627\u0644\u0635\u0648\u0631",
            Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        btnOpenReport = new RoundedButton("\u0627\u0644\u062A\u0642\u0631\u064A\u0631",
            Colors.PURPLE, new Color(123, 31, 162), Color.WHITE);
        btnOpenReceipt = new RoundedButton("\u0625\u064A\u0635\u0627\u0644",
            Colors.SUCCESS, new Color(56, 142, 60), Color.WHITE);
        btnOpenImages.addActionListener(e -> openImagesFromDetails());
        btnOpenReport.addActionListener(e -> openReportFromDetails());
        btnOpenReceipt.addActionListener(e -> openReceiptFromDetails());
        actions.add(btnOpenImages);
        actions.add(btnOpenReport);
        actions.add(btnOpenReceipt);
        stack.add(actions);
        stack.add(Box.createVerticalGlue());

        JScrollPane scroll = new JScrollPane(stack);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(scroll, BorderLayout.CENTER);
        return wrap;
    }

    private RoundedPanel newCard(String title) {
        RoundedPanel card = new RoundedPanel(12);
        card.setLayout(new BorderLayout());
        card.setBorder(new EmptyBorder(10, 12, 10, 12));
        card.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JLabel t = new JLabel(title);
        t.setFont(new Font("Segoe UI", Font.BOLD, 14));
        t.setForeground(Colors.TEXT_PRIMARY);
        t.setBorder(new EmptyBorder(0, 0, 8, 0));
        // العنوان دائماً في الأعلى؛ البطاقات التي تحتاج NORTH لعنصر آخر تضيفه بعد العنوان
        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(t, BorderLayout.NORTH);
        card.add(north, BorderLayout.NORTH);
        card.putClientProperty("northPanel", north);
        return card;
    }

    private JLabel addInfoRow(JPanel grid, String label) {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setOpaque(false);
        row.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JLabel l = new JLabel(label);
        l.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        l.setForeground(Colors.TEXT_SECONDARY);
        JLabel v = new JLabel("\u2014");
        v.setFont(new Font("Segoe UI", Font.BOLD, 13));
        v.setForeground(Colors.TEXT_PRIMARY);
        row.add(l, BorderLayout.EAST);
        row.add(v, BorderLayout.CENTER);
        grid.add(row);
        return v;
    }

    private static class VisitDetails {
        Visit visit;
        Patient patient;
        List<XrayImage> images;
    }

    private void loadDetails(int visitId) {
        final int seq = ++detailsSeq;
        new SwingWorker<VisitDetails, Void>() {
            @Override
            protected VisitDetails doInBackground() throws Exception {
                VisitDetails d = new VisitDetails();
                synchronized (ServerManager.getDatabaseLock()) {
                    d.visit = ServerManager.getVisitDAO().getById(visitId);
                    if (d.visit != null) {
                        d.patient = ServerManager.getPatientDAO().getById(d.visit.getPatientId());
                        d.images = ServerManager.getXrayImageDAO().getByVisitId(visitId);
                    }
                }
                return d;
            }

            @Override
            protected void done() {
                if (seq != detailsSeq) return; // نقرة أحدث تجاوزت هذه النتيجة
                try {
                    VisitDetails d = get();
                    if (d == null || d.visit == null || d.patient == null) {
                        showEmptyDetails();
                        return;
                    }
                    renderDetails(d);
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u062A\u0641\u0627\u0635\u064A\u0644 \u0627\u0644\u0632\u064A\u0627\u0631\u0629", ex);
                    showEmptyDetails();
                }
            }
        }.execute();
    }

    private void renderDetails(VisitDetails d) {
        detailsPatient = d.patient;
        detailsVisit = d.visit;

        dName.setText(nv(d.patient.getPatientName()));
        dFather.setText(nv(d.patient.getFatherName()));
        dMother.setText(nv(d.patient.getMotherName()));
        // بالسنوات والأشهر والأيام: الرضيع كان يظهر بشرطة فقط
        String ageText = d.patient.getAgeText();
        dAge.setText(ageText.isEmpty() ? "\u2014" : ageText);
        dPhone.setText(nv(d.patient.getPhone()));

        imagesModel.setRowCount(0);
        BigDecimal totalPrice = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        BigDecimal totalRemaining = BigDecimal.ZERO;
        if (d.images != null) {
            for (XrayImage img : d.images) {
                BigDecimal price = img.getPrice() != null ? img.getPrice() : BigDecimal.ZERO;
                BigDecimal paid = img.getPaid() != null ? img.getPaid() : BigDecimal.ZERO;
                BigDecimal rem = img.getRemaining() != null ? img.getRemaining() : BigDecimal.ZERO;
                totalPrice = totalPrice.add(price);
                totalPaid = totalPaid.add(paid);
                totalRemaining = totalRemaining.add(rem);
                imagesModel.addRow(new Object[]{ nv(img.getImageName()), price, paid, rem });
            }
        }
        dTotals.setText("\u0627\u0644\u0645\u062C\u0645\u0648\u0639: " + totalPrice
            + "   \u0627\u0644\u0645\u062F\u0641\u0648\u0639: " + totalPaid
            + "   \u0627\u0644\u0645\u062A\u0628\u0642\u064A: " + totalRemaining);

        String type = d.visit.getReportType();
        String content = d.visit.getReportContent();
        if (type != null && !type.trim().isEmpty()) {
            dReportType.setText("\u0627\u0644\u0646\u0648\u0639: " + type);
            dReportArea.setText(content != null && !content.trim().isEmpty()
                ? ReportMarkup.plainText(content)
                : "(\u0644\u0645 \u064A\u064F\u0643\u062A\u0628 \u0646\u0635 \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0628\u0639\u062F)");
        } else {
            dReportType.setText("\u0644\u0627 \u064A\u0648\u062C\u062F \u062A\u0642\u0631\u064A\u0631 \u0644\u0647\u0630\u0647 \u0627\u0644\u0632\u064A\u0627\u0631\u0629");
            dReportArea.setText("");
        }
        dReportArea.setCaretPosition(0);

        detailsCardLayout.show(detailsCards, "details");
    }

    private void showEmptyDetails() {
        detailsPatient = null;
        detailsVisit = null;
        detailsCardLayout.show(detailsCards, "empty");
    }

    private String nv(String v) {
        return (v == null || v.trim().isEmpty()) ? "\u2014" : v.trim();
    }

    private void reselectPendingVisit() {
        if (pendingReselectId < 0) return;
        int target = pendingReselectId;
        pendingReselectId = -1;
        for (int m = 0; m < tableModel.getRowCount(); m++) {
            Object v = tableModel.getValueAt(m, 6);
            if (v instanceof Integer && (Integer) v == target) {
                int viewRow = table.convertRowIndexToView(m);
                if (viewRow >= 0) {
                    table.setRowSelectionInterval(viewRow, viewRow);
                    table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
                }
                return;
            }
        }
    }

    // ===== إجراءات لوحة التفاصيل =====

    private void openImagesFromDetails() {
        if (detailsPatient == null || detailsVisit == null) return;
        int visitId = detailsVisit.getId();
        JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(this);
        new PatientImagesDialog(owner, detailsPatient, visitId).setVisible(true);
        pendingReselectId = visitId;
        loadVisits();
        loadDetails(visitId);
    }

    private void openReportFromDetails() {
        if (detailsPatient == null || detailsVisit == null) return;
        int visitId = detailsVisit.getId();
        JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(this);

        String type = detailsVisit.getReportType();
        if (type == null || type.trim().isEmpty()) {
            String[] options = {
                "\u062A\u0642\u0631\u064A\u0631 \u0637\u0628\u064A\u0639\u064A",
                "\u062A\u0642\u0631\u064A\u0631 \u0645\u0631\u0636\u064A"
            };
            int choice = JOptionPane.showOptionDialog(this,
                "\u0627\u062E\u062A\u0631 \u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631:",
                "\u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                null, options, options[0]);
            if (choice < 0) return;
            type = options[choice];
        }

        new com.server.xray.clinic.views.dialogs.MedicalReportDialog(owner, detailsPatient, visitId, type).setVisible(true);
        pendingReselectId = visitId;
        loadVisits();
        loadDetails(visitId);
    }

    private void openReceiptFromDetails() {
        if (detailsPatient == null || detailsVisit == null) return;
        JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(this);
        new com.server.xray.clinic.views.dialogs.PaymentReceiptDialog(owner, detailsPatient, detailsVisit.getId()).setVisible(true);
    }
}
