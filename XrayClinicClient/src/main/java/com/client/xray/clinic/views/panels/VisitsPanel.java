package com.client.xray.clinic.views.panels;

import com.client.xray.clinic.models.Patient;
import com.client.xray.clinic.models.Visit;
import com.client.xray.clinic.models.XrayImage;
import com.client.xray.clinic.network.ClientManager;
import com.client.xray.clinic.network.MessageProtocol;
import com.client.xray.clinic.utils.Colors;
import com.client.xray.clinic.utils.DateFmt;
import com.client.xray.clinic.utils.Logger;
import com.client.xray.clinic.utils.ReportMarkup;
import com.client.xray.clinic.views.components.RoundedButton;
import com.client.xray.clinic.views.components.RoundedPanel;
import com.client.xray.clinic.views.components.RoundedSearchField;
import com.client.xray.clinic.views.dialogs.ModernDialog;
import com.client.xray.clinic.views.dialogs.MedicalReportDialog;
import com.client.xray.clinic.views.dialogs.PatientImagesDialog;
import com.client.xray.clinic.views.dialogs.PaymentReceiptDialog;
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
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.regex.Pattern;

public class VisitsPanel extends JPanel {

    private Logger logger = Logger.getInstance();
    private ClientManager clientManager;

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

    private JPanel detailsCards;
    private CardLayout detailsCardLayout;
    private JLabel dName, dFather, dMother, dAge, dPhone;
    private DefaultTableModel imagesModel;
    private JLabel dTotals;
    private JLabel dReportType;
    private JTextArea dReportArea;
    private RoundedButton btnOpenImages, btnOpenReport, btnOpenReceipt;
    private Patient detailsPatient;
    private Visit detailsVisit;
    private int detailsSeq = 0;
    private int pendingReselectId = -1;

    /**
     * كاش محدود بآخر المرضى المعروضين.
     *
     * كان HashMap بلا حدّ ولا تنظيف: ينمو بمريض لكل صف ظهر في الجلسة ولا يُفرَّغ
     * أبداً. على نسخة 32-بت بذاكرة محدودة مع توليد PDF، كان يضيف ضغطاً لا داعي له.
     * LinkedHashMap بترتيب الوصول يُسقط الأقدم تلقائياً.
     */
    private static final int PATIENT_CACHE_MAX = 500;
    private final Map<Integer, Patient> patientCache =
        new LinkedHashMap<Integer, Patient>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Integer, Patient> eldest) {
                return size() > PATIENT_CACHE_MAX;
            }
        };
    private Map<Integer, List<XrayImage>> xraysCache = new HashMap<>();
    private boolean awaitingPatientsForOpen = false;
    private int pendingOpenVisitId = -1;
    private int pendingOpenPatientId = -1;

    private boolean loadingDetails = false;
    private int loadingDetailsVisitId = -1;
    private int loadingDetailsPatientId = -1;
    private Patient pendingDetailsPatient;
    private List<XrayImage> pendingDetailsImages;
    private String pendingDetailsReportType;
    private String pendingDetailsReportContent;

    public VisitsPanel() {
        clientManager = ClientManager.getInstance();
        clientManager.addResponseHandler(this::handleServerResponse);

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
        if (clientManager.isConnected()) {
            clientManager.getImageTypes();
        }
    }

    private void handleServerResponse(String command, String data) {
        SwingUtilities.invokeLater(() -> {
            try {
                switch (command) {
                    case MessageProtocol.CMD_GET_VISIT_SUMMAS:
                        onSummariesLoaded(data);
                        break;

                    case MessageProtocol.CMD_DELETE_VISIT:
                        logger.info("\u062A\u0645 \u062D\u0630\u0641 \u0627\u0644\u0632\u064A\u0627\u0631\u0629 \u0628\u0646\u062C\u0627\u062D");
                        ModernDialog.showSuccess(getParentFrame(), "\u062A\u0645 \u062D\u0630\u0641 \u0627\u0644\u0632\u064A\u0627\u0631\u0629 \u0628\u0646\u062C\u0627\u062D");
                        loadVisits();
                        break;

                    case MessageProtocol.CMD_GET_IMAGE_TYPES:
                        processImageTypes(data);
                        break;

                    case MessageProtocol.CMD_NOTIFY_DATA_CHANGED:
                        if ("visits".equals(data) || "xrays".equals(data) || data == null) {
                            if ("xrays".equals(data) || data == null) {
                                xraysCache.clear();
                            }
                            loadVisits();
                        }
                        if ("lookups".equals(data) || data == null) {
                            loadImageTypes();
                        }
                        break;

                    case MessageProtocol.CMD_GET_PATIENT_BY_ID:
                        Patient patient = ClientManager.parsePatient(data);
                        if (patient != null) {
                            patientCache.put(patient.getId(), patient);
                            if (awaitingPatientsForOpen && pendingOpenPatientId == patient.getId()) {
                                awaitingPatientsForOpen = false;
                                JFrame owner = getParentFrame();
                                new PatientImagesDialog(owner, patient, pendingOpenVisitId).setVisible(true);
                                pendingReselectId = pendingOpenVisitId;
                                loadVisits();
                            }
                            if (loadingDetails && loadingDetailsPatientId == patient.getId()) {
                                pendingDetailsPatient = patient;
                                tryRenderDetails();
                            }
                        }
                        break;

                case MessageProtocol.CMD_GET_XRAYS_BY_VISIT:
                    List<XrayImage> images = ClientManager.parseXrayImagesList(data);
                    if (images != null) {
                        if (!images.isEmpty()) {
                            int imgVisitId = images.get(0).getVisitId();
                            xraysCache.put(imgVisitId, images);
                            if (loadingDetails && loadingDetailsVisitId == imgVisitId) {
                                pendingDetailsImages = images;
                                tryRenderDetails();
                            }
                        } else if (loadingDetails) {
                            pendingDetailsImages = new ArrayList<>();
                            tryRenderDetails();
                        }
                    }
                    break;

                    case MessageProtocol.CMD_GET_REPORT:
                        if (loadingDetails && data != null && !data.isEmpty() && !"null".equals(data)) {
                            try {
                                com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(data).getAsJsonObject();
                                // تقرير زيارة أخرى (طلبته نافذة أخرى) لا يُعرض في تفاصيل هذه الزيارة
                                if (obj.has("visitId") && obj.get("visitId").getAsInt() != loadingDetailsVisitId) break;
                                pendingDetailsReportType = obj.has("reportType") ? obj.get("reportType").getAsString() : "";
                                pendingDetailsReportContent = obj.has("reportContent") ? obj.get("reportContent").getAsString() : "";
                            } catch (Exception e) {
                                pendingDetailsReportType = data;
                                pendingDetailsReportContent = "";
                            }
                            tryRenderDetails();
                        }
                        break;

                    case MessageProtocol.CMD_ERROR:
                        ModernDialog.showError(getParentFrame(), data);
                        break;
                }
            } catch (Exception e) {
                logger.error("خطأ في معالجة رد السيرفر: " + command, e);
                loadingDetails = false;
                showEmptyDetails();
            }
        });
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
        JToggleButton[] allBtns = { fltAll, fltToday, fltYesterday, fltWeek, fltMonth, fltCustom };
        for (JToggleButton b : allBtns) {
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
            "\u0631\u0642\u0645 \u0627\u0644\u0632\u064A\u0627\u0631\u0629",
            "\u0631\u0642\u0645 \u0627\u0644\u0645\u0631\u064A\u0636"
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
        table.getColumnModel().getColumn(7).setMinWidth(0);
        table.getColumnModel().getColumn(7).setMaxWidth(0);
        table.getColumnModel().getColumn(7).setPreferredWidth(0);

        sorter = new TableRowSorter<>(tableModel);
        table.setRowSorter(sorter);

        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) openSelectedVisit();
            }
        });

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

    public void loadVisits() {
        if (!clientManager.isConnected()) {
            // تحميل صامت عند عدم الاتصال — لا رسالة تحذيرية عند بدء التطبيق
            return;
        }
        clientManager.getVisitSummaries();
    }

    /**
     * يملأ جدول الزيارات من الملخص.
     *
     * قيس على ويندوز 7 (9072 زيارة): تجمّد 4.3 ثانية هنا. السبب طلب GET_PATIENT_BY_ID
     * مسبق لكل صف (لا لكل مريض — المريض بثلاث زيارات يُطلب ثلاث مرات) يُكتب على
     * المقبس من خيط الواجهة، فيمتلئ مخزن الإرسال وتتوقف الكتابة حتى يعالج السيرفر
     * آلاف الطلبات تحت قفل القاعدة. حُذف: فتح الزيارة وعرض تفاصيلها يطلبان المريض
     * عند الحاجة. والصفوف تُضاف دفعة واحدة بحدث واحد بدل حدث لكل صف.
     */
    private void onSummariesLoaded(String data) {
        tableModel.setRowCount(0);
        @SuppressWarnings("rawtypes")
        java.util.Vector rows = tableModel.getDataVector();
        try {
            com.google.gson.JsonArray arr = com.google.gson.JsonParser.parseString(data).getAsJsonArray();
            for (com.google.gson.JsonElement el : arr) {
                com.google.gson.JsonObject obj = el.getAsJsonObject();
                int visitId = obj.get("visitId").getAsInt();
                int patientId = obj.get("patientId").getAsInt();
                String patientName = obj.has("patientName") && !obj.get("patientName").isJsonNull()
                    ? obj.get("patientName").getAsString() : "\u0645\u0631\u064A\u0636 #" + patientId;
                String reportType = obj.has("reportType") && !obj.get("reportType").isJsonNull()
                    ? obj.get("reportType").getAsString() : "\u063A\u064A\u0631 \u0645\u062D\u062F\u062F";
                int imageCount = obj.has("imageCount") ? obj.get("imageCount").getAsInt() : 0;
                String imageTypes = obj.has("imageTypes") && !obj.get("imageTypes").isJsonNull()
                    ? obj.get("imageTypes").getAsString() : "";

                String date = "";
                String time = "";
                if (obj.has("createdAt") && !obj.get("createdAt").isJsonNull()) {
                    String createdStr = obj.get("createdAt").getAsString();
                    if (createdStr.length() >= 10) date = createdStr.substring(0, 10);
                    if (createdStr.length() >= 19) time = createdStr.substring(11, 19);
                }

                addRowSilently(rows, new java.util.Vector<Object>(java.util.Arrays.asList(
                    patientName,
                    date,
                    time,
                    reportType,
                    imageCount,
                    imageTypes,
                    visitId,
                    patientId
                )));
            }
        } catch (Exception e) {
            logger.error("\u062E\u0637\u0623 \u0641\u064A \u062A\u062D\u0644\u064A\u0644 \u0645\u0644\u062E\u0635 \u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A", e);
        }
        tableModel.fireTableDataChanged();
        applyFilter();
        reselectPendingVisit();
        loadImageTypes();
        logger.info("\u062A\u0645 \u062A\u062D\u0645\u064A\u0644 " + tableModel.getRowCount() + " \u0632\u064A\u0627\u0631\u0629 (\u0645\u0644\u062E\u0635)");
    }

    /** إضافة صف إلى بيانات النموذج دون إطلاق حدث — يُطلق fireTableDataChanged مرة واحدة بعد الكل. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void addRowSilently(java.util.Vector rows, java.util.Vector<Object> row) {
        rows.add(row);
    }

    @SuppressWarnings("unchecked")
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
                    String dateVal = (String) entry.getValue(1);
                    if (dateVal == null || dateVal.isEmpty()) return false;
                    if (from != null && dateVal.compareTo(from) < 0) return false;
                    if (to != null && dateVal.compareTo(to) > 0) return false;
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

    @SuppressWarnings("unchecked")
    private void processImageTypes(String data) {
        java.util.List<String> types = ClientManager.parseStringList(data);
        if (types == null) return;
        // \u0646\u0645\u0648\u0630\u062c \u062c\u062f\u064a\u062f \u064a\u064f\u0631\u0643\u064e\u0651\u0628 \u0645\u0631\u0629 \u0648\u0627\u062d\u062f\u0629: addItem \u0639\u0646\u0635\u0631\u0627\u064b \u0639\u0646\u0635\u0631\u0627\u064b \u0643\u0627\u0646 \u064a\u0637\u0644\u0642 applyFilter
        // \u0645\u0639 \u0643\u0644 \u0646\u0648\u0639\u060c \u0641\u064a\u064f\u0639\u0627\u062f \u062a\u0635\u0641\u064a\u0629 \u062c\u062f\u0648\u0644 \u0627\u0644\u0632\u064a\u0627\u0631\u0627\u062a \u0643\u0644\u0647 \u0639\u0634\u0631\u0627\u062a \u0627\u0644\u0645\u0631\u0627\u062a (3.5 \u062b\u0627\u0646\u064a\u0629 \u0639\u0644\u0649 \u0648\u064a\u0646\u062f\u0648\u0632 7)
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

    private int getSelectedVisitId() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return -1;
        int modelRow = table.convertRowIndexToModel(viewRow);
        return (int) tableModel.getValueAt(modelRow, 6);
    }

    private int getSelectedPatientId() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return -1;
        int modelRow = table.convertRowIndexToModel(viewRow);
        return (int) tableModel.getValueAt(modelRow, 7);
    }

    private String getSelectedPatientName() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return null;
        int modelRow = table.convertRowIndexToModel(viewRow);
        return (String) tableModel.getValueAt(modelRow, 0);
    }

    private void openSelectedVisit() {
        int visitId = getSelectedVisitId();
        int patientId = getSelectedPatientId();
        if (visitId < 0 || patientId < 0) return;

        Patient cached = patientCache.get(patientId);
        if (cached != null) {
            JFrame owner = getParentFrame();
            new PatientImagesDialog(owner, cached, visitId).setVisible(true);
            pendingReselectId = visitId;
            loadVisits();
        } else {
            awaitingPatientsForOpen = true;
            pendingOpenVisitId = visitId;
            pendingOpenPatientId = patientId;
            clientManager.getPatientById(patientId);
        }
    }

    private void deleteSelected() {
        int visitId = getSelectedVisitId();
        String name = getSelectedPatientName();
        if (visitId < 0) {
            ModernDialog.showWarning(getParentFrame(),
                "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0632\u064A\u0627\u0631\u0629 \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644");
            return;
        }

        if (!clientManager.isConnected()) {
            ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u0644\u0627\u062A\u0635\u0627\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631 \u0623\u0648\u0644\u0627\u064B");
            return;
        }

        boolean confirmed = ModernDialog.showConfirm(getParentFrame(),
            "\u0647\u0644 \u0623\u0646\u062A \u0645\u062A\u0623\u0643\u062F \u0645\u0646 \u062D\u0630\u0641 \u0632\u064A\u0627\u0631\u0629 " + name + "\u061F\n\u0633\u064A\u062A\u0645 \u062D\u0630\u0641 \u062C\u0645\u064A\u0639 \u0635\u0648\u0631 \u0627\u0644\u0623\u0634\u0639\u0629 \u0627\u0644\u0645\u0631\u062A\u0628\u0637\u0629 \u0628\u0647\u0630\u0647 \u0627\u0644\u0632\u064A\u0627\u0631\u0629 \u0623\u064A\u0636\u0627\u064B.");
        if (!confirmed) return;

        clientManager.deleteVisit(visitId);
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

        RoundedPanel imagesCard = newCard("\u0635\u0648\u0631 \u0627\u0644\u0632\u064A\u0627\u0631\u0629");
        String[] imgCols = {
            "\u0627\u0644\u0635\u0648\u0631\u0629",
            "\u0627\u0644\u0633\u0639\u0631",
            "\u0627\u0644\u0645\u062F\u0641\u0648\u0639",
            "\u0627\u0644\u0645\u062A\u0628\u0642\u064A"
        };
        imagesModel = new DefaultTableModel(imgCols, 0) {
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

        RoundedPanel reportCard = newCard("\u0627\u0644\u062A\u0642\u0631\u064A\u0631");
        dReportType = new JLabel(" ");
        dReportType.setFont(new Font("Segoe UI", Font.BOLD, 12));
        dReportType.setForeground(Colors.PRIMARY);
        dReportType.setBorder(new EmptyBorder(0, 2, 6, 2));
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

    private void loadDetails(int visitId) {
        final int seq = ++detailsSeq;
        loadingDetails = true;
        loadingDetailsVisitId = visitId;
        loadingDetailsPatientId = -1;
        pendingDetailsPatient = null;
        pendingDetailsImages = null;
        pendingDetailsReportType = null;
        pendingDetailsReportContent = null;

        int patientId = -1;
        for (int m = 0; m < tableModel.getRowCount(); m++) {
            Object vid = tableModel.getValueAt(m, 6);
            if (vid instanceof Integer && (Integer) vid == visitId) {
                Object pid = tableModel.getValueAt(m, 7);
                if (pid instanceof Integer) patientId = (Integer) pid;
                break;
            }
        }

        if (patientId < 0) {
            loadingDetails = false;
            showEmptyDetails();
            return;
        }

        loadingDetailsPatientId = patientId;

        Patient cachedPatient = patientCache.get(patientId);
        if (cachedPatient != null) {
            pendingDetailsPatient = cachedPatient;
        } else {
            clientManager.getPatientById(patientId);
        }

        List<XrayImage> cachedXrays = xraysCache.get(visitId);
        if (cachedXrays != null) {
            pendingDetailsImages = cachedXrays;
        } else {
            clientManager.getXraysByVisit(visitId);
        }

        Visit cachedVisit = findVisitInTable(visitId);
        if (cachedVisit != null) {
            pendingDetailsReportType = cachedVisit.getReportType();
            pendingDetailsReportContent = cachedVisit.getReportContent();
        }

        clientManager.getReport(visitId);

        tryRenderDetails();
    }

    private Visit findVisitInTable(int visitId) {
        for (int m = 0; m < tableModel.getRowCount(); m++) {
            Object vid = tableModel.getValueAt(m, 6);
            if (vid instanceof Integer && (Integer) vid == visitId) {
                String type = (String) tableModel.getValueAt(m, 3);
                Visit v = new Visit();
                v.setId(visitId);
                v.setReportType("\u063A\u064A\u0631 \u0645\u062D\u062F\u062F".equals(type) ? null : type);
                return v;
            }
        }
        return null;
    }

    private void tryRenderDetails() {
        if (!loadingDetails) return;
        if (pendingDetailsPatient == null) return;
        if (pendingDetailsImages == null) return;

        final int seq = detailsSeq;
        loadingDetails = false;

        Patient patient = pendingDetailsPatient;
        Visit visit = new Visit();
        visit.setId(loadingDetailsVisitId);
        visit.setPatientId(loadingDetailsPatientId);
        visit.setReportType(pendingDetailsReportType);
        visit.setReportContent(pendingDetailsReportContent);

        detailsPatient = patient;
        detailsVisit = visit;

        if (detailsSeq != seq) return;

        dName.setText(nv(patient.getPatientName()));
        dFather.setText(nv(patient.getFatherName()));
        dMother.setText(nv(patient.getMotherName()));
        // بالسنوات والأشهر والأيام: الرضيع كان يظهر بشرطة فقط
        String ageText = patient.getAgeText();
        dAge.setText(ageText.isEmpty() ? "\u2014" : ageText);
        dPhone.setText(nv(patient.getPhone()));

        imagesModel.setRowCount(0);
        BigDecimal totalPrice = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        BigDecimal totalRemaining = BigDecimal.ZERO;
        for (XrayImage img : pendingDetailsImages) {
            BigDecimal price = img.getPrice() != null ? img.getPrice() : BigDecimal.ZERO;
            BigDecimal paid = img.getPaid() != null ? img.getPaid() : BigDecimal.ZERO;
            BigDecimal rem = img.getRemaining() != null ? img.getRemaining() : BigDecimal.ZERO;
            totalPrice = totalPrice.add(price);
            totalPaid = totalPaid.add(paid);
            totalRemaining = totalRemaining.add(rem);
            imagesModel.addRow(new Object[]{ nv(img.getImageName()), price, paid, rem });
        }
        dTotals.setText("\u0627\u0644\u0645\u062C\u0645\u0648\u0639: " + totalPrice
            + "   \u0627\u0644\u0645\u062F\u0641\u0648\u0639: " + totalPaid
            + "   \u0627\u0644\u0645\u062A\u0628\u0642\u064A: " + totalRemaining);

        String type = visit.getReportType();
        String content = visit.getReportContent();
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
        loadingDetails = false;
        detailsPatient = null;
        detailsVisit = null;
        detailsCardLayout.show(detailsCards, "empty");
    }

    private String nv(String v) {
        return (v == null || v.trim().isEmpty()) ? "\u2014" : v.trim();
    }

    // ===== إجراءات لوحة التفاصيل =====

    private void openImagesFromDetails() {
        if (detailsPatient == null || detailsVisit == null) return;
        JFrame owner = getParentFrame();
        new PatientImagesDialog(owner, detailsPatient, detailsVisit.getId()).setVisible(true);
        pendingReselectId = detailsVisit.getId();
        loadVisits();
    }

    private void openReportFromDetails() {
        if (detailsPatient == null || detailsVisit == null) return;
        JFrame owner = getParentFrame();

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

        new MedicalReportDialog(owner, detailsPatient, detailsVisit.getId(), type).setVisible(true);
        pendingReselectId = detailsVisit.getId();
        loadVisits();
    }

    private void openReceiptFromDetails() {
        if (detailsPatient == null || detailsVisit == null) return;
        JFrame owner = getParentFrame();
        PaymentReceiptDialog.open(owner, detailsPatient, detailsVisit.getId(), pendingDetailsImages != null ? pendingDetailsImages : new ArrayList<>());
    }

    private JFrame getParentFrame() {
        return (JFrame) SwingUtilities.getWindowAncestor(this);
    }
}
