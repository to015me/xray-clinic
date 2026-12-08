package com.client.xray.clinic.views.panels;

import com.client.xray.clinic.models.Patient;
import com.client.xray.clinic.models.Visit;
import com.client.xray.clinic.models.XrayImage;
import com.client.xray.clinic.network.ClientManager;
import com.client.xray.clinic.network.MessageProtocol;
import com.client.xray.clinic.utils.Colors;
import com.client.xray.clinic.utils.NumericDocument;
import com.client.xray.clinic.utils.DateFmt;
import com.client.xray.clinic.utils.Logger;
import com.client.xray.clinic.utils.ReportMarkup;
import com.client.xray.clinic.views.components.*;
import com.client.xray.clinic.views.dialogs.ModernDialog;
import com.client.xray.clinic.views.dialogs.PatientImagesDialog;
import com.client.xray.clinic.views.dialogs.PaymentReceiptDialog;
import org.jdesktop.swingx.JXDatePicker;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.util.List;

public class PatientInfoPanel extends JPanel {

private Logger logger = Logger.getInstance();
    private ClientManager clientManager;

    private JTextField txtName, txtFather, txtMother, txtPhone, txtAge;
    private JTextField txtPatientNumber;
    private JXDatePicker datePicker;
    private RoundedButton btnNew, btnSave, btnUpdate, btnDelete;
    private boolean updatingAge = false;

    private DefaultListModel<Patient> patientsModel;
    private DefaultListModel<Patient> filteredPatientsModel;
    private JList<Patient> listPatients;
    private RoundedSearchField searchField;
    private JLabel lblPatientCount;

    private DefaultTableModel visitsTableModel;
    private JTable tableVisits;

    private Patient currentPatient = null;

    // --- Visit details side panel ---
    private JPanel pvDetailsCards;
    private CardLayout pvDetailsLayout;
    private DefaultTableModel pvImagesModel;
    private JLabel pvTotals, pvReportType;
    private JTextArea pvReportArea;
    private Visit pvSelectedVisit;
    private List<XrayImage> pvCachedXrays = new java.util.ArrayList<>();
    private int pvDetailsVisitId = -1;
    private int pendingAutoSelectVisitId = -1;
    /**
     * رقم المريض الذي طلبته هذه اللوحة عبر GET_PATIENT_BY_ID، أو -1 إن لم تطلب شيئاً.
     *
     * الردود تُبثّ إلى كل المستمعين حسب اسم الأمر فقط. ولوحة الزيارات تطلب نفس الأمر
     * في الخلفية لملء الكاش، فكانت ردودها تستبدل النموذج و currentPatient أثناء كتابة
     * مريض جديد — ثم يُحفظ على مريض غريب. هذا الحارس يقبل الرد المطلوب فقط.
     */
    private int awaitingPatientId = -1;
    private Visit pvPendingVisit;
    private List<XrayImage> pvPendingImages;

    // --- All/Today toggle ---
    private JToggleButton btnAllPatients, btnTodayPatients;
    private ButtonGroup toggleGroup;
    private javax.swing.Timer searchTimer;
public PatientInfoPanel() {
        clientManager = ClientManager.getInstance();
        logger.info("\u062a\u0645 \u062a\u062d\u0645\u064a\u0644 \u0644\u0648\u062d\u0629 \u0627\u0644\u0645\u0631\u0636\u0649 (\u0648\u0636\u0639 \u0627\u0644\u0639\u0645\u064a\u0644)");
        clientManager.addResponseHandler(this::handleServerResponse);
        clientManager.addDisconnectionListener(this::handleDisconnection);
        setLayout(new BorderLayout(15, 15));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));
        setBackground(Colors.BG_MAIN);
        JPanel centerPanel = new JPanel(new BorderLayout(10, 10));
        centerPanel.setOpaque(false);
        centerPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        centerPanel.add(createFormPanel(), BorderLayout.NORTH);
        centerPanel.add(createVisitsPanel(), BorderLayout.CENTER);
        centerPanel.add(createButtonsPanel(), BorderLayout.SOUTH);
        add(centerPanel, BorderLayout.CENTER);
        add(createRightPanel(), BorderLayout.EAST);
        setupActions();
    }

    private void handleServerResponse(String command, String data) {
        SwingUtilities.invokeLater(() -> {
            switch (command) {
                case MessageProtocol.CMD_GET_ALL_PATIENTS:
                    List<Patient> patients = ClientManager.parsePatientsList(data);
                    updatePatientList(patients);
                    break;
                case MessageProtocol.CMD_GET_TODAY_PATIENTS:
                    List<Patient> todayPatients = ClientManager.parsePatientsList(data);
                    updatePatientList(todayPatients);
                    break;
                case MessageProtocol.CMD_SEARCH_PATIENTS:
                    List<Patient> searchResults = ClientManager.parsePatientsList(data);
                    updatePatientList(searchResults);
                    break;
                case MessageProtocol.CMD_ADD_PATIENT:
                    Patient addedPatient = ClientManager.parsePatient(data);
                    if (addedPatient != null && addedPatient.getId() > 0) {
                        currentPatient = addedPatient;
                        populateForm(addedPatient);
                        logger.info("\u062a\u0645 \u0625\u0636\u0627\u0641\u0629 \u0645\u0631\u064a\u0636: " + addedPatient.getPatientName());
                        loadPatientsFromServer();
                        Visit newVisit = new Visit();
                        newVisit.setPatientId(addedPatient.getId());
                        clientManager.addVisit(newVisit);
                    } else {
                        loadPatientsFromServer();
                    }
                    break;
                case MessageProtocol.CMD_UPDATE_PATIENT:
                    logger.info("\u062a\u0645 \u062a\u062d\u062f\u064a\u062b \u0627\u0644\u0645\u0631\u064a\u0636");
                    ModernDialog.showSuccess(getParentFrame(), "\u062a\u0645 \u0627\u0644\u062a\u062d\u062f\u064a\u062b \u0628\u0646\u062c\u0627\u062d");
                    loadPatientsFromServer();
                    break;
                case MessageProtocol.CMD_DELETE_PATIENT:
                    logger.info("\u062a\u0645 \u062d\u0630\u0641 \u0627\u0644\u0645\u0631\u064a\u0636");
                    ModernDialog.showSuccess(getParentFrame(), "\u062a\u0645 \u0627\u0644\u062d\u0630\u0641 \u0628\u0646\u062c\u0627\u062d");
                    clearForm();
                    loadPatientsFromServer();
                    break;
                case MessageProtocol.CMD_NOTIFY_DATA_CHANGED:
                    if ("patients".equals(data) || data == null) loadPatientsFromServer();
                    if (("visits".equals(data) || "xrays".equals(data) || data == null) && currentPatient != null)
                        loadVisits(currentPatient.getId());
                    if ("xrays".equals(data) && pvDetailsVisitId > 0) loadSelectedVisitDetails(pvDetailsVisitId);
                    break;
                case MessageProtocol.CMD_GET_PATIENT_BY_ID:
                    Patient patient = ClientManager.parsePatient(data);
                    // نقبل الرد الذي طلبناه وحده: لوحة الزيارات تطلب نفس الأمر في
                    // الخلفية، وكان ردّها يستبدل النموذج أثناء كتابة مريض جديد.
                    if (patient != null && patient.getId() == awaitingPatientId) {
                        awaitingPatientId = -1;
                        currentPatient = patient;
                        populateForm(patient);
                    }
                    break;
                case MessageProtocol.CMD_ADD_VISIT:
                    if (currentPatient != null) {
                        try {
                            com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(data).getAsJsonObject();
                            int visitId = obj.has("id") ? obj.get("id").getAsInt() : -1;
                            if (visitId > 0) {
                                pendingAutoSelectVisitId = visitId;
                                loadVisits(currentPatient.getId());
                                SwingUtilities.invokeLater(() -> new PatientImagesDialog(getParentFrame(), currentPatient, visitId).setVisible(true));
                            }
                        } catch (Exception ex) { loadVisits(currentPatient.getId()); }
                    }
                    break;
                case MessageProtocol.CMD_GET_VISITS_BY_PATIENT:
                    List<Visit> visits = ClientManager.parseVisitsList(data);
                    updateVisitsTable(visits);
                    break;
                // الحارس هو رقم الزيارة المعروضة لا مجرّد pvDetailsSeq > 0، فذاك يصير
                // صحيحاً دائماً بعد أول تحميل وتُرسم عندها تفاصيل زيارة لوحة أخرى.
                case MessageProtocol.CMD_GET_VISIT_BY_ID:
                    if (pvDetailsVisitId > 0 && data != null) {
                        Visit visit = ClientManager.parseVisit(data);
                        if (visit != null && visit.getId() == pvDetailsVisitId) {
                            pvPendingVisit = visit;
                            tryRenderDetails();
                        }
                    }
                    break;
                case MessageProtocol.CMD_GET_XRAYS_BY_VISIT:
                    if (pvDetailsVisitId > 0 && data != null) {
                        List<XrayImage> images = ClientManager.parseXrayImagesList(data);
                        // القائمة الفارغة لا تحمل رقم زيارة؛ نقبلها فقط ونحن ننتظر
                        // تفاصيل زيارة لم تصل صورها بعد
                        if (images != null
                                && (images.isEmpty()
                                    ? pvPendingImages == null
                                    : images.get(0).getVisitId() == pvDetailsVisitId)) {
                            pvPendingImages = images;
                            tryRenderDetails();
                        }
                    }
                    break;
                case MessageProtocol.CMD_GET_REPORT:
                    // رد التقرير لا يحمل رقم زيارة، فالحارس هو وجود زيارة معروضة
                    // وصلت بياناتها فعلاً — لا مجرّد أن تحميلاً وقع يوماً ما.
                    if (pvDetailsVisitId > 0 && pvPendingVisit != null
                            && data != null && !data.isEmpty() && !"null".equals(data)) {
                        try {
                            com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(data).getAsJsonObject();
                            if (pvPendingVisit != null) {
                                if (obj.has("reportType") && !obj.get("reportType").isJsonNull())
                                    pvPendingVisit.setReportType(obj.get("reportType").getAsString());
                                if (obj.has("reportContent") && !obj.get("reportContent").isJsonNull())
                                    pvPendingVisit.setReportContent(obj.get("reportContent").getAsString());
                            }
                            tryRenderDetails();
                        } catch (Exception e) { }
                    }
                    break;
                case MessageProtocol.CMD_ERROR:
                    ModernDialog.showError(getParentFrame(), data);
                    break;
            }
        });
    }

    private void handleDisconnection(String message) {
        SwingUtilities.invokeLater(() -> {
            if (!clientManager.isConnected() && !clientManager.isReconnecting()) {
                patientsModel.clear();
                filteredPatientsModel.clear();
                visitsTableModel.setRowCount(0);
                clearForm();
                lblPatientCount.setText("(0)");
                ModernDialog.showWarning(getParentFrame(), message);
            }
        });
    }

    private JPanel createFormPanel() {
        RoundedPanel formCard = new RoundedPanel();
        formCard.setLayout(new BorderLayout());
        formCard.setBorder(BorderFactory.createEmptyBorder(20, 25, 20, 25));
        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        titlePanel.setOpaque(false);
        JLabel titleLabel = new JLabel("\u0627\u0644\u0645\u0639\u0644\u0648\u0645\u0627\u062a \u0627\u0644\u0634\u062e\u0635\u064a\u0629 \u0644\u0644\u0645\u0631\u064a\u0636");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        titleLabel.setForeground(Colors.TEXT_PRIMARY);
        titlePanel.add(titleLabel);
        titlePanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        formCard.add(titlePanel, BorderLayout.NORTH);
        JPanel fieldsPanel = new JPanel(new GridLayout(2, 3, 15, 10));
        fieldsPanel.setOpaque(false);
        txtName = new RoundedTextField();
        txtFather = new RoundedTextField();
        txtMother = new RoundedTextField();
        txtPhone = createNumericField(10);
        txtPatientNumber = createNumericField(9);
        datePicker = new JXDatePicker();
        datePicker.setFormats(DateFmt.of("yyyy-MM-dd"));
        datePicker.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        datePicker.getEditor().setFont(new Font("Segoe UI", Font.PLAIN, 13));
        datePicker.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        txtAge = new RoundedTextField();
        // كان يقبل أي نص؛ الحروف تُبتلع بصمت دون أن تفهم الموظفة السبب
        txtAge.setDocument(NumericDocument.integers(3));
        txtAge.setHorizontalAlignment(JTextField.RIGHT);
        datePicker.addActionListener(e -> updateAgeFromDob());
        txtAge.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void update() {
                if (updatingAge) return;
                String text = txtAge.getText().trim();
                if (!text.isEmpty()) { try { int age = Integer.parseInt(text); if (age > 0 && age < 150) { updatingAge = true; java.util.Calendar cal = java.util.Calendar.getInstance(); cal.add(java.util.Calendar.YEAR, -age); datePicker.setDate(cal.getTime()); updatingAge = false; } } catch (NumberFormatException ex) { } }
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { update(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { update(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { update(); }
        });
        txtName.addActionListener(e -> txtPatientNumber.requestFocus());
        txtPatientNumber.addActionListener(e -> txtFather.requestFocus());
        txtFather.addActionListener(e -> txtMother.requestFocus());
        txtMother.addActionListener(e -> txtPhone.requestFocus());
        txtPhone.addActionListener(e -> txtAge.requestFocus());
        txtAge.addActionListener(e -> datePicker.getEditor().requestFocus());
        datePicker.getEditor().addActionListener(e -> btnSave.requestFocus());
        addFormField(fieldsPanel, "\u0627\u0633\u0645 \u0627\u0644\u0623\u0645:", txtMother);
        addFormField(fieldsPanel, "\u0627\u0633\u0645 \u0627\u0644\u0623\u0628:", txtFather);
        addFormField(fieldsPanel, "\u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064a\u0636:", txtName);
        JPanel dobPanel = new JPanel(new GridLayout(1, 2, 10, 0));
        dobPanel.setOpaque(false);
        dobPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JPanel dateWrap = new JPanel(new BorderLayout());
        dateWrap.setOpaque(false);
        dateWrap.add(datePicker, BorderLayout.CENTER);
        dobPanel.add(dateWrap);
        JPanel ageWrap = new JPanel(new BorderLayout());
        ageWrap.setOpaque(false);
        JLabel ageLabel = new JLabel("\u0633\u0646\u0629");
        ageLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        ageLabel.setForeground(Colors.TEXT_HINT);
        ageWrap.add(ageLabel, BorderLayout.WEST);
        ageWrap.add(txtAge, BorderLayout.CENTER);
        dobPanel.add(ageWrap);
        addFormField(fieldsPanel, "\u062a\u0627\u0631\u064a\u062e \u0627\u0644\u0645\u064a\u0644\u0627\u062f / \u0627\u0644\u0639\u0645\u0631:", dobPanel);
        addFormField(fieldsPanel, "\u0627\u0644\u0647\u0627\u062a\u0641:", txtPhone);
        addFormField(fieldsPanel, "رقم المريض:", txtPatientNumber);
        formCard.add(fieldsPanel, BorderLayout.CENTER);
        return formCard;
    }

    private void addFormField(JPanel panel, String labelText, JComponent field) {
        JPanel fieldPanel = new JPanel(new BorderLayout(5, 0));
        fieldPanel.setOpaque(false);
        fieldPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JLabel label = new JLabel(labelText);
        label.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        label.setForeground(Colors.TEXT_HINT);
        fieldPanel.add(label, BorderLayout.NORTH);
        fieldPanel.add(field, BorderLayout.CENTER);
        panel.add(fieldPanel);
    }

    /**
     * حقل رقمي. المرشّح السابق كان يقبل [0-9] فقط، فيرفض الأرقام
     * العربية-الهندية بصمت على لوحة مفاتيح عربية.
     */
    private RoundedTextField createNumericField(int maxLength) {
        RoundedTextField field = new RoundedTextField();
        field.setDocument(NumericDocument.integers(maxLength));
        return field;
    }

    private JPanel createVisitsPanel() {
        RoundedPanel visitsCard = new RoundedPanel();
        visitsCard.setLayout(new BorderLayout());
        visitsCard.setBorder(BorderFactory.createEmptyBorder(20, 25, 20, 25));
        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        titlePanel.setOpaque(false);
        JLabel titleLabel = new JLabel("\u0627\u0644\u0632\u064a\u0627\u0631\u0627\u062a \u0627\u0644\u0633\u0627\u0628\u0642\u0629");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        titleLabel.setForeground(Colors.TEXT_PRIMARY);
        titlePanel.add(titleLabel);
        titlePanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        visitsCard.add(titlePanel, BorderLayout.NORTH);
        String[] cols = {"\u0631\u0642\u0645 \u0627\u0644\u0632\u064a\u0627\u0631\u0629", "\u0627\u0644\u062a\u0627\u0631\u064a\u062e", "\u0627\u0644\u0648\u0642\u062a"};
        visitsTableModel = new DefaultTableModel(cols, 0) { @Override public boolean isCellEditable(int row, int column) { return false; } };
        tableVisits = new JTable(visitsTableModel);
        tableVisits.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        tableVisits.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        tableVisits.setRowHeight(35);
        tableVisits.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        tableVisits.getTableHeader().setBackground(new Color(245, 245, 245));
        tableVisits.setSelectionBackground(Colors.SELECTED_BG);
        // لون النص مع الخلفية الفاتحة: الافتراضي في FlatLaf أبيض فيختفي النص
        tableVisits.setSelectionForeground(Colors.TEXT_PRIMARY);
        tableVisits.setShowVerticalLines(false);
        tableVisits.setGridColor(new Color(240, 240, 240));
        tableVisits.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int vId = getSelectedVisitIdInList();
            if (vId >= 0) loadSelectedVisitDetails(vId); else showEmptyVisitDetails();
        });
        JScrollPane scrollVisits = new JScrollPane(tableVisits);
        scrollVisits.setBorder(BorderFactory.createEmptyBorder());
        scrollVisits.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        scrollVisits.getViewport().setBackground(Color.WHITE);
        JPanel body = new JPanel(new BorderLayout(10, 0));
        body.setOpaque(false);
        body.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        body.add(scrollVisits, BorderLayout.CENTER);
        body.add(createVisitDetailsSide(), BorderLayout.WEST);
        visitsCard.add(body, BorderLayout.CENTER);
        return visitsCard;
    }

    private JPanel createVisitDetailsSide() {
        pvDetailsLayout = new CardLayout();
        pvDetailsCards = new JPanel(pvDetailsLayout);
        pvDetailsCards.setOpaque(false);
        pvDetailsCards.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        pvDetailsCards.setPreferredSize(new Dimension(340, 0));
        JPanel empty = new JPanel(new GridBagLayout());
        empty.setOpaque(false);
        JLabel hint = new JLabel("\u0627\u062e\u062a\u0631 \u0632\u064a\u0627\u0631\u0629 \u0644\u0639\u0631\u0636 \u0635\u0648\u0631\u0647\u0627 \u0648\u062a\u0642\u0631\u064a\u0631\u0647\u0627");
        hint.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        hint.setForeground(Colors.TEXT_SECONDARY);
        empty.add(hint);
        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JLabel imagesTitle = new JLabel("\u0635\u0648\u0631 \u0627\u0644\u0632\u064a\u0627\u0631\u0629");
        imagesTitle.setFont(new Font("Segoe UI", Font.BOLD, 13));
        imagesTitle.setForeground(Colors.TEXT_PRIMARY);
        imagesTitle.setAlignmentX(RIGHT_ALIGNMENT);
        stack.add(imagesTitle);
        stack.add(Box.createVerticalStrut(6));
        String[] imgCols = {"\u0627\u0644\u0635\u0648\u0631\u0629"};
        pvImagesModel = new DefaultTableModel(imgCols, 0) { @Override public boolean isCellEditable(int r, int c) { return false; } };
        JTable imgTable = new JTable(pvImagesModel);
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
        imgTable.getColumnModel().getColumn(0).setPreferredWidth(130);
        JScrollPane imgScroll = new JScrollPane(imgTable);
        imgScroll.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        imgScroll.setPreferredSize(new Dimension(0, 120));
        imgScroll.setAlignmentX(RIGHT_ALIGNMENT);
        imgScroll.getViewport().setBackground(Color.WHITE);
        stack.add(imgScroll);
        pvTotals = new JLabel(" ");
        pvTotals.setFont(new Font("Segoe UI", Font.BOLD, 12));
        pvTotals.setForeground(Colors.TEXT_PRIMARY);
        pvTotals.setBorder(BorderFactory.createEmptyBorder(5, 2, 8, 2));
        pvTotals.setAlignmentX(RIGHT_ALIGNMENT);
        stack.add(pvTotals);
        pvReportType = new JLabel(" ");
        pvReportType.setFont(new Font("Segoe UI", Font.BOLD, 12));
        pvReportType.setForeground(Colors.PRIMARY);
        pvReportType.setBorder(BorderFactory.createEmptyBorder(0, 2, 4, 2));
        pvReportType.setAlignmentX(RIGHT_ALIGNMENT);
        stack.add(pvReportType);
        pvReportArea = new JTextArea();
        pvReportArea.setEditable(false);
        pvReportArea.setLineWrap(true);
        pvReportArea.setWrapStyleWord(true);
        pvReportArea.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        pvReportArea.setForeground(Colors.TEXT_PRIMARY);
        pvReportArea.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        pvReportArea.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        JScrollPane repScroll = new JScrollPane(pvReportArea);
        repScroll.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        repScroll.setPreferredSize(new Dimension(0, 110));
        repScroll.setAlignmentX(RIGHT_ALIGNMENT);
        repScroll.getViewport().setBackground(Color.WHITE);
        stack.add(repScroll);
        stack.add(Box.createVerticalStrut(8));
        JPanel actions = new JPanel(new GridLayout(1, 3, 6, 0));
        actions.setOpaque(false);
        actions.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        actions.setAlignmentX(RIGHT_ALIGNMENT);
        actions.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        RoundedButton bImgs = new RoundedButton("\u0641\u062a\u062d \u0627\u0644\u0635\u0648\u0631", Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        RoundedButton bRep = new RoundedButton("\u0627\u0644\u062a\u0642\u0631\u064a\u0631", Colors.PURPLE, new Color(123, 31, 162), Color.WHITE);
        RoundedButton bRec = new RoundedButton("\u0625\u064a\u0635\u0627\u0644", Colors.SUCCESS, new Color(56, 142, 60), Color.WHITE);
        bImgs.addActionListener(e -> openImagesForSelectedVisit());
        bRep.addActionListener(e -> openReportForSelectedVisit());
        bRec.addActionListener(e -> openReceiptForSelectedVisit());
        actions.add(bImgs);
        actions.add(bRep);
        actions.add(bRec);
        stack.add(actions);
        stack.add(Box.createVerticalGlue());
        pvDetailsCards.add(empty, "empty");
        pvDetailsCards.add(stack, "details");
        pvDetailsLayout.show(pvDetailsCards, "empty");
        return pvDetailsCards;
    }

    private JPanel createButtonsPanel() {
        JPanel buttonsPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        buttonsPanel.setOpaque(false);
        buttonsPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        btnNew = new RoundedButton("\u062c\u062f\u064a\u062f", Colors.SUCCESS, new Color(56, 142, 60), Color.WHITE);
        btnSave = new RoundedButton("\u062d\u0641\u0638 \u0632\u064a\u0627\u0631\u0629 \u062c\u062f\u064a\u062f\u0629", Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        btnUpdate = new RoundedButton("\u062a\u0639\u062f\u064a\u0644 \u0627\u0644\u0645\u0631\u064a\u0636", Colors.WARNING, new Color(245, 124, 0), Color.WHITE);
        btnDelete = new RoundedButton("\u062d\u0630\u0641 \u0627\u0644\u0645\u0631\u064a\u0636", Colors.ERROR, new Color(211, 47, 47), Color.WHITE);
        buttonsPanel.add(btnNew);
        buttonsPanel.add(btnSave);
        buttonsPanel.add(btnUpdate);
        buttonsPanel.add(btnDelete);
        return buttonsPanel;
    }

    private JPanel createRightPanel() {
        JPanel rightPanel = new JPanel(new BorderLayout(0, 10));
        rightPanel.setPreferredSize(new Dimension(280, 0));
        rightPanel.setOpaque(false);
        rightPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setOpaque(false);
        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        titlePanel.setOpaque(false);
        JLabel titleLabel = new JLabel("\u0627\u0644\u0645\u0631\u0636\u0649");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
        titleLabel.setForeground(Colors.TEXT_PRIMARY);
        lblPatientCount = new JLabel("(0)");
        lblPatientCount.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        lblPatientCount.setForeground(Colors.TEXT_SECONDARY);
        titlePanel.add(titleLabel);
        titlePanel.add(lblPatientCount);
        headerPanel.add(titlePanel, BorderLayout.CENTER);
        JPanel searchContainer = new JPanel(new BorderLayout(5, 0));
        searchContainer.setOpaque(false);
        searchContainer.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        searchField = new RoundedSearchField();
        searchField.setPreferredSize(new Dimension(0, 40));
        searchField.putClientProperty("JTextField.placeholderText", "\u0627\u0628\u062d\u062b \u0639\u0646 \u0645\u0631\u064a\u0636...");
        searchTimer = new javax.swing.Timer(200, e -> performSearch());
        searchTimer.setRepeats(false);
        searchField.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent e) { searchTimer.restart(); }
        });
        searchContainer.add(searchField, BorderLayout.CENTER);
        JPanel togglePanel = new JPanel(new GridLayout(1, 2, 8, 0));
        togglePanel.setOpaque(false);
        togglePanel.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        btnAllPatients = new ToggleButton("\u0627\u0644\u0643\u0644");
        btnTodayPatients = new ToggleButton("\u0627\u0644\u064a\u0648\u0645");
        toggleGroup = new ButtonGroup();
        toggleGroup.add(btnTodayPatients);
        toggleGroup.add(btnAllPatients);
        btnAllPatients.setSelected(true);
        btnAllPatients.addActionListener(e -> performSearch());
        btnTodayPatients.addActionListener(e -> performSearch());
        togglePanel.add(btnAllPatients);
        togglePanel.add(btnTodayPatients);
        patientsModel = new DefaultListModel<>();
        filteredPatientsModel = new DefaultListModel<>();
        listPatients = new JList<>(filteredPatientsModel);
        listPatients.setCellRenderer(new PatientCardRenderer());
        // ثلاثة أسطر الآن (الاسم، الأب، العمر بالسنوات والأشهر والأيام)
        listPatients.setFixedCellHeight(92);
        // عرض ثابت صغير: بدونه يرسم Swing كل البطاقات ليحسب عرض القائمة مع كل
        // تحديث. والقائمة تتمدد لعرض اللوحة لأن عرضها المفضّل أصغر منها.
        listPatients.setFixedCellWidth(1);
        listPatients.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        listPatients.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        listPatients.setBackground(Colors.BG_MAIN);
        JScrollPane scrollList = new JScrollPane(listPatients);
        scrollList.setBorder(BorderFactory.createEmptyBorder());
        scrollList.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        scrollList.getViewport().setBackground(Colors.BG_MAIN);
        scrollList.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollList.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollList.getVerticalScrollBar().setUnitIncrement(16);
        JPanel contentPanel = new JPanel(new BorderLayout(0, 8));
        contentPanel.setOpaque(false);
        contentPanel.add(headerPanel, BorderLayout.NORTH);
        JPanel searchSegmentPanel = new JPanel(new BorderLayout(0, 8));
        searchSegmentPanel.setOpaque(false);
        searchSegmentPanel.add(searchContainer, BorderLayout.NORTH);
        searchSegmentPanel.add(togglePanel, BorderLayout.CENTER);
        contentPanel.add(searchSegmentPanel, BorderLayout.CENTER);
        rightPanel.add(contentPanel, BorderLayout.NORTH);
        rightPanel.add(scrollList, BorderLayout.CENTER);
        return rightPanel;
    }

    private void performSearch() {
        loadPatientsFromServer();
    }

    private void setupActions() {
        btnNew.addActionListener(e -> clearForm());
        btnSave.addActionListener(e -> savePatientAndVisit());
        btnUpdate.addActionListener(e -> updatePatient());
        btnDelete.addActionListener(e -> deletePatient());
        listPatients.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                Patient selected = listPatients.getSelectedValue();
                if (selected != null) loadPatientDetails(selected.getId());
            }
        });
    }

    private boolean validateForm() {
        if (txtName.getText().trim().isEmpty()) {
            ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062c\u0627\u0621 \u0625\u062f\u062e\u0627\u0644 \u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064a\u0636");
            txtName.requestFocus(); return false;
        }
        if (!validateBirthDate()) return false;
        return true;
    }

    /**
     * يتحقق من صلاحية تاريخ الميلاد المكتوب.
     *
     * JXDatePicker لا يُبلّغ عن نص غير صالح: إن كان الحقل فارغاً تُرجع getDate()
     * قيمة null فيُحفظ المريض بلا تاريخ، وإن كان فيه تاريخ سابق تُرجعه كما هو —
     * فالموظفة ترى «حروف» في الحقل بينما يُحفظ التاريخ القديم بصمت.
     * هنا نقارن نصّ الحقل بالتاريخ المُلتزَم فعلاً ونكشف الفرق.
     */
    private boolean validateBirthDate() {
        String typed = datePicker.getEditor().getText();
        typed = typed == null ? "" : typed.trim();
        if (typed.isEmpty()) return true;                 // بلا تاريخ ميلاد: مسموح

        java.util.Date committed = datePicker.getDate();
        String asCommitted = committed == null ? "" : DateFmt.of("yyyy-MM-dd").format(committed);
        if (!typed.equals(asCommitted)) {
            ModernDialog.showWarning(getParentFrame(),
                "تاريخ الميلاد غير صالح."
                + "\nالصيغة المطلوبة: yyyy-MM-dd مثل 1990-01-15");
            datePicker.getEditor().requestFocus();
            return false;
        }
        if (committed != null && committed.after(new java.util.Date())) {
            ModernDialog.showWarning(getParentFrame(),
                "تاريخ الميلاد في المستقبل.");
            datePicker.getEditor().requestFocus();
            return false;
        }
        return true;
    }


    /**
     * يسأل السيرفر أولاً هل رقم المريض المكتوب مستخدَم، ثم ينفّذ الحفظ.
     *
     * الفحص غير متزامن لأن العميل لا يرى قاعدة البيانات — ولا يجوز حجز خيط
     * الواجهة بانتظار الشبكة، فيتجمّد التطبيق إن تأخّر الرد.
     *
     * عند فشل الفحص نمضي في الحفظ: الفهرس الفريد في القاعدة يرفض التكرار
     * على أي حال، فلا ُنعطّل العيادة لأجل خلل عابر في الاتصال.
     */
    @SuppressWarnings("unchecked")
    private void checkNumberFree(Runnable onFree) {
        final String number = txtPatientNumber.getText().trim();
        if (number.isEmpty()) { onFree.run(); return; }
        final int excludeId = currentPatient != null ? currentPatient.getId() : 0;
        final java.util.function.BiConsumer<String, String>[] holder = new java.util.function.BiConsumer[]{null};
        java.util.function.BiConsumer<String, String> handler = (cmd, data) -> {
            if (!MessageProtocol.CMD_FIND_BY_NUMBER.equals(cmd) && !MessageProtocol.CMD_ERROR.equals(cmd)) return;
            SwingUtilities.invokeLater(() -> {
                try {
                    Patient owner = null;
                    if (MessageProtocol.CMD_FIND_BY_NUMBER.equals(cmd) && data != null && !"null".equals(data)) {
                        owner = ClientManager.parsePatient(data);
                    }
                    if (owner != null) {
                        ModernDialog.showWarning(getParentFrame(),
                            "رقم المريض " + number + " مستخدَم للمريض:"
                            + "\n" + owner.getPatientName()
                            + "\n\nاختر رقماً غيره.");
                        txtPatientNumber.requestFocus();
                        txtPatientNumber.selectAll();
                    } else {
                        onFree.run();
                    }
                } finally {
                    if (holder[0] != null) clientManager.removeResponseHandler(holder[0]);
                }
            });
        };
        holder[0] = handler;
        clientManager.addResponseHandler(handler);
        clientManager.findByPatientNumber(number, excludeId);
    }

    private void savePatientAndVisit() {
        if (!clientManager.isConnected()) { ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062c\u0627\u0621 \u0627\u0644\u0627\u062a\u0635\u0627\u0644 \u0628\u0627\u0644\u0633\u064a\u0631\u0641\u0631 \u0623\u0648\u0644\u0627\u064b"); return; }
        if (!validateForm()) return;
        checkNumberFree(this::doSavePatientAndVisit);
    }

    private void doSavePatientAndVisit() {
        Patient patient = getPatientFromForm();
        if (currentPatient == null) {
            String name = txtName.getText().trim();
            String father = txtFather.getText().trim();
            String mother = txtMother.getText().trim();
            final Patient toSave = patient;
            final java.util.function.BiConsumer<String, String>[] holder = new java.util.function.BiConsumer[]{null};
            java.util.function.BiConsumer<String, String> dupHandler = (cmd, data) -> {
                if (!MessageProtocol.CMD_FIND_DUPLICATE.equals(cmd) && !MessageProtocol.CMD_ERROR.equals(cmd)) return;
                SwingUtilities.invokeLater(() -> {
                    try {
                        if (MessageProtocol.CMD_FIND_DUPLICATE.equals(cmd) && data != null && !"null".equals(data)) {
                            Patient existing = ClientManager.parsePatient(data);
                            if (existing != null) {
                                int choice = JOptionPane.showOptionDialog(getParentFrame(),
                                    "\u064a\u0648\u062c\u062f \u0645\u0631\u064a\u0636 \u0645\u0633\u062c\u0644 \u0628\u0646\u0641\u0633 \u0627\u0644\u0627\u0633\u0645:\n" +
                                    existing.getPatientName() + " " + (existing.getFatherName() != null ? existing.getFatherName() : "") + "\n" +
                                    "\u0645\u0631\u062c\u0639: " + existing.getId(),
                                    "\u062a\u063a\u0631\u064a\u062f \u0645\u0643\u0631\u0631",
                                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null,
                                    new Object[]{"\u062d\u0641\u0638 \u0639\u0644\u0649 \u0627\u0644\u0645\u0648\u062c\u0648\u062F", "\u0625\u0636\u0627\u0641\u0629 \u062c\u062f\u064a\u062f"}, null);
                                if (choice == 1 || choice < 0) {
                                    clientManager.addPatient(toSave);
                                } else {
                                    currentPatient = existing;
                                    populateForm(existing);
                                }
                            } else {
                                clientManager.addPatient(toSave);
                            }
                        } else {
                            clientManager.addPatient(toSave);
                        }
                    } finally {
                        if (holder[0] != null) clientManager.removeResponseHandler(holder[0]);
                    }
                });
            };
            holder[0] = dupHandler;
            clientManager.addResponseHandler(dupHandler);
            clientManager.findDuplicate(name, father, mother);
        } else {
            Visit visit = new Visit();
            visit.setPatientId(currentPatient.getId());
            clientManager.addVisit(visit);
        }
    }

    private void updatePatient() {
        if (currentPatient == null) { ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062c\u0627\u0621 \u0627\u062e\u062a\u064a\u0627\u0631 \u0645\u0631\u064a\u0636 \u0623\u0648\u0644\u0627\u064b"); return; }
        if (!clientManager.isConnected()) { ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062c\u0627\u0621 \u0627\u0644\u0627\u062a\u0635\u0627\u0644 \u0628\u0627\u0644\u0633\u064a\u0631\u0641\u0631 \u0623\u0648\u0644\u0627\u064b"); return; }
        if (!validateForm()) return;
        checkNumberFree(() -> {
            Patient toUpdate = getPatientFromForm();
            toUpdate.setId(currentPatient.getId());
            clientManager.updatePatient(toUpdate);
        });
    }

    private void deletePatient() {
        if (currentPatient == null) { ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062c\u0627\u0621 \u0627\u062e\u062a\u064a\u0627\u0631 \u0645\u0631\u064a\u0636 \u0623\u0648\u0644\u0627\u064b"); return; }
        if (!clientManager.isConnected()) { ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062c\u0627\u0621 \u0627\u0644\u0627\u062a\u0635\u0627\u0644 \u0628\u0627\u0644\u0633\u064a\u0631\u0641\u0631 \u0623\u0648\u0644\u0627\u064b"); return; }
        boolean confirmed = ModernDialog.showConfirm(getParentFrame(), "\u0647\u0644 \u0623\u0646\u062a \u0645\u062a\u0623\u0643\u062f \u0645\u0646 \u062d\u0630\u0641 \u0627\u0644\u0645\u0631\u064a\u0636: " + currentPatient.getPatientName() + "?");
        if (confirmed) clientManager.deletePatient(currentPatient.getId());
    }

    /**
     * يعيد تحميل قائمة المرضى مع الحفاظ على بحث المستخدم الجاري.
     *
     * كان يطلب القائمة الكاملة دائماً، فكل إشعار تغيّر بيانات — بما فيه تعديل يجريه
     * موظف آخر على جهاز آخر — يمسح نتيجة البحث التي أمام المستخدم لحظتها.
     */
    public void loadPatientsFromServer() {
        if (!clientManager.isConnected()) return;
        String searchText = searchField != null ? searchField.getText().trim() : "";
        if (!searchText.isEmpty()) {
            clientManager.searchPatients(searchText);
            return;
        }
        if (btnTodayPatients != null && btnTodayPatients.isSelected()) clientManager.requestTodayPatients();
        else clientManager.requestAllPatients();
    }

    /**
     * يعرض القائمة دفعة واحدة: الإضافة عنصراً عنصراً إلى نموذج القائمة المعروض
     * كانت تطلق حدث تحديث وإعادة رسم لكل مريض — 3000 حدث، قيس بـ 3 ثوانٍ تجمّد
     * على ويندوز 7 (معالج واحد، 2GB).
     */
    private void updatePatientList(List<Patient> patients) {
        patientsModel.clear();
        DefaultListModel<Patient> shown = new DefaultListModel<>();
        for (Patient p : patients) { patientsModel.addElement(p); shown.addElement(p); }
        filteredPatientsModel = shown;
        listPatients.setModel(shown);
        lblPatientCount.setText("(" + patients.size() + ")");
    }

    private void updateVisitsTable(List<Visit> visits) {
        visitsTableModel.setRowCount(0);
        java.text.SimpleDateFormat dateFmt = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
        java.text.SimpleDateFormat timeFmt = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT);
        for (Visit v : visits) {
            String date = "", time = "";
            if (v.getCreatedAt() != null) { date = dateFmt.format(v.getCreatedAt()); time = timeFmt.format(v.getCreatedAt()); }
            else { date = v.getVisitDate() != null ? v.getVisitDate() : ""; time = v.getVisitTime() != null ? v.getVisitTime() : ""; }
            visitsTableModel.addRow(new Object[]{v.getId(), date, time});
        }
        if (pendingAutoSelectVisitId > 0) {
            for (int i = 0; i < visitsTableModel.getRowCount(); i++) {
                if (visitsTableModel.getValueAt(i, 0).equals(pendingAutoSelectVisitId)) {
                    tableVisits.setRowSelectionInterval(i, i);
                    tableVisits.scrollRectToVisible(tableVisits.getCellRect(i, 0, true));
                    break;
                }
            }
            pendingAutoSelectVisitId = -1;
        }
    }

    private void loadPatientDetails(int patientId) {
        if (clientManager.isConnected()) {
            awaitingPatientId = patientId;
            clientManager.getPatientById(patientId);
            clientManager.getVisitsByPatient(patientId);
        }
    }

    private void loadVisits(int patientId) {
        if (clientManager.isConnected()) clientManager.getVisitsByPatient(patientId);
    }

    private int getSelectedVisitIdInList() {
        int row = tableVisits.getSelectedRow();
        if (row < 0) return -1;
        return (int) visitsTableModel.getValueAt(row, 0);
    }

    private void loadSelectedVisitDetails(int visitId) {
        pvDetailsVisitId = visitId;
        pvPendingVisit = null;
        pvPendingImages = null;
        if (clientManager.isConnected()) {
            clientManager.getVisitById(visitId);
            clientManager.getXraysByVisit(visitId);
        }
    }

    private void tryRenderDetails() {
        if (pvPendingVisit == null || pvPendingImages == null) return;
        Visit v = pvPendingVisit;
        List<XrayImage> imgs = pvPendingImages;
        pvPendingVisit = null;
        pvPendingImages = null;
        renderVisitDetails(v, imgs);
    }

    private void renderVisitDetails(Visit v, List<XrayImage> imgs) {
        pvSelectedVisit = v;
        pvCachedXrays = imgs != null ? imgs : new java.util.ArrayList<>();
        pvImagesModel.setRowCount(0);
        if (imgs != null) {
            for (XrayImage img : imgs) {
                pvImagesModel.addRow(new Object[]{img.getImageName() != null ? img.getImageName() : ""});
            }
        }
        pvTotals.setText(" ");
        String type = v.getReportType(), content = v.getReportContent();
        if (type != null && !type.trim().isEmpty()) {
            pvReportType.setText("\u0627\u0644\u062a\u0642\u0631\u064a\u0631: " + type);
            pvReportArea.setText(content != null && !content.trim().isEmpty() ? ReportMarkup.plainText(content) : "(\u0644\u0645 \u064a\u064f\u0643\u062a\u0628 \u0646\u0635 \u0627\u0644\u062a\u0642\u0631\u064a\u0631 \u0628\u0639\u062f)");
        } else {
            pvReportType.setText("\u0644\u0627 \u064a\u0648\u062c\u062f \u062a\u0642\u0631\u064a\u0631 \u0644\u0647\u0630\u0647 \u0627\u0644\u0632\u064a\u0627\u0631\u0629");
            pvReportArea.setText("");
        }
        pvReportArea.setCaretPosition(0);
        pvDetailsLayout.show(pvDetailsCards, "details");
    }

    private void showEmptyVisitDetails() {
        pvDetailsVisitId = -1;
        pvDetailsLayout.show(pvDetailsCards, "empty");
    }

    private void openImagesForSelectedVisit() {
        int vId = getSelectedVisitIdInList();
        if (vId < 0 || currentPatient == null) return;
        new PatientImagesDialog(getParentFrame(), currentPatient, vId).setVisible(true);
        loadSelectedVisitDetails(vId);
    }

    private void openReportForSelectedVisit() {
        int vId = getSelectedVisitIdInList();
        if (vId < 0 || currentPatient == null) return;
        String type = pvSelectedVisit != null ? pvSelectedVisit.getReportType() : null;
        if (type == null || type.trim().isEmpty()) {
            String[] options = {"\u062a\u0642\u0631\u064a\u0631 \u0637\u0628\u064a\u0639\u064a", "\u062a\u0642\u0631\u064a\u0631 \u0645\u0631\u0636\u064a"};
            int choice = JOptionPane.showOptionDialog(this, "\u0627\u062e\u062a\u0631 \u0646\u0648\u0639 \u0627\u0644\u062a\u0642\u0631\u064a\u0631:", "\u0646\u0648\u0639 \u0627\u0644\u062a\u0642\u0631\u064a\u0631", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
            if (choice < 0) return;
            type = options[choice];
        }
        final String reportType = type;
        new com.client.xray.clinic.views.dialogs.MedicalReportDialog(getParentFrame(), currentPatient, vId, reportType).setVisible(true);
        loadSelectedVisitDetails(vId);
    }

    private void openReceiptForSelectedVisit() {
        int vId = getSelectedVisitIdInList();
        if (vId < 0 || currentPatient == null) return;
        PaymentReceiptDialog.open(getParentFrame(), currentPatient, vId, pvCachedXrays);
    }

private Patient getPatientFromForm() {
        Patient patient = new Patient();
        patient.setPatientName(txtName.getText().trim());
        patient.setFatherName(txtFather.getText().trim());
        patient.setMotherName(txtMother.getText().trim());
        if (datePicker.getDate() != null) patient.setBirthDate(new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(datePicker.getDate()));
        patient.setPhone(txtPhone.getText().trim());
        patient.setPatientNumber(txtPatientNumber.getText().trim());
        if (currentPatient != null) {
            patient.setBloodType(currentPatient.getBloodType());
            patient.setNationalId(currentPatient.getNationalId());
            patient.setAddress(currentPatient.getAddress());
            patient.setCreatedAt(currentPatient.getCreatedAt());
        }
        return patient;
    }

    private void populateForm(Patient patient) {
        txtName.setText(patient.getPatientName() != null ? patient.getPatientName() : "");
        txtFather.setText(patient.getFatherName() != null ? patient.getFatherName() : "");
        txtMother.setText(patient.getMotherName() != null ? patient.getMotherName() : "");
        if (patient.getBirthDate() != null) {
            try { java.util.Date date = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).parse(patient.getBirthDate()); datePicker.setDate(date); updateAgeFromDob(); }
            catch (Exception e) { datePicker.setDate(null); txtAge.setText(""); }
        } else { datePicker.setDate(null); txtAge.setText(""); }
        txtPhone.setText(patient.getPhone() != null ? patient.getPhone() : "");
        txtPatientNumber.setText(patient.getPatientNumber() != null ? patient.getPatientNumber() : "");
    }

public void clearForm() {
        currentPatient = null;
        txtName.setText(""); txtFather.setText(""); txtMother.setText("");
        datePicker.setDate(null); txtAge.setText(""); txtPhone.setText("");
        txtPatientNumber.setText("");
        visitsTableModel.setRowCount(0); listPatients.clearSelection();
        showEmptyVisitDetails();
    }

    private JFrame getParentFrame() { return (JFrame) SwingUtilities.getWindowAncestor(this); }

    private void updateAgeFromDob() {
        if (updatingAge) return;
        updatingAge = true;
        if (datePicker.getDate() != null) {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTime(datePicker.getDate());
            int birthYear = cal.get(java.util.Calendar.YEAR);
            int birthMonth = cal.get(java.util.Calendar.MONTH);
            int birthDay = cal.get(java.util.Calendar.DAY_OF_MONTH);
            java.util.Calendar now = java.util.Calendar.getInstance();
            int age = now.get(java.util.Calendar.YEAR) - birthYear;
            if (now.get(java.util.Calendar.MONTH) < birthMonth || (now.get(java.util.Calendar.MONTH) == birthMonth && now.get(java.util.Calendar.DAY_OF_MONTH) < birthDay)) age--;
            txtAge.setText(String.valueOf(age));
        } else txtAge.setText("");
        updatingAge = false;
    }

    class ToggleButton extends JToggleButton {
        private int radius = 20;
        private Color selectedBg = Color.WHITE;
        private Color selectedText = Color.WHITE;
        private Color unselectedBg = new Color(245, 245, 245);
        private Color unselectedText = new Color(117, 117, 117);
        private Color borderColor = new Color(224, 224, 224);

        public ToggleButton(String text) {
            super(text); setOpaque(false); setContentAreaFilled(false); setBorderPainted(false);
            setFocusPainted(false); setFont(new Font("Segoe UI", Font.BOLD, 12));
            setCursor(new Cursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
            setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            setForeground(unselectedText);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (isSelected()) {
                g2.setColor(selectedBg); g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
                setForeground(selectedText);
            } else {
                g2.setColor(unselectedBg); g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
                g2.setColor(borderColor); g2.setStroke(new BasicStroke(1.5f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
                setForeground(unselectedText);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
