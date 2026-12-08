package com.server.xray.clinic.views.panels;

import com.server.xray.clinic.database.dao.PatientDAO;
import com.server.xray.clinic.database.dao.VisitDAO;
import com.server.xray.clinic.models.Patient;
import com.server.xray.clinic.models.Visit;
import com.server.xray.clinic.network.ServerManager;
import com.server.xray.clinic.utils.Colors;
import com.server.xray.clinic.utils.NumericDocument;
import com.server.xray.clinic.utils.DateFmt;
import com.server.xray.clinic.utils.Logger;
import com.server.xray.clinic.utils.ReportMarkup;
import com.server.xray.clinic.views.components.*;
import com.server.xray.clinic.views.dialogs.ModernDialog;
import com.server.xray.clinic.views.dialogs.PatientImagesDialog;
import org.jdesktop.swingx.JXDatePicker;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.sql.SQLException;
import java.util.List;

public class PatientInfoPanel extends JPanel {
    
    private Logger logger = Logger.getInstance();
    private PatientDAO patientDAO;
    private VisitDAO visitDAO;
    
    private JTextField txtName, txtFather, txtMother, txtPhone, txtAge;
    private JTextField txtPatientNumber;
    private JXDatePicker datePicker;
    private RoundedButton btnNew, btnSave, btnUpdate, btnDelete;
    
    private DefaultListModel<Patient> todayPatientsModel;
    private DefaultListModel<Patient> filteredPatientsModel;
    private JList<Patient> listTodayPatients;
    private RoundedSearchField searchField;
    private JLabel lblPatientCount;
    
    private JToggleButton btnAllPatients;
    private JToggleButton btnTodayPatients;
    private ButtonGroup toggleGroup;
    
    private javax.swing.Timer searchTimer;
    
    private DefaultTableModel visitsTableModel;
    private JTable tableVisits;

    private JPanel pvDetailsCards;
    private CardLayout pvDetailsLayout;
    private DefaultTableModel pvImagesModel;
    private JLabel pvTotals;
    private JLabel pvReportType;
    private JTextArea pvReportArea;
    private Visit pvSelectedVisit;
    private int pvDetailsSeq = 0;
    private int pendingAutoSelectVisitId = -1;
    
    private Patient currentPatient = null;
    
    private boolean updatingAge = false;
    
    public PatientInfoPanel() {
        patientDAO = ServerManager.getPatientDAO();
        visitDAO = ServerManager.getVisitDAO();
        
        logger.info("تم تحميل لوحة المرضى");
        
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
        refreshPatientList();
    }
    
    private JPanel createFormPanel() {
        RoundedPanel formCard = new RoundedPanel();
        formCard.setLayout(new BorderLayout());
        formCard.setBorder(BorderFactory.createEmptyBorder(20, 25, 20, 25));
        
        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        titlePanel.setOpaque(false);
        JLabel titleLabel = new JLabel("\u0627\u0644\u0645\u0639\u0644\u0648\u0645\u0627\u062A \u0627\u0644\u0634\u062E\u0635\u064A\u0629 \u0644\u0644\u0645\u0631\u064A\u0636");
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
                if (!text.isEmpty()) {
                    try {
                        int age = Integer.parseInt(text);
                        if (age > 0 && age < 150) {
                            updatingAge = true;
                            java.util.Calendar cal = java.util.Calendar.getInstance();
                            cal.add(java.util.Calendar.YEAR, -age);
                            datePicker.setDate(cal.getTime());
                            updatingAge = false;
                        }
                    } catch (NumberFormatException ex) { }
                }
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
        addFormField(fieldsPanel, "\u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064A\u0636:", txtName);
        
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
        addFormField(fieldsPanel, "\u062A\u0627\u0631\u064A\u062E \u0627\u0644\u0645\u064A\u0644\u0627\u062F / \u0627\u0644\u0639\u0645\u0631:", dobPanel);
        
        addFormField(fieldsPanel, "\u0627\u0644\u0647\u0627\u062A\u0641:", txtPhone);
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
        JLabel titleLabel = new JLabel("\u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A \u0627\u0644\u0633\u0627\u0628\u0642\u0629");
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        titleLabel.setForeground(Colors.TEXT_PRIMARY);
        titlePanel.add(titleLabel);
        titlePanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        visitsCard.add(titlePanel, BorderLayout.NORTH);
        
        String[] cols = {"\u0631\u0642\u0645 \u0627\u0644\u0632\u064A\u0627\u0631\u0629", "\u0627\u0644\u062A\u0627\u0631\u064A\u062E", "\u0627\u0644\u0648\u0642\u062A"};
        visitsTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
        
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
            if (vId >= 0) loadSelectedVisitDetails(vId);
            else showEmptyVisitDetails();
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
    
    private JPanel createButtonsPanel() {
        JPanel buttonsPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        buttonsPanel.setOpaque(false);
        buttonsPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        
        btnNew = new RoundedButton("\u062C\u062F\u064A\u062F", Colors.SUCCESS, new Color(56, 142, 60), Color.WHITE);
        btnSave = new RoundedButton("\u062D\u0641\u0638 \u0632\u064A\u0627\u0631\u0629 \u062C\u062F\u064A\u062F\u0629", Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        btnUpdate = new RoundedButton("\u062A\u0639\u062F\u064A\u0644 \u0627\u0644\u0645\u0631\u064A\u0636", Colors.WARNING, new Color(245, 124, 0), Color.WHITE);
        btnDelete = new RoundedButton("\u062D\u0630\u0641 \u0627\u0644\u0645\u0631\u064A\u0636", Colors.ERROR, new Color(211, 47, 47), Color.WHITE);
        
        buttonsPanel.add(btnNew);
        buttonsPanel.add(btnSave);
        buttonsPanel.add(btnUpdate);
        buttonsPanel.add(btnDelete);
        return buttonsPanel;
    }
    
    class ToggleButton extends JToggleButton {
        private int radius = 20;
        private Color selectedBg = new Color(63, 81, 181);
        private Color selectedText = Color.WHITE;
        private Color unselectedBg = new Color(245, 245, 245);
        private Color unselectedText = new Color(117, 117, 117);
        private Color borderColor = new Color(224, 224, 224);

        public ToggleButton(String text) {
            super(text);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFont(new Font("Segoe UI", Font.BOLD, 12));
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
                g2.setColor(selectedBg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
                setForeground(selectedText);
            } else {
                g2.setColor(unselectedBg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
                g2.setColor(borderColor);
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
                setForeground(unselectedText);
            }
            g2.dispose();
            super.paintComponent(g);
        }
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
        searchField.putClientProperty("JTextField.placeholderText", "\u0627\u0628\u062D\u062B \u0639\u0646 \u0645\u0631\u064A\u0636...");
        searchTimer = new javax.swing.Timer(200, e -> performSearch());
        searchTimer.setRepeats(false);
        searchField.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyReleased(java.awt.event.KeyEvent e) { searchTimer.restart(); }
        });
        searchContainer.add(searchField, BorderLayout.CENTER);
        
        JPanel togglePanel = new JPanel(new GridLayout(1, 2, 8, 0));
        togglePanel.setOpaque(false);
        togglePanel.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        btnAllPatients = new ToggleButton("\u0627\u0644\u0643\u0644");
        btnTodayPatients = new ToggleButton("\u0627\u0644\u064A\u0648\u0645");
        toggleGroup = new ButtonGroup();
        toggleGroup.add(btnTodayPatients);
        toggleGroup.add(btnAllPatients);
        btnAllPatients.setSelected(true);
        btnAllPatients.addActionListener(e -> refreshPatientList());
        btnTodayPatients.addActionListener(e -> refreshPatientList());
        togglePanel.add(btnAllPatients);
        togglePanel.add(btnTodayPatients);
        
        todayPatientsModel = new DefaultListModel<>();
        filteredPatientsModel = new DefaultListModel<>();
        listTodayPatients = new JList<>(filteredPatientsModel);
        listTodayPatients.setCellRenderer(new PatientCardRenderer());
        // ثلاثة أسطر الآن (الاسم، الأب، العمر بالسنوات والأشهر والأيام)
        listTodayPatients.setFixedCellHeight(92);
        // عرض ثابت صغير: بدونه يرسم Swing كل البطاقات (3000) ليحسب عرض القائمة
        // مع كل تحديث. والقائمة تتمدد لعرض اللوحة لأن عرضها المفضّل أصغر منها.
        listTodayPatients.setFixedCellWidth(1);
        listTodayPatients.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        listTodayPatients.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        listTodayPatients.setBackground(Colors.BG_MAIN);
        
        JScrollPane scrollList = new JScrollPane(listTodayPatients);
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
    
    /**
     * يصفّي القائمة ويعرض النتيجة دفعة واحدة.
     *
     * كانت النتائج تُضاف إلى نموذج القائمة المعروض عنصراً عنصراً، وكل إضافة تطلق
     * حدث تحديث وطلب إعادة رسم مستقلاً — 3000 حدث لكل حرف. على ويندوز 7 (معالج
     * واحد، 2GB) قيس ذلك بـ 3 ثوانٍ تجمّد عند تحميل القائمة و110–220ms لكل حرف.
     * الآن: نموذج جديد يُبنى خارج القائمة ثم يُركَّب بحدث واحد.
     */
    private void performSearch() {
        String searchText = searchField.getText().trim().toLowerCase();
        DefaultListModel<Patient> result = new DefaultListModel<>();
        for (int i = 0; i < todayPatientsModel.size(); i++) {
            Patient patient = todayPatientsModel.get(i);
            String name = patient.getPatientName();
            String phone = patient.getPhone();
            String number = patient.getPatientNumber();
            if (searchText.isEmpty() ||
                (name != null && name.toLowerCase().contains(searchText)) ||
                (phone != null && phone.contains(searchText)) ||
                // searchText صار بأحرف صغيرة: مقارنة الرقم كما هو كانت تُفشل «P29»
                (number != null && number.toLowerCase().contains(searchText))) {
                result.addElement(patient);   // لا مستمعين بعد: بلا أحداث
            }
        }
        filteredPatientsModel = result;
        listTodayPatients.setModel(result);
        lblPatientCount.setText("(" + result.getSize() + ")");
    }
    
    private void setupActions() {
        btnNew.addActionListener(e -> clearForm());
        btnSave.addActionListener(e -> savePatientAndVisit());
        btnUpdate.addActionListener(e -> updatePatient());
        btnDelete.addActionListener(e -> deletePatient());
        
        listTodayPatients.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                Patient selected = listTodayPatients.getSelectedValue();
                if (selected != null) loadPatient(selected.getId());
            }
        });
    }
    
    private void savePatientAndVisit() {
        if (!validateForm()) return;
        try {
            if (currentPatient == null) {
                Patient formPatient = getPatientFromForm();
                Patient duplicate;
                synchronized (ServerManager.getDatabaseLock()) {
                    duplicate = patientDAO.findDuplicate(formPatient.getPatientName(), formPatient.getFatherName(), formPatient.getMotherName());
                }
                if (duplicate != null) {
                    String father = (duplicate.getFatherName() == null || duplicate.getFatherName().trim().isEmpty()) ? "\u2014" : duplicate.getFatherName().trim();
                    String mother = (duplicate.getMotherName() == null || duplicate.getMotherName().trim().isEmpty()) ? "\u2014" : duplicate.getMotherName().trim();
                    boolean openExisting = ModernDialog.showConfirm(getParentFrame(),
                        "\u0643\u0634\u0641 \u0627\u0644\u062A\u0643\u0631\u0627\u0631",
                        "\u0646\u0639\u0645", "\u0633\u062C\u0644 \u062C\u062F\u064A\u062F",
                        "\u064A\u0648\u062C\u062F \u0645\u0631\u064A\u0636 \u0645\u0633\u062C\u0644 \u0628\u0646\u0641\u0633 \u0627\u0644\u0627\u0633\u0645 \u0648\u0627\u0633\u0645 \u0627\u0644\u0623\u0628 \u0648\u0627\u0633\u0645 \u0627\u0644\u0623\u0645:\n\n" +
                        duplicate.getPatientName() + "  (\u0627\u0644\u0623\u0628: " + father + " \u2014 \u0627\u0644\u0623\u0645: " + mother + ")\n\n" +
                        "\u0627\u0636\u063a\u0637 \"\u0646\u0639\u0645\" \u0644\u0641\u062a\u062d \u0633\u062c\u0644\u0647 \u0648\u0625\u0636\u0627\u0641\u0629 \u0632\u064A\u0627\u0631\u0629 \u062C\u062F\u064A\u062F\u0629 \u0644\u0647,\n" +
                        "\u0623\u0648 \"\u062C\u062F\u064A\u062F \u062C\u062F\u064A\u062F\" \u0644\u0625\u0646\u0634\u0627\u0621 \u0633\u062C\u0644 \u062C\u062F\u064A\u062F \u0645\u0646\u0641\u0635\u0644.");
                    if (openExisting) {
                        currentPatient = duplicate;
                        populateForm(duplicate);
                    }
                }
            }

            boolean patientAdded = false;
            boolean visitAdded = false;
            synchronized (ServerManager.getDatabaseLock()) {
                if (currentPatient == null) {
                    Patient patient = getPatientFromForm();
                    int patientId = patientDAO.insert(patient);
                    if (patientId > 0) {
                        patientAdded = true;
                        patient.setId(patientId);
                        currentPatient = patient;
                        logger.info("\u062A\u0645 \u0625\u0636\u0627\u0641\u0629 \u0645\u0631\u064A\u0636 \u062C\u062F\u064A\u062F: " + patient.getPatientName());
                        Visit visit = new Visit();
                        visit.setPatientId(patientId);
                        int visitId = visitDAO.insert(visit);
                        if (visitId > 0) {
                            visitAdded = true;
                            refreshPatientList();
                            pendingAutoSelectVisitId = visitId;
                            loadPatientVisits(currentPatient.getId());
                            SwingUtilities.invokeLater(() -> new PatientImagesDialog(getParentFrame(), currentPatient, visitId).setVisible(true));
                        }
                    }
                } else {
                    Visit visit = new Visit();
                    visit.setPatientId(currentPatient.getId());
                    int visitId = visitDAO.insert(visit);
                    if (visitId > 0) {
                        visitAdded = true;
                        logger.info("\u062A\u0645 \u0625\u0636\u0627\u0641\u0629 \u0632\u064A\u0627\u0631\u0629 \u062C\u062F\u064A\u062F\u0629 \u0644\u0644\u0645\u0631\u064A\u0636: " + currentPatient.getId());
                        pendingAutoSelectVisitId = visitId;
                        loadPatientVisits(currentPatient.getId());
                        SwingUtilities.invokeLater(() -> new PatientImagesDialog(getParentFrame(), currentPatient, visitId).setVisible(true));
                    }
                }
            }
            if (patientAdded) ServerManager.notifyDataChanged("patients");
            if (visitAdded) ServerManager.notifyDataChanged("visits");
        } catch (SQLException ex) {
            logger.error("\u0641\u0634\u0644 \u0627\u0644\u062D\u0641\u0638", ex);
            ModernDialog.showError(getParentFrame(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u062D\u0641\u0638: " + ex.getMessage());
        }
    }
    
    private void updatePatient() {
        if (currentPatient == null) {
            ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0645\u0631\u064A\u0636 \u0623\u0648\u0644\u0627\u064B");
            return;
        }
        try {
            Patient updatedPatient = getPatientFromForm();
            updatedPatient.setId(currentPatient.getId());
            synchronized (ServerManager.getDatabaseLock()) { patientDAO.update(updatedPatient); }
            currentPatient = updatedPatient;
            logger.info("\u062A\u0645 \u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0645\u0631\u064A\u0636: " + currentPatient.getId());
            ServerManager.notifyDataChanged("patients");
            ModernDialog.showSuccess(getParentFrame(), "\u062A\u0645 \u062A\u062D\u062F\u064A\u062B \u0628\u064A\u0627\u0646\u0627\u062A \u0627\u0644\u0645\u0631\u064A\u0636 \u0628\u0646\u062C\u0627\u062D");
            refreshPatientList();
        } catch (SQLException ex) {
            logger.error("\u0641\u0634\u0644 \u0627\u0644\u062A\u062D\u062F\u064A\u062B", ex);
            ModernDialog.showError(getParentFrame(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u062A\u062D\u062F\u064A\u062B: " + ex.getMessage());
        }
    }
    
    private void deletePatient() {
        if (currentPatient == null) {
            ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0645\u0631\u064A\u0636 \u0623\u0648\u0644\u0627\u064B");
            return;
        }
        boolean confirmed = ModernDialog.showConfirm(getParentFrame(),
            "\u0647\u0644 \u0623\u0646\u062A \u0645\u062A\u0623\u0643\u062F \u0645\u0646 \u062D\u0630\u0641 \u0627\u0644\u0645\u0631\u064A\u0636: " + currentPatient.getPatientName() + "?\n" +
            "\u0633\u064A\u062A\u0645 \u062D\u0630\u0641 \u062C\u0645\u064A\u0639 \u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A \u0648\u0635\u0648\u0631 \u0627\u0644\u0623\u0634\u0639\u0629 \u0627\u0644\u0645\u0631\u062A\u0628\u0637\u0629 \u0628\u0647\u0630\u0647 \u0646\u0647\u0627\u0626\u064A\u0627\u064B");
        if (confirmed) {
            try {
                int deletedId = currentPatient.getId();
                synchronized (ServerManager.getDatabaseLock()) { patientDAO.delete(deletedId); }
                logger.info("\u062A\u0645 \u062D\u0630\u0641 \u0627\u0644\u0645\u0631\u064A\u0636: " + deletedId);
                ServerManager.notifyDataChanged("patients");
                ServerManager.notifyDataChanged("visits");
                ServerManager.notifyDataChanged("xrays");
                ModernDialog.showSuccess(getParentFrame(), "\u062A\u0645 \u062D\u0630\u0641 \u0627\u0644\u0645\u0631\u064A\u0636 \u0628\u0646\u062C\u0627\u062D");
                clearForm();
                refreshPatientList();
            } catch (SQLException ex) {
                logger.error("\u0641\u0634\u0644 \u0627\u0644\u062D\u0630\u0641", ex);
                ModernDialog.showError(getParentFrame(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u062D\u0630\u0641: " + ex.getMessage());
            }
        }
    }
    
    private Patient getPatientFromForm() {
        Patient patient = new Patient();
        patient.setPatientName(txtName.getText().trim());
        patient.setFatherName(txtFather.getText().trim());
        patient.setMotherName(txtMother.getText().trim());
        if (datePicker.getDate() != null) {
            patient.setBirthDate(new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(datePicker.getDate()));
        }
        patient.setPhone(txtPhone.getText().trim());
        patient.setPatientNumber(txtPatientNumber.getText().trim());
        return patient;
    }

    private boolean validateForm() {
        if (txtName.getText().trim().isEmpty()) {
            ModernDialog.showWarning(getParentFrame(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u0625\u062F\u062E\u0627\u0644 \u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064A\u0636");
            txtName.requestFocus();
            return false;
        }
        if (!validateBirthDate()) return false;
        if (!validatePatientNumber()) return false;
        return true;
    }

    /**
     * يمنع إسناد رقم مريض واحد إلى مريضين.
     *
     * الحقل اختياري، فالفارغ يمرّ دون فحص. وعند تعديل مريض قائم يُستثنى
     * سجلُّه من البحث، وإلا لمنع رقمُه نفسُه حفظه.
     */
    private boolean validatePatientNumber() {
        String number = txtPatientNumber.getText().trim();
        if (number.isEmpty()) return true;
        try {
            Patient owner;
            int excludeId = currentPatient != null ? currentPatient.getId() : 0;
            synchronized (ServerManager.getDatabaseLock()) {
                owner = patientDAO.findByPatientNumber(number, excludeId);
            }
            if (owner != null) {
                ModernDialog.showWarning(getParentFrame(),
                    "رقم المريض " + number + " مستخدَم للمريض:"
                    + "\n" + owner.getPatientName()
                    + "\n\nاختر رقماً غيره.");
                txtPatientNumber.requestFocus();
                txtPatientNumber.selectAll();
                return false;
            }
        } catch (SQLException e) {
            logger.error("فشل فحص تكرار رقم المريض", e);
            // لا نوقِف العمل لفشل فحص: الفهرس الفريد في القاعدة يرفض التكرار على أي حال
        }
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

    
    private void populateForm(Patient patient) {
        txtName.setText(patient.getPatientName() != null ? patient.getPatientName() : "");
        txtFather.setText(patient.getFatherName() != null ? patient.getFatherName() : "");
        txtMother.setText(patient.getMotherName() != null ? patient.getMotherName() : "");
        if (patient.getBirthDate() != null) {
            try {
                java.util.Date date = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).parse(patient.getBirthDate());
                datePicker.setDate(date);
                updateAgeFromDob();
            } catch (Exception e) {
                datePicker.setDate(null);
                txtAge.setText("");
            }
        } else {
            datePicker.setDate(null);
            txtAge.setText("");
        }
        txtPhone.setText(patient.getPhone() != null ? patient.getPhone() : "");
        txtPatientNumber.setText(patient.getPatientNumber() != null ? patient.getPatientNumber() : "");
    }
    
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
            if (now.get(java.util.Calendar.MONTH) < birthMonth ||
                (now.get(java.util.Calendar.MONTH) == birthMonth && now.get(java.util.Calendar.DAY_OF_MONTH) < birthDay)) {
                age--;
            }
            txtAge.setText(String.valueOf(age));
        } else {
            txtAge.setText("");
        }
        updatingAge = false;
    }
    
    private void clearForm() {
        currentPatient = null;
        txtName.setText("");
        txtFather.setText("");
        txtMother.setText("");
        datePicker.setDate(null);
        txtAge.setText("");
        txtPhone.setText("");
        txtPatientNumber.setText("");
        visitsTableModel.setRowCount(0);
        showEmptyVisitDetails();
        listTodayPatients.clearSelection();
        logger.debug("\u062A\u0645 \u0645\u0633\u062D \u0627\u0644\u0646\u0645\u0648\u0630\u062C");
    }
    
    /**
     * \u064A\u064F\u0633\u062A\u062F\u0639\u0649 \u0639\u0646\u062F \u0643\u0644 \u0646\u0642\u0631\u0629 \u0639\u0644\u0649 \u0645\u0631\u064A\u0636 \u0641\u064A \u0627\u0644\u0642\u0627\u0626\u0645\u0629.
     *
     * \u0643\u0627\u0646 \u064A\u0642\u0631\u0623 \u0645\u0646 \u0642\u0627\u0639\u062F\u0629 \u0627\u0644\u0628\u064A\u0627\u0646\u0627\u062A \u0639\u0644\u0649 \u062E\u064A\u0637 \u0627\u0644\u0648\u0627\u062C\u0647\u0629 \u0648\u0647\u0648 \u0645\u0645\u0633\u0643 \u0628\u0627\u0644\u0642\u0641\u0644 \u0627\u0644\u0639\u0627\u0645\u060C \u0648\u064A\u064F\u0628\u0642\u064A\u0647
     * \u0645\u0645\u0633\u0648\u0643\u0627\u064B \u0623\u062B\u0646\u0627\u0621 populateForm \u0648 loadPatientVisits \u0623\u064A\u0636\u0627\u064B. \u0641\u0625\u0646 \u0643\u0627\u0646 \u0639\u0645\u064A\u0644 \u064A\u064F\u0633\u0644\u0633\u0650\u0644
     * \u0642\u0627\u0626\u0645\u0629 \u0645\u0631\u0636\u0649 \u0643\u0627\u0645\u0644\u0629 \u062F\u0627\u062E\u0644 \u0627\u0644\u0642\u0641\u0644\u060C \u062A\u062A\u062C\u0645\u0651\u062F \u0646\u0627\u0641\u0630\u0629 \u0627\u0644\u0633\u064A\u0631\u0641\u0631 \u0639\u0646\u062F \u0643\u0644 \u0646\u0642\u0631\u0629.
     */
    private void loadPatient(int patientId) {
        new SwingWorker<Patient, Void>() {
            @Override
            protected Patient doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    return patientDAO.getById(patientId);
                }
            }

            @Override
            protected void done() {
                try {
                    Patient patient = get();
                    if (patient != null) {
                        currentPatient = patient;
                        populateForm(patient);
                        loadPatientVisits(patientId);
                    }
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0627\u0644\u0645\u0631\u064A\u0636", ex);
                }
            }
        }.execute();
    }
    
    private void loadPatientVisits(int patientId) {
        new SwingWorker<List<Visit>, Void>() {
            @Override
            protected List<Visit> doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) { return visitDAO.getByPatientId(patientId); }
            }
            @Override
            protected void done() {
                try {
                    List<Visit> visits = get();
                    visitsTableModel.setRowCount(0);
                    if (visits != null) {
                        for (Visit v : visits) {
                            visitsTableModel.addRow(new Object[]{ v.getId(), v.getVisitDate(), v.getVisitTime() });
                        }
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
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0627\u0644\u0632\u064A\u0627\u0631\u0627\u062A", ex);
                }
            }
        }.execute();
    }
    
    public void refreshPatientList() {
        new SwingWorker<List<Patient>, Void>() {
            @Override
            protected List<Patient> doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    return btnTodayPatients.isSelected() ? patientDAO.getTodayPatients() : patientDAO.getAll();
                }
            }
            @Override
            protected void done() {
                try {
                    todayPatientsModel.clear();
                    List<Patient> patients = get();
                    for (Patient p : patients) todayPatientsModel.addElement(p);
                    logger.debug("\u062A\u0645 \u062A\u062D\u062F\u064A\u062B \u0642\u0627\u0626\u0645\u0629 \u0627\u0644\u0645\u0631\u0636\u0649: " + patients.size() + " \u0645\u0631\u064A\u0636");
                    performSearch();
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u062F\u064A\u062B \u0642\u0627\u0626\u0645\u0629 \u0627\u0644\u0645\u0631\u0636\u0649", ex);
                }
            }
        }.execute();
    }
    
    private JPanel createVisitDetailsSide() {
        pvDetailsLayout = new CardLayout();
        pvDetailsCards = new JPanel(pvDetailsLayout);
        pvDetailsCards.setOpaque(false);
        pvDetailsCards.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        pvDetailsCards.setPreferredSize(new Dimension(340, 0));

        JPanel empty = new JPanel(new GridBagLayout());
        empty.setOpaque(false);
        JLabel hint = new JLabel("\u0627\u062E\u062A\u0631 \u0632\u064A\u0627\u0631\u0629 \u0644\u0639\u0631\u0636 \u0635\u0648\u0631\u0647\u0627 \u0648\u062A\u0642\u0631\u064A\u0631\u0647\u0627");
        hint.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        hint.setForeground(Colors.TEXT_SECONDARY);
        empty.add(hint);

        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel imagesTitle = new JLabel("\u0635\u0648\u0631 \u0627\u0644\u0632\u064A\u0627\u0631\u0629");
        imagesTitle.setFont(new Font("Segoe UI", Font.BOLD, 13));
        imagesTitle.setForeground(Colors.TEXT_PRIMARY);
        imagesTitle.setAlignmentX(RIGHT_ALIGNMENT);
        stack.add(imagesTitle);
        stack.add(Box.createVerticalStrut(6));

        String[] imgCols = { "\u0627\u0644\u0635\u0648\u0631\u0629" };
        pvImagesModel = new DefaultTableModel(imgCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable imgTable = new JTable(pvImagesModel);
        imgTable.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        imgTable.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        imgTable.setRowHeight(26);
        imgTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        imgTable.setFocusable(false);
        imgTable.setRowSelectionAllowed(false);
        for (int i = 0; i < imgTable.getColumnCount(); i++) {
            javax.swing.table.DefaultTableCellRenderer rtl = new javax.swing.table.DefaultTableCellRenderer();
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
        RoundedButton bImgs = new RoundedButton("\u0641\u062A\u062D \u0627\u0644\u0635\u0648\u0631", Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        RoundedButton bRep = new RoundedButton("\u0627\u0644\u062A\u0642\u0631\u064A\u0631", Colors.PURPLE, new Color(123, 31, 162), Color.WHITE);
        RoundedButton bRec = new RoundedButton("\u0625\u064A\u0635\u0627\u0644", Colors.SUCCESS, new Color(56, 142, 60), Color.WHITE);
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

    private int getSelectedVisitIdInList() {
        int viewRow = tableVisits.getSelectedRow();
        if (viewRow < 0) return -1;
        int modelRow = tableVisits.convertRowIndexToModel(viewRow);
        Object idVal = visitsTableModel.getValueAt(modelRow, 0);
        return (idVal instanceof Integer) ? (Integer) idVal : -1;
    }

    private void loadSelectedVisitDetails(int visitId) {
        final int seq = ++pvDetailsSeq;
        new SwingWorker<Object[], Void>() {
            @Override
            protected Object[] doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    Visit v = visitDAO.getById(visitId);
                    java.util.List<com.server.xray.clinic.models.XrayImage> imgs = ServerManager.getXrayImageDAO().getByVisitId(visitId);
                    return new Object[]{ v, imgs };
                }
            }
            @Override
            protected void done() {
                if (seq != pvDetailsSeq) return;
                try {
                    Object[] r = get();
                    Visit v = (Visit) r[0];
                    @SuppressWarnings("unchecked")
                    java.util.List<com.server.xray.clinic.models.XrayImage> imgs = (java.util.List<com.server.xray.clinic.models.XrayImage>) r[1];
                    if (v == null) { showEmptyVisitDetails(); return; }
                    renderVisitDetails(v, imgs);
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u062A\u0641\u0627\u0635\u064A\u0644 \u0627\u0644\u0632\u064A\u0627\u0631\u0629", ex);
                    showEmptyVisitDetails();
                }
            }
        }.execute();
    }

    private void renderVisitDetails(Visit v, java.util.List<com.server.xray.clinic.models.XrayImage> imgs) {
        pvSelectedVisit = v;
        pvImagesModel.setRowCount(0);
        if (imgs != null) {
            for (com.server.xray.clinic.models.XrayImage img : imgs) {
                String name = img.getImageName() != null ? img.getImageName() : "";
                pvImagesModel.addRow(new Object[]{ name });
            }
        }
        pvTotals.setText(" ");

        String type = v.getReportType();
        String content = v.getReportContent();
        if (type != null && !type.trim().isEmpty()) {
            pvReportType.setText("\u0627\u0644\u062A\u0642\u0631\u064A\u0631: " + type);
            pvReportArea.setText(content != null && !content.trim().isEmpty() ? ReportMarkup.plainText(content) : "(\u0644\u0645 \u064A\u064F\u0643\u062A\u0628 \u0646\u0635 \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0628\u0639\u062F)");
        } else {
            pvReportType.setText("\u0644\u0627 \u064A\u0648\u062C\u062F \u062A\u0642\u0631\u064A\u0631 \u0644\u0647\u0630\u0647 \u0627\u0644\u0632\u064A\u0627\u0631\u0629");
            pvReportArea.setText("");
        }
        pvReportArea.setCaretPosition(0);
        pvDetailsLayout.show(pvDetailsCards, "details");
    }

    private void showEmptyVisitDetails() {
        pvSelectedVisit = null;
        if (pvDetailsLayout != null) pvDetailsLayout.show(pvDetailsCards, "empty");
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
            String[] options = { "\u062A\u0642\u0631\u064A\u0631 \u0637\u0628\u064A\u0639\u064A", "\u062A\u0642\u0631\u064A\u0631 \u0645\u0631\u0636\u064A" };
            int choice = JOptionPane.showOptionDialog(this, "\u0627\u062E\u062A\u0631 \u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631:", "\u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
            if (choice < 0) return;
            type = options[choice];
        }
        new com.server.xray.clinic.views.dialogs.MedicalReportDialog(getParentFrame(), currentPatient, vId, type).setVisible(true);
        loadSelectedVisitDetails(vId);
    }

    private void openReceiptForSelectedVisit() {
        int vId = getSelectedVisitIdInList();
        if (vId < 0 || currentPatient == null) return;
        new com.server.xray.clinic.views.dialogs.PaymentReceiptDialog(getParentFrame(), currentPatient, vId).setVisible(true);
    }

    private JFrame getParentFrame() {
        return (JFrame) SwingUtilities.getWindowAncestor(this);
    }
}