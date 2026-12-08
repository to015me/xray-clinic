package com.client.xray.clinic.views.dialogs;

import com.client.xray.clinic.models.Patient;
import com.client.xray.clinic.models.Visit;
import com.client.xray.clinic.models.XrayImage;
import com.client.xray.clinic.network.ClientManager;
import com.client.xray.clinic.network.MessageProtocol;
import com.client.xray.clinic.utils.Colors;
import com.client.xray.clinic.utils.NumericDocument;
import com.client.xray.clinic.utils.DateFmt;
import com.client.xray.clinic.utils.Logger;
import com.client.xray.clinic.utils.NumberInput;
import com.client.xray.clinic.views.components.AutoCompleteField;
import com.client.xray.clinic.views.components.RoundedButton;
import com.client.xray.clinic.views.components.RoundedComboBox;
import com.client.xray.clinic.views.components.RoundedPanel;
import com.client.xray.clinic.views.components.RoundedTextField;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.jdesktop.swingx.JXDatePicker;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class PatientImagesDialog extends JDialog {

    private Logger logger = Logger.getInstance();
    private ClientManager clientManager;

    private Patient patient;
    private int visitId;

    private JLabel lblPatientName, lblFatherName, lblMotherName, lblAdmissionId;

    private AutoCompleteField txtImageName;
    private JButton btnAddImageType;
    private RoundedComboBox<String> cmbDevice;
    private AutoCompleteField txtDoctorCenter;
    private JButton btnAddDoctorCenter;
    private RoundedComboBox<String> cmbSupervisor;
    private JXDatePicker dtpImageDate;
    private JSpinner spnTime;
    private RoundedTextField txtPrice;
    private RoundedTextField txtPaid;
    private RoundedTextField txtRemaining;

    private DefaultTableModel tableModel;
    private JTable tblImages;
    private List<XrayImage> tempImages;

    private RoundedButton btnNewImage, btnSave, btnReport, btnReceipt, btnEdit, btnDelete, btnCancel, btnExit;

    private enum PendingOp { NONE, ADD_IMAGE, UPDATE_IMAGE, DELETE_IMAGE, CHECK_REPORT }
    private volatile PendingOp pendingOp = PendingOp.NONE;
    private volatile XrayImage pendingImageData;
    /** صحيح عندما ينقل السيرفر آخر صورة إلى زيارة جديدة، لإعلام المستخدم مرة واحدة. */
    private boolean splitNotice;
    /** زيارة التقرير المطلوب عرضه — منفصلة عن visitId الذي يبقى زيارة النافذة. */
    private int reportVisitId;
    private volatile XrayImage editingImage;
    private volatile int pendingDeleteRow = -1;
    private volatile boolean waitingForDeviceList = false;
    private volatile boolean waitingForSupervisorList = false;
    private volatile boolean expectingImagesLoad = false;

    private Gson gson = new GsonBuilder().setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS").create();

    // مرجع ثابت واحد للـ handler — لازم لإلغاء التسجيل لاحقاً.
    // كتابة this::handleResponse مرتين تنشئ كائنين مختلفين فلا ينجح remove.
    private final java.util.function.BiConsumer<String, String> responseHandler = this::handleResponse;

    public PatientImagesDialog(JFrame parent, Patient patient, int visitId) {
        super(parent, "\u0635\u0648\u0631 \u0627\u0644\u0645\u0631\u064A\u0636", true);
        this.patient = patient;
        this.visitId = visitId;
        this.clientManager = ClientManager.getInstance();
        this.tempImages = new CopyOnWriteArrayList<>();

        setSize(900, 650);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        // تسجيل مستقبل الردود قبل buildUI() — لأن buildUI() يستدعي loadImageTypes/loadDoctorCenters/loadList
        // التي ترسل أوامر على الشبكة، وقد تصل الردود قبل وصول السطر التالي
        clientManager.addResponseHandler(responseHandler);

        buildUI();
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                closed = true;
                clientManager.removeResponseHandler(responseHandler);
            }
        });

        loadExistingImages();
    }

    private void buildUI() {
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(new EmptyBorder(15, 15, 15, 15));
        mainPanel.setBackground(Colors.BG_MAIN);
        mainPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        mainPanel.add(createHeaderPanel(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(10, 0));
        body.setOpaque(false);
        body.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        body.add(createLeftButtonsPanel(), BorderLayout.WEST);
        body.add(createCenterPanel(), BorderLayout.CENTER);

        mainPanel.add(body, BorderLayout.CENTER);
        mainPanel.add(createBottomButtonPanel(), BorderLayout.SOUTH);

        setContentPane(mainPanel);
    }

    // ==================== HEADER ====================
    private JPanel createHeaderPanel() {
        RoundedPanel card = new RoundedPanel(12);
        card.setLayout(new BorderLayout(10, 0));
        card.setBorder(new EmptyBorder(12, 18, 12, 18));

        JLabel title = new JLabel("\u0635\u0648\u0631 \u0627\u0644\u0645\u0631\u064A\u0636");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(Colors.PURPLE);

        JPanel infoPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 20, 2));
        infoPanel.setOpaque(false);
        infoPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        lblPatientName = createInfoLabel("\u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064A\u0636:", patient.getPatientName());
        lblFatherName = createInfoLabel("\u0627\u0633\u0645 \u0627\u0644\u0623\u0628:", patient.getFatherName());
        lblMotherName = createInfoLabel("\u0627\u0633\u0645 \u0627\u0644\u0623\u0645:", patient.getMotherName());

        String birthInfo = patient.getBirthDate() != null ? patient.getBirthDate() : "";
        String ageText = patient.getAgeText();
        if (!ageText.isEmpty()) birthInfo += " (" + ageText + ")";
        lblAdmissionId = createInfoLabel("\u062A\u0627\u0631\u064A\u062E \u0627\u0644\u0645\u064A\u0644\u0627\u062F / \u0627\u0644\u0639\u0645\u0631:", birthInfo);

        infoPanel.add(lblPatientName);
        infoPanel.add(lblFatherName);
        infoPanel.add(lblMotherName);
        infoPanel.add(lblAdmissionId);

        card.add(title, BorderLayout.NORTH);
        card.add(infoPanel, BorderLayout.CENTER);

        return card;
    }

    private JLabel createInfoLabel(String label, String value) {
        JLabel lbl = new JLabel("<html><b>" + label + "</b> " + (value != null ? value : "") + "</html>");
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        lbl.setForeground(Colors.TEXT_PRIMARY);
        return lbl;
    }

    // ==================== LEFT BUTTONS ====================
    private JPanel createLeftButtonsPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(0, 0, 0, 10));

        btnNewImage = new RoundedButton("\u0635\u0648\u0631\u0629 \u062C\u062F\u064A\u062F\u0629",
            Colors.PURPLE, Colors.PURPLE.darker(), Color.WHITE);
        btnNewImage.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnNewImage.setMaximumSize(new Dimension(140, 40));

        btnSave = new RoundedButton("\u062D\u0641\u0638",
            Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        btnSave.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnSave.setMaximumSize(new Dimension(140, 40));

        btnReport = new RoundedButton("\u062A\u0642\u0631\u064A\u0631",
            Colors.SUCCESS, new Color(56, 142, 60), Color.WHITE);
        btnReport.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnReport.setMaximumSize(new Dimension(140, 40));

        btnReceipt = new RoundedButton("\u0625\u064A\u0635\u0627\u0644 \u0627\u0644\u062F\u0641\u0639",
            Colors.WARNING, new Color(245, 124, 0), Color.WHITE);
        btnReceipt.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnReceipt.setMaximumSize(new Dimension(140, 40));

        panel.add(Box.createVerticalGlue());
        panel.add(btnNewImage);
        panel.add(Box.createVerticalStrut(12));
        panel.add(btnSave);
        panel.add(Box.createVerticalStrut(12));
        panel.add(btnReport);
        panel.add(Box.createVerticalStrut(12));
        panel.add(btnReceipt);
        panel.add(Box.createVerticalGlue());

        btnNewImage.addActionListener(e -> clearForm());
        btnSave.addActionListener(e -> saveImage());
        btnReport.addActionListener(e -> showReport());
        btnReceipt.addActionListener(e -> showReceipt());

        return panel;
    }

    // ==================== CENTER ====================
    private JPanel createCenterPanel() {
        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setOpaque(false);
        center.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        center.add(createFormPanel(), BorderLayout.NORTH);
        center.add(createTablePanel(), BorderLayout.CENTER);
        return center;
    }

    // ==================== FORM ====================
    private JPanel createFormPanel() {
        RoundedPanel card = new RoundedPanel(12);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(12, 18, 12, 18));

        initFormFields();

        JPanel formGrid = new JPanel(new GridBagLayout());
        formGrid.setOpaque(false);
        formGrid.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 8, 5, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;

        JPanel pnlDoctorCenter = new JPanel(new BorderLayout(4, 0));
        pnlDoctorCenter.setOpaque(false);
        pnlDoctorCenter.add(txtDoctorCenter, BorderLayout.CENTER);
        pnlDoctorCenter.add(btnAddDoctorCenter, BorderLayout.EAST);
        addFormField(formGrid, gbc, 0, 0, "\u0627\u0644\u062C\u0647\u0627\u0632:", cmbDevice);
        addFormField(formGrid, gbc, 1, 0, "\u0627\u0644\u0637\u0628\u064A\u0628 / \u0627\u0644\u0645\u0631\u0643\u0632:", pnlDoctorCenter);
        addFormField(formGrid, gbc, 2, 0, "\u0627\u0644\u062A\u0627\u0631\u064A\u062E:", dtpImageDate);
        gbc.gridx = 3;
        gbc.gridy = 0;
        formGrid.add(new JPanel(), gbc);

        JPanel pnlImageName = new JPanel(new BorderLayout(4, 0));
        pnlImageName.setOpaque(false);
        pnlImageName.add(txtImageName, BorderLayout.CENTER);
        pnlImageName.add(btnAddImageType, BorderLayout.EAST);
        addFormField(formGrid, gbc, 0, 1, "\u0627\u0633\u0645 \u0627\u0644\u0635\u0648\u0631\u0629:", pnlImageName);
        addFormField(formGrid, gbc, 1, 1, "\u0627\u0644\u0645\u0634\u0631\u0641:", cmbSupervisor);
        addFormField(formGrid, gbc, 2, 1, "\u0627\u0644\u062A\u0648\u0642\u064A\u062A:", spnTime);
        gbc.gridx = 3;
        gbc.gridy = 1;
        formGrid.add(new JPanel(), gbc);

        addFormField(formGrid, gbc, 0, 2, "\u0627\u0644\u0633\u0639\u0631 (\u0644.\u0633):", txtPrice);
        addFormField(formGrid, gbc, 1, 2, "\u0627\u0644\u0645\u062F\u0641\u0648\u0639 (\u0644.\u0633):", txtPaid);
        addFormField(formGrid, gbc, 2, 2, "\u0627\u0644\u0628\u0627\u0642\u064A:", txtRemaining);

        card.add(formGrid, BorderLayout.CENTER);
        return card;
    }

    private void initFormFields() {
        cmbDevice = new RoundedComboBox<>(loadList("device", new String[]{
            "\u062C\u0647\u0627\u0632 1",
            "\u062C\u0647\u0627\u0632 2",
            "\u062C\u0647\u0627\u0632 3"
        }));

        txtImageName = new AutoCompleteField();
        loadImageTypes();

        btnAddImageType = new JButton("+");
        btnAddImageType.setFont(new Font("Segoe UI", Font.BOLD, 16));
        btnAddImageType.setFocusable(false);
        btnAddImageType.setPreferredSize(new Dimension(32, 28));
        btnAddImageType.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnAddImageType.setBackground(new Color(220, 53, 69));
        btnAddImageType.setForeground(Color.WHITE);
        btnAddImageType.setBorderPainted(false);
        btnAddImageType.setOpaque(true);
        btnAddImageType.addActionListener(e -> addNewImageType());

        txtDoctorCenter = new AutoCompleteField();
        loadDoctorCenters();

        btnAddDoctorCenter = new JButton("+");
        btnAddDoctorCenter.setFont(new Font("Segoe UI", Font.BOLD, 16));
        btnAddDoctorCenter.setFocusable(false);
        btnAddDoctorCenter.setPreferredSize(new Dimension(32, 28));
        btnAddDoctorCenter.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnAddDoctorCenter.setBackground(new Color(220, 53, 69));
        btnAddDoctorCenter.setForeground(Color.WHITE);
        btnAddDoctorCenter.setBorderPainted(false);
        btnAddDoctorCenter.setOpaque(true);
        btnAddDoctorCenter.addActionListener(e -> addNewDoctorCenter());

        cmbSupervisor = new RoundedComboBox<>(loadList("supervisor", new String[]{
            "Guest",
            "\u0645\u0634\u0631\u0641 1",
            "\u0645\u0634\u0631\u0641 2",
            "\u0645\u0634\u0631\u0641 3"
        }));

        dtpImageDate = new JXDatePicker();
        dtpImageDate.setFormats(DateFmt.of("dd/MM/yyyy"));
        dtpImageDate.setDate(new Date());
        dtpImageDate.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dtpImageDate.getEditor().setFont(new Font("Segoe UI", Font.PLAIN, 13));
        dtpImageDate.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        spnTime = new JSpinner(new SpinnerDateModel());
        JSpinner.DateEditor timeEditor = new JSpinner.DateEditor(spnTime, "HH:mm:ss");
        spnTime.setEditor(timeEditor);
        spnTime.setValue(new Date());
        spnTime.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        txtPrice = new RoundedTextField();
        // الحروف لا تدخل الحقل أصلاً، والأرقام العربية تتحوّل لاتينية فوراً
        txtPrice.setDocument(NumericDocument.decimals(12));
        txtPrice.setHorizontalAlignment(JTextField.RIGHT);

        txtPaid = new RoundedTextField();
        txtPaid.setDocument(NumericDocument.decimals(12));
        txtPaid.setHorizontalAlignment(JTextField.RIGHT);

        javax.swing.event.DocumentListener remainingListener = new javax.swing.event.DocumentListener() {
            private void update() { updateRemaining(); }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { update(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { update(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { update(); }
        };
        txtPrice.getDocument().addDocumentListener(remainingListener);
        txtPaid.getDocument().addDocumentListener(remainingListener);

        txtRemaining = new RoundedTextField();
        txtRemaining.setHorizontalAlignment(JTextField.RIGHT);
        txtRemaining.setEditable(false);
        txtRemaining.setText("0");
    }

    private void updateRemaining() {
        try {
            BigDecimal price = parseBigDecimal(txtPrice.getText());
            BigDecimal paid = parseBigDecimal(txtPaid.getText());
            BigDecimal remaining = price.subtract(paid);
            txtRemaining.setText(remaining.compareTo(BigDecimal.ZERO) < 0 ? "0" : remaining.toString());
        } catch (Exception e) {
            txtRemaining.setText("0");
        }
    }

    private void addFormField(JPanel panel, GridBagConstraints gbc, int col, int row,
                               String labelText, JComponent field) {
        gbc.gridx = col;
        gbc.gridy = row;

        JPanel wrapper = new JPanel(new BorderLayout(5, 3));
        wrapper.setOpaque(false);
        wrapper.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel label = new JLabel(labelText);
        label.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        label.setForeground(Colors.TEXT_HINT);

        wrapper.add(label, BorderLayout.NORTH);
        wrapper.add(field, BorderLayout.CENTER);

        panel.add(wrapper, gbc);
    }

    /** للعرض الحيّ فقط أثناء الكتابة — لا يزعج المستخدم بنص نصف مكتوب. */
    private BigDecimal parseBigDecimal(String text) {
        return NumberInput.parseAmountOrZero(text);
    }

    // ==================== TABLE ====================
    private JPanel createTablePanel() {
        RoundedPanel card = new RoundedPanel(12);
        card.setLayout(new BorderLayout());
        card.setBorder(new EmptyBorder(10, 15, 10, 15));

        String[] cols = {
            "\u0627\u0633\u0645 \u0627\u0644\u0635\u0648\u0631\u0629",
            "\u0627\u0644\u062C\u0647\u0627\u0632",
            "\u0627\u0644\u0637\u0628\u064A\u0628 / \u0627\u0644\u0645\u0631\u0643\u0632",
            "\u0627\u0644\u0645\u0634\u0631\u0641",
            "\u0627\u0644\u0633\u0639\u0631",
            "\u0627\u0644\u0645\u062F\u0641\u0648\u0639",
            "\u0627\u0644\u0628\u0627\u0642\u064A",
            "\u0627\u0644\u062A\u0627\u0631\u064A\u062E"
        };
        tableModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };

        tblImages = new JTable(tableModel);
        tblImages.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        tblImages.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        tblImages.setRowHeight(30);
        tblImages.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        tblImages.getTableHeader().setBackground(new Color(245, 245, 245));
        tblImages.setSelectionBackground(Colors.SELECTED_BG);
        // لون النص مع الخلفية الفاتحة: الافتراضي في FlatLaf أبيض فيختفي النص
        tblImages.setSelectionForeground(Colors.TEXT_PRIMARY);
        tblImages.setShowVerticalLines(false);
        tblImages.setGridColor(new Color(240, 240, 240));

        for (int i = 0; i < tblImages.getColumnCount(); i++) {
            DefaultTableCellRenderer rtlRenderer = new DefaultTableCellRenderer();
            rtlRenderer.setHorizontalAlignment(SwingConstants.RIGHT);
            rtlRenderer.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            tblImages.getColumnModel().getColumn(i).setCellRenderer(rtlRenderer);
        }

        tblImages.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    loadSelectedRow();
                }
            }
        });

        JScrollPane scroll = new JScrollPane(tblImages);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        scroll.getViewport().setBackground(Color.WHITE);

        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    // ==================== BOTTOM BUTTONS ====================
    private JPanel createBottomButtonPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 10));
        panel.setOpaque(false);
        panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        btnDelete = new RoundedButton("\u062D\u0630\u0641",
            Colors.ERROR, new Color(211, 47, 47), Color.WHITE);
        btnEdit = new RoundedButton("\u062A\u0639\u062F\u064A\u0644",
            Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        btnCancel = new RoundedButton("\u0625\u0644\u063A\u0627\u0621",
            Colors.WARNING, new Color(245, 124, 0), Color.WHITE);
        btnExit = new RoundedButton("\u062E\u0631\u0648\u062C",
            new Color(100, 100, 100), new Color(80, 80, 80), Color.WHITE);

        btnDelete.addActionListener(e -> deleteImage());
        btnEdit.addActionListener(e -> editSelectedImage());
        btnCancel.addActionListener(e -> clearForm());
        btnExit.addActionListener(e -> dispose());

        panel.add(btnEdit);
        panel.add(btnDelete);
        panel.add(btnCancel);
        panel.add(btnExit);

        return panel;
    }

    // ==================== ACTIONS ====================
    private boolean validateForm() {
        String imageName = txtImageName.getText().trim();
        if (imageName.isEmpty()) {
            ModernDialog.showWarning((JFrame) getOwner(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u0625\u062F\u062E\u0627\u0644 \u0627\u0633\u0645 \u0627\u0644\u0635\u0648\u0631\u0629");
            txtImageName.requestFocus();
            return false;
        }
        return true;
    }

    /**
     * حفظ قيد الإرسال ولم يصل ردّه.
     *
     * بلا هذا الحارس كانت نقرة مزدوجة على «حفظ» ترسل ADD_XRAY مرتين قبل وصول
     * الرد الأول، فتُسجَّل الصورة مرتين ويتضاعف المبلغ في إيصال المريض.
     */
    private boolean saveInFlight() {
        return pendingOp == PendingOp.ADD_IMAGE || pendingOp == PendingOp.UPDATE_IMAGE;
    }

    /**
     * يعطّل الزر حتى يصل الرد. لا يبقى معطّلاً للأبد: request() يضمن رداً واحداً
     * دائماً — النجاح، أو فشلاً بعد انقطاع الاتصال أو انتهاء المهلة (onOwnReply).
     */
    private void beginSave(PendingOp op) {
        pendingOp = op;
        btnSave.setEnabled(false);
    }

    private void endSave() {
        btnSave.setEnabled(true);
    }

    private void saveImage() {
        if (saveInFlight()) return;   // نقرة ثانية قبل وصول رد الأولى
        if (!validateForm()) return;

        String imageName = txtImageName.getSelectedItem();
        String device = (String) cmbDevice.getSelectedItem();
        String doctorCenter = txtDoctorCenter.getSelectedItem();
        String supervisor = (String) cmbSupervisor.getSelectedItem();
        // مسار الحفظ يرفض المدخل غير الصالح بدل تخزينه صفراً بصمت.
        // «١٥٠٠» بأرقام عربية كانت تُحفظ سعراً = 0 دون أي رسالة ولا سطر في السجلّ.
        BigDecimal price;
        BigDecimal paid;
        try {
            price = NumberInput.parseAmount(txtPrice.getText());
            paid = NumberInput.parseAmount(txtPaid.getText());
        } catch (NumberInput.InvalidAmountException e) {
            logger.warning("مبلغ غير صالح: " + e.getMessage());
            ModernDialog.showWarning((JFrame) getOwner(),
                "السعر أو المدفوع غير صالح. الرجاء إدخال رقم صحيح.");
            return;
        }
        // خطأ طباعي (15000 بدل 1500) كان يُحفظ بصمت؛ السيرفر يرفضه أيضاً
        if (paid.compareTo(price) > 0) {
            ModernDialog.showWarning((JFrame) getOwner(),
                "المدفوع (" + paid.toPlainString() + ") أكبر من السعر (" + price.toPlainString() + ")."
                + "\nتحقق من المبلغ.");
            txtPaid.requestFocus();
            return;
        }

        Date selectedDate = dtpImageDate.getDate();
        Date selectedTime = (Date) spnTime.getValue();
        java.util.Calendar cal = java.util.Calendar.getInstance();
        if (selectedDate != null) {
            java.util.Calendar dateCal = java.util.Calendar.getInstance();
            dateCal.setTime(selectedDate);
            cal.set(java.util.Calendar.YEAR, dateCal.get(java.util.Calendar.YEAR));
            cal.set(java.util.Calendar.MONTH, dateCal.get(java.util.Calendar.MONTH));
            cal.set(java.util.Calendar.DAY_OF_MONTH, dateCal.get(java.util.Calendar.DAY_OF_MONTH));
        }
        if (selectedTime != null) {
            java.util.Calendar timeCal = java.util.Calendar.getInstance();
            timeCal.setTime(selectedTime);
            cal.set(java.util.Calendar.HOUR_OF_DAY, timeCal.get(java.util.Calendar.HOUR_OF_DAY));
            cal.set(java.util.Calendar.MINUTE, timeCal.get(java.util.Calendar.MINUTE));
            cal.set(java.util.Calendar.SECOND, timeCal.get(java.util.Calendar.SECOND));
        }

        XrayImage image = new XrayImage();
        if (editingImage != null) {
            image.setId(editingImage.getId());
            image.setNotes(editingImage.getNotes());
        }
        image.setVisitId(visitId);
        image.setImageName(imageName);
        image.setDevice(device);
        image.setDoctorName(doctorCenter);
        image.setSupervisor(supervisor);
        image.setPrice(price);
        image.setPaid(paid);
        image.setCenter(doctorCenter);
        image.setImageDate(new java.sql.Timestamp(cal.getTimeInMillis()));

        pendingImageData = image;

        if (!clientManager.isConnected()) {
            ModernDialog.showError((JFrame) getOwner(), "\u063A\u064A\u0631 \u0645\u062A\u0635\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631");
            pendingOp = PendingOp.NONE;
            return;
        }

        if (editingImage != null) {
            beginSave(PendingOp.UPDATE_IMAGE);
            clientManager.updateXrayImage(image, r -> SwingUtilities.invokeLater(() -> onOwnReply(r)));
            logger.info("\u062C\u0627\u0631\u064A \u0625\u0631\u0633\u0627\u0644 \u0636\u0631\u0628\u0629 \u062A\u0639\u062F\u064A\u0644 \u0635\u0648\u0631\u0629: " + imageName);
        } else {
            beginSave(PendingOp.ADD_IMAGE);
            clientManager.addXrayImage(image, r -> SwingUtilities.invokeLater(() -> onOwnReply(r)));
            logger.info("\u062C\u0627\u0631\u064A \u0625\u0631\u0633\u0627\u0644 \u0636\u0631\u0628\u0629 \u0625\u0636\u0627\u0641\u0629 \u0635\u0648\u0631\u0629: " + imageName);
        }
    }

    private void clearForm() {
        editingImage = null;
        txtImageName.setText("");
        cmbDevice.setSelectedIndex(0);
        txtDoctorCenter.setText("");
        txtPrice.setText("");
        txtPaid.setText("");
        txtRemaining.setText("0");
        dtpImageDate.setDate(new Date());
        spnTime.setValue(new Date());
    }

    private void deleteImage() {
        // pendingOp واحد للنافذة: عملية أخرى أثناء الحفظ كانت ستُضيّع رد الحفظ
        if (saveInFlight()) return;
        int row = tblImages.getSelectedRow();
        if (row < 0) {
            ModernDialog.showWarning((JFrame) getOwner(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u062A\u062D\u062F\u064A\u062F \u0635\u0648\u0631\u0629 \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644");
            return;
        }
        XrayImage image = tempImages.get(row);
        boolean confirmed = ModernDialog.showConfirm((JFrame) getOwner(),
            "\u0647\u0644 \u0623\u0646\u062A \u0645\u062A\u0623\u0643\u062F \u0645\u0646 \u062D\u0630\u0641 \u0627\u0644\u0635\u0648\u0631\u0629: " + image.getImageName() + "\u061F");
        if (!confirmed) return;

        if (!clientManager.isConnected()) {
            ModernDialog.showError((JFrame) getOwner(), "\u063A\u064A\u0631 \u0645\u062A\u0635\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631");
            return;
        }

        pendingDeleteRow = row;
        pendingOp = PendingOp.DELETE_IMAGE;
        clientManager.deleteXrayImage(image.getId(), r -> SwingUtilities.invokeLater(() -> onOwnReply(r)));
        logger.info("\u062C\u0627\u0631\u064A \u0625\u0631\u0633\u0627\u0644 \u0636\u0631\u0628\u0629 \u062D\u0630\u0641 \u0635\u0648\u0631\u0629: " + image.getImageName());
    }

    private void editSelectedImage() {
        int row = tblImages.getSelectedRow();
        if (row < 0) {
            ModernDialog.showWarning((JFrame) getOwner(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u062A\u062D\u062F\u064A\u062F \u0635\u0648\u0631\u0629 \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644");
            return;
        }
        tblImages.setRowSelectionInterval(row, row);
        loadSelectedRow();
    }

    private void loadSelectedRow() {
        int row = tblImages.getSelectedRow();
        if (row < 0 || row >= tempImages.size()) return;

        XrayImage img = tempImages.get(row);
        editingImage = img;
        txtImageName.setText(img.getImageName() != null ? img.getImageName() : "");
        selectComboItem(cmbDevice, img.getDevice());
        txtDoctorCenter.setText(img.getDoctorName() != null ? img.getDoctorName() : "");
        selectComboItem(cmbSupervisor, img.getSupervisor());
        txtPrice.setText(img.getPrice() != null ? img.getPrice().toString() : "");
        txtPaid.setText(img.getPaid() != null ? img.getPaid().toString() : "");
        updateRemaining();

        if (img.getImageDate() != null) {
            dtpImageDate.setDate(img.getImageDate());
            spnTime.setValue(img.getImageDate());
        }
    }

    private void selectComboItem(JComboBox<String> combo, String value) {
        if (value == null) return;
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (value.equals(combo.getItemAt(i))) {
                combo.setSelectedIndex(i);
                return;
            }
        }
    }

    private void showReport() {
        if (saveInFlight()) return;   // انظر deleteImage
        if (!clientManager.isConnected()) {
            ModernDialog.showError((JFrame) getOwner(), "\u063A\u064A\u0631 \u0645\u062A\u0635\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631");
            return;
        }

        // بعد فصل الزيارات قد يحوي الجدول صوراً من زيارات مختلفة،
        // فالتقرير يخصّ زيارة الصورة المحدّدة لا زيارة النافذة.
        // يُحفظ في متغيّر منفصل: الكتابة على visitId كانت تجعل الصورة التالية
        // تُقارَن بزيارة الصف المحدّد فتُنشأ زيارة ثالثة للفحص نفسه.
        reportVisitId = visitId;
        int row = tblImages.getSelectedRow();
        if (row >= 0 && row < tempImages.size()) {
            int rowVisit = tempImages.get(row).getVisitId();
            if (rowVisit > 0) reportVisitId = rowVisit;
        }
        pendingOp = PendingOp.CHECK_REPORT;
        clientManager.getVisitById(reportVisitId, r -> SwingUtilities.invokeLater(() -> onOwnReply(r)));
    }

    private void processReportCheck(Visit visit) {
        if (visit != null && visit.getReportType() != null && !visit.getReportType().isEmpty()) {
            int choice = JOptionPane.showOptionDialog(
                this,
                "\u064A\u0648\u062C\u062F \u062A\u0642\u0631\u064A\u0631 \u0633\u0627\u0628\u0642 \u0644\u0647\u0630\u0647 \u0627\u0644\u0632\u064A\u0627\u0631\u0629. \u0645\u0627\u0630\u0627 \u062A\u0631\u064A\u062F \u0623\u0646 \u062A\u0641\u0639\u0644\u061F",
                "\u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0627\u0644\u0637\u0628\u064A",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE,
                null,
                new Object[]{"\u062A\u0639\u062F\u064A\u0644 \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0627\u0644\u0633\u0627\u0628\u0642", "\u0625\u0646\u0634\u0627\u0621 \u062A\u0642\u0631\u064A\u0631 \u062C\u062F\u064A\u062F"},
                "\u062A\u0639\u062F\u064A\u0644 \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0627\u0644\u0633\u0627\u0628\u0642"
            );
            if (choice == 0) {
                String existingType = visit.getReportType();
                new MedicalReportDialog((JFrame) getOwner(), patient, reportVisitId, existingType).setVisible(true);
                return;
            }
        }

        String[] options = {"\u062A\u0642\u0631\u064A\u0631 \u0637\u0628\u064A\u0639\u064A", "\u062A\u0642\u0631\u064A\u0631 \u0645\u0631\u0636\u064A"};
        int choice = JOptionPane.showOptionDialog(
            this,
            "\u0627\u062E\u062A\u0631 \u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631:",
            "\u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631",
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.QUESTION_MESSAGE,
            null,
            options,
            options[0]
        );
        if (choice < 0) return;

        String selectedType = options[choice];
        new MedicalReportDialog((JFrame) getOwner(), patient, reportVisitId, selectedType).setVisible(true);
    }

    private void showReceipt() {
        PaymentReceiptDialog.open((JFrame) getOwner(), patient, visitId, new ArrayList<>(tempImages));
    }

    // ==================== ADD NEW ====================
    private void addNewImageType() {
        String name = ModernDialog.showInput((JFrame) getOwner(), "\u0625\u0636\u0627\u0641\u0629 \u0646\u0648\u0639 \u0635\u0648\u0631\u0629 \u062c\u062f\u064a\u062f", "\u0623\u062F\u062E\u0644 \u0627\u0633\u0645 \u0627\u0644\u0635\u0648\u0631\u0629 \u0627\u0644\u062C\u062F\u064A\u062F\u0629:");
        if (name == null || name.trim().isEmpty()) return;
        name = name.trim();

        if (!clientManager.isConnected()) {
            ModernDialog.showError((JFrame) getOwner(), "\u063A\u064A\u0631 \u0645\u062A\u0635\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631");
            return;
        }

        clientManager.addImageType(name);
        txtImageName.addItem(name);
        txtImageName.setText(name);
        logger.info("\u062C\u0627\u0631\u064A \u0625\u0631\u0633\u0627\u0644 \u0636\u0631\u0628\u0629 \u0625\u0636\u0627\u0641\u0629 \u0646\u0648\u0639 \u0635\u0648\u0631\u0629: " + name);
        ModernDialog.showSuccess((JFrame) getOwner(), "\u062A\u0645\u062A \u0625\u0636\u0627\u0641\u0629 \u0627\u0644\u0646\u0648\u0639 \u0628\u0646\u062C\u0627\u062D");
    }

    private void addNewDoctorCenter() {
        String name = ModernDialog.showInput((JFrame) getOwner(), "\u0625\u0636\u0627\u0641\u0629 \u0637\u0628\u064A\u0628 / \u0645\u0631\u0643\u0632 \u062c\u062f\u064A\u062F", "\u0623\u062F\u062E\u0644 \u0627\u0633\u0645 \u0627\u0644\u0637\u0628\u064A\u0628 / \u0627\u0644\u0645\u0631\u0643\u0632 \u0627\u0644\u062C\u062F\u064A\u062F:");
        if (name == null || name.trim().isEmpty()) return;
        name = name.trim();

        if (!clientManager.isConnected()) {
            ModernDialog.showError((JFrame) getOwner(), "\u063A\u064A\u0631 \u0645\u062A\u0635\u0644 \u0628\u0627\u0644\u0633\u064A\u0631\u0641\u0631");
            return;
        }

        clientManager.addDoctorCenter(name);
        txtDoctorCenter.addItem(name);
        txtDoctorCenter.setText(name);
        logger.info("\u062C\u0627\u0631\u064A \u0625\u0631\u0633\u0627\u0644 \u0636\u0631\u0628\u0629 \u0625\u0636\u0627\u0641\u0629 \u0637\u0628\u064A\u0628/\u0645\u0631\u0643\u0632: " + name);
        ModernDialog.showSuccess((JFrame) getOwner(), "\u062A\u0645\u062A \u0627\u0644\u0625\u0636\u0627\u0641\u0629 \u0628\u0646\u062C\u0627\u062D");
    }

    // ==================== LOAD IMAGE TYPES ====================
    private void loadImageTypes() {
        if (clientManager.isConnected()) {
            clientManager.getImageTypes();
        } else {
            loadDefaultImageTypes();
        }
    }

    private void loadDefaultImageTypes() {
        List<String> defaults = new ArrayList<>();
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0631\u0643\u0628\u062A\u064A\u0646 \u0648\u0627\u0642\u0641\u0627\u064B");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062C\u0645\u062C\u0645\u0629 \u062C\u0627\u0646\u0628\u064A\u0629");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062C\u0645\u062C\u0645\u0629 \u0623\u0645\u0627\u0645\u064A\u0629");
        defaults.add("\u0633\u0641\u0627\u0644\u0648 \u0645\u0646\u0631\u064A\u0643");
        defaults.add("\u062C\u064A\u0648\u0628 \u0627\u0646\u0641\u064A\u0629 \u0627\u0645\u0627\u0645\u064A\u0629 \u062E\u0644\u0641\u064A\u0629");
        defaults.add("\u062C\u064A\u0648\u0628 \u0627\u0646\u0641\u064A\u0629 \u0648\u0636\u0639\u064A\u0629 \u0648\u0648\u062A\u0631\u0632");
        defaults.add("\u0627\u0646\u0641 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0627\u0646\u0641 \u062C\u0627\u0646\u0628\u064A \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0628\u0644\u0639\u0648\u0645 \u0627\u0646\u0641\u064A \u0644\u062F\u0631\u0627\u0633\u0629 \u0648\u0636\u0639 \u0627\u0644\u0646\u0627\u0645\u064A\u0627\u062A");
        defaults.add("\u062C\u0627\u0646\u0628\u064A\u0629 \u0644\u0644\u0633\u0631\u062C \u0627\u0644\u062A\u0631\u0643\u064A");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u063A\u0634\u0627\u0621 \u0648\u0636\u0639\u064A\u0629 \u0634\u0648\u0644\u0631");
        defaults.add("\u0631\u0642\u0628\u064A \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0631\u0642\u0628\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0631\u0642\u0628\u064A \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0631\u0642\u0628\u064A \u0645\u0627\u0626\u0644 \u0627\u064A\u0633\u0631");
        defaults.add("\u0631\u0642\u0628\u064A \u0645\u0627\u0626\u0644 \u0627\u064A\u0645\u0646");
        defaults.add("\u0631\u0642\u0628\u064A \u0641\u0631\u0637 \u0628\u0633\u064A\u0637");
        defaults.add("\u0631\u0642\u0628\u064A \u0641\u0631\u0637 \u0639\u0637\u0641");
        defaults.add("\u0638\u0647\u0631\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0638\u0647\u0631\u064A \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0638\u0647\u0631\u064A \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0642\u0637\u0646\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0642\u0637\u0646\u064A \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0642\u0637\u0646\u064A \u0641\u0631\u0637 \u0639\u0637\u0641");
        defaults.add("\u0642\u0637\u0646\u064A \u0641\u0631\u0637 \u0628\u0633\u064A\u0637");
        defaults.add("\u0642\u0637\u0646\u064A \u0645\u0627\u0626\u0644 \u0627\u064A\u0633\u0631");
        defaults.add("\u0642\u0637\u0646\u064A \u0645\u0627\u0626\u0644 \u0627\u064A\u0645\u0646");
        defaults.add("\u0642\u0637\u0646\u064A \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0639\u0645\u0648\u062F \u0638\u0647\u0631\u064A \u0642\u0637\u0646\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A \u0644\u062F\u0631\u0627\u0633\u0629 \u062C\u0646\u0641");
        defaults.add("\u0639\u0645\u0648\u062F \u0638\u0647\u0631\u064A \u0642\u0637\u0646\u064A \u062C\u0627\u0646\u0628\u064A \u0644\u062F\u0631\u0627\u0633\u0629 \u0627\u0644\u062D\u062F\u0628");
        defaults.add("\u0639\u062C\u0632 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0639\u062C\u0632 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0642\u0637\u0646\u064A \u0639\u062C\u0632\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A \u062A\u062D\u0631\u064A \u0634\u0648\u0643 \u0645\u0634\u0642\u0648\u0642");
        defaults.add("\u0639\u062C\u0632 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0639\u0635\u0639\u0635 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0639\u0635\u0639\u0635 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0639\u0635\u0639\u0635 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0643\u062A\u0641 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0643\u062A\u0641 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0643\u062A\u0641 \u0639\u0628\u0631 \u0627\u0644\u0627\u0628\u0637");
        defaults.add("\u0643\u062A\u0641 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0644\u0648\u062D \u0627\u0644\u0643\u062A\u0641 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0639\u0636\u062F \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0639\u0636\u062F \u062C\u0627\u0646\u0628\u064A \u0627\u0648 \u0639\u0628\u0631 \u062C\u062F\u0627\u0631 \u0627\u0644\u0635\u062F\u0631");
        defaults.add("\u0639\u0636\u062F \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0631\u0623\u0633 \u0639\u0638\u0645 \u0627\u0644\u0639\u0636\u062F \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0631\u0623\u0633 \u0639\u0638\u0645 \u0627\u0644\u0639\u0636\u062F \u062C\u0627\u0646\u0628\u064A \u0627\u0648 \u0639\u0628\u0631 \u062C\u062F\u0627\u0631 \u0627\u0644\u0635\u062F\u0631");
        defaults.add("\u0631\u0623\u0633 \u0639\u0638\u0645 \u0627\u0644\u0639\u0636\u062F \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0645\u0631\u0641\u0642 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0645\u0631\u0641\u0642 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0645\u0631\u0641\u0642 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0645\u0631\u0641\u0642 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0633\u0627\u0639\u062F \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0633\u0627\u0639\u062F \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0633\u0627\u0639\u062F \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0645\u0639\u0635\u0645 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0645\u0639\u0635\u0645 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0645\u0639\u0635\u0645 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0645\u0639\u0635\u0645\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0645\u0639\u0635\u0645\u064A\u0646 \u062C\u0627\u0646\u0628\u064A\u0629");
        defaults.add("\u0645\u0639\u0635\u0645\u064A\u0646 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0648\u0636\u0639\u064A\u0627\u062A \u0627\u0644\u0632\u0648\u0631\u0642\u064A \u0627\u0644\u062B\u0644\u0627\u062B");
        defaults.add("\u0632\u0648\u0631\u0642\u064A \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0635\u0648\u0631\u0629 \u0644\u0644\u0646\u0641\u0642 \u0627\u0644\u0631\u0633\u063A\u064A");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u0645\u0627\u0626\u0644\u0629");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u064A\u062F\u064A\u0646 \u0627\u0645\u0627\u0645\u064A\u0629");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u062C\u0627\u0646\u0628\u064A\u0629");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u064A\u062F\u064A\u0646 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0627\u0635\u0628\u0639 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0627\u0635\u0628\u0639 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0627\u0635\u0628\u0639 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u062D\u0648\u0636 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u062D\u0648\u0636 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u062D\u0648\u0636 \u0645\u0639 \u062F\u0648\u0631\u0627\u0646 \u0635\u0641\u0631");
        defaults.add("\u062D\u0648\u0636 \u0645\u0639 \u062F\u0648\u0631\u0627\u0646 \u062F\u0627\u062E\u0644\u064A");
        defaults.add("\u062D\u0648\u0636 \u0645\u0639 \u062F\u0648\u0631\u0627\u0646 \u062E\u0627\u0631\u062C\u064A");
        defaults.add("\u062D\u0648\u0636 \u0648\u0636\u0639\u064A\u0629 \u0627\u0644\u0636\u0641\u062F\u0639");
        defaults.add("\u062D\u0648\u0636 \u0648\u0636\u0639\u064A\u0629 \u0641\u0627\u0646 \u0631\u0648\u0632\u0646");
        defaults.add("\u062D\u0648\u0636 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0648\u0631\u0643 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0648\u0631\u0643 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0648\u0631\u0643 \u0645\u0627\u0626\u0644");
        defaults.add("\u0648\u0631\u0643 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0648\u0631\u0643\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0648\u0631\u0643\u064A\u0646 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0641\u062E\u0630 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0641\u062E\u0630 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0641\u062E\u0630 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0641\u062E\u0630\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0631\u0643\u0628\u0629 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0631\u0643\u0628\u0629 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0631\u0643\u0628\u0629 \u0645\u0645\u0627\u0633\u064A\u0629 (sky view)");
        defaults.add("\u0631\u0643\u0628\u062A\u064A\u0646 \u0627\u0645\u0627\u0645\u064A\u0629 \u062E\u0644\u0641\u064A\u0629");
        defaults.add("\u0631\u0643\u0628\u062A\u064A\u0646 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0631\u0643\u0628\u062A\u064A\u0646 \u0645\u0645\u0627\u0633\u064A\u0629");
        defaults.add("\u0627\u0644\u0631\u0636\u0641\u0629 \u062C\u0627\u0646\u0628\u064A\u0629");
        defaults.add("\u0633\u0627\u0642 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0633\u0627\u0642 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0633\u0627\u0642 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0633\u0627\u0642\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0643\u0627\u062D\u0644 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0643\u0627\u062D\u0644 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0631\u0643\u0628\u0629 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0643\u0627\u062D\u0644 \u0628\u0648\u0636\u0639\u064A\u0629 \u0645\u0648\u0631\u062A\u064A\u0632");
        defaults.add("\u0643\u0627\u062D\u0644 \u0628\u0648\u0636\u0639\u064A\u0629 (stres view)");
        defaults.add("\u0643\u0627\u062D\u0644\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0643\u0627\u062D\u0644 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0643\u0627\u062D\u0644\u064A\u0646 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0639\u0642\u0628 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0639\u0642\u0628 axial");
        defaults.add("\u0639\u0642\u0628 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0627\u0626\u0644\u0629");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0639 \u0627\u0644\u0643\u0627\u062D\u0644 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0639 \u0627\u0644\u0643\u0627\u062D\u0644 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0639 \u0627\u0644\u0643\u0627\u062D\u0644 \u0645\u0627\u0626\u0644");
        defaults.add("\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0639 \u0627\u0644\u0643\u0627\u062D\u0644 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u0627\u0645\u0627\u0645\u064A\u0629 \u062E\u0644\u0641\u064A\u0629");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u062E\u0644\u0641\u064A\u0629 \u0627\u0645\u0627\u0645\u064A\u0629");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u0642\u0645\u064A\u0629 \u0644\u0644\u0631\u0626\u0629");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u062C\u0627\u0646\u0628\u064A\u0629");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0635\u0648\u0631\u0629 \u0644\u0644\u0642\u0635 \u062C\u0627\u0646\u0628\u064A\u0629");
        defaults.add("\u0635\u0648\u0631\u0629 \u0644\u0644\u0642\u0635 \u0627\u0645\u0627\u0645\u064A\u0629 \u062E\u0644\u0641\u064A\u0629");
        defaults.add("\u0635\u0648\u0631\u0629 \u0644\u0644\u0642\u0635 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062A\u0631\u0642\u0648\u0629 \u0645\u0627\u0626\u0644\u0629");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062A\u0631\u0642\u0648\u0629 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0635\u0648\u0631\u0629 \u0644\u0644\u0645\u0641\u0635\u0644 \u0627\u0644\u062A\u0631\u0642\u0648\u064A \u0627\u0644\u0627\u062E\u0631\u0645\u064A \u0637\u0631\u0641 \u0648\u0627\u062D\u062F");
        defaults.add("\u0635\u0648\u0631\u0629 \u0644\u0644\u0645\u0641\u0635\u0644 \u0627\u0644\u062A\u0631\u0642\u0648\u064A \u0627\u0644\u0627\u062E\u0631\u0645\u064A \u0628\u0627\u0644\u0637\u0631\u0641\u064A\u0646");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0628\u0637\u0646 \u0648\u0627\u0642\u0641\u0627");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0628\u0637\u0646 \u062C\u0627\u0646\u0628\u064A");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0628\u0637\u0646 \u0648\u0636\u0639\u064A\u0646");
        defaults.add("\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062C\u0647\u0627\u0632 \u0627\u0644\u0628\u0648\u0644\u064A (K.U.B)");
        defaults.add("\u062A\u0635\u0648\u064A\u0631 \u0638\u0644\u064A\u0644 \u0644\u0644\u062C\u0647\u0627\u0632 \u0627\u0644\u0628\u0648\u0644\u064A \u0628\u0627\u0644\u0637\u0631\u064A\u0642 \u0627\u0644\u0646\u0627\u0632\u0644 (I.V.B)");
        defaults.add("\u062A\u0635\u0648\u064A\u0631 \u0627\u0644\u0645\u062B\u0627\u0646\u0629 \u0628\u0627\u0644\u0637\u0631\u064A\u0642 \u0627\u0644\u0631\u0627\u062C\u0639 (V.C.U.G)");
        defaults.add("\u0635\u0648\u0631\u0629 \u062D\u0648\u0636 \u0628\u0633\u064A\u0637\u0629");

        txtImageName.setItems(defaults);
    }

    // ==================== LOAD DOCTOR CENTERS ====================
    private void loadDoctorCenters() {
        if (clientManager.isConnected()) {
            clientManager.getDoctorCenters();
        } else {
            loadDefaultDoctorCenters();
        }
    }

    private void loadDefaultDoctorCenters() {
        List<String> defaults = new ArrayList<>();
        defaults.add("\u0645\u062D\u0645\u062F \u0642\u0627\u0636\u064A");
        defaults.add("\u0645\u062D\u0645\u062F \u0633\u0648\u0627\u0633");
        defaults.add("\u0623\u062D\u0645\u062F \u0631\u064A\u062D\u0627\u0648\u064A");
        defaults.add("\u0645\u062D\u0645\u062F \u062D\u0643\u0645\u062A \u0636\u0627\u0634\u0648\u0627\u0644\u064A");
        defaults.add("\u0647\u0627\u0646\u064A \u0639\u0628\u062F \u0627\u0644\u0646\u0648\u0631");
        defaults.add("\u0643\u0646\u062F\u0629 \u0639\u0628\u062F \u0627\u0644\u0646\u0648\u0631");
        defaults.add("\u0648\u0644\u064A\u062F \u0639\u0628\u062F \u0627\u0644\u0646\u0648\u0631");
        defaults.add("\u0645\u0627\u0632\u0646 \u062D\u0628\u064A\u0628");
        defaults.add("\u062C\u0644\u0627\u0644 \u0622\u0634\u062C\u064A");
        defaults.add("\u0632\u0627\u0647\u0631 \u0622\u0634\u062C\u064A");
        defaults.add("\u0645\u062C\u062F\u064A \u0646\u0635\u0631 \u0627\u0644\u0644\u0647");
        defaults.add("\u0645\u062C\u062F\u064A \u062E\u0627\u0646\u062C\u064A");
        defaults.add("\u0632\u0627\u0647\u0631 \u0627\u0644\u062E\u0644\u0641");
        defaults.add("\u0633\u0644\u0627\u0645 \u0627\u0644\u062E\u0644\u0641");
        defaults.add("\u0631\u0632\u0642 \u0627\u0644\u0644\u0647 \u0645\u0627\u0644\u0648");
        defaults.add("\u064A\u0648\u0633\u0641 \u062D\u0646\u0627");
        defaults.add("\u0623\u0646\u0637\u0648\u0627\u0646 \u062F\u0628\u0633");
        defaults.add("\u0623\u0646\u0637\u0648\u0627\u0646 \u062A\u0648\u0645\u0627");
        defaults.add("\u0623\u0646\u0637\u0648\u0627\u0646 \u0639\u062A\u0629");
        defaults.add("\u0623\u0646\u0637\u0648\u0627\u0646 \u062C\u0628\u0648\u0631");
        defaults.add("\u064A\u0648\u0633\u0641 \u062D\u0627\u062C \u0642\u0627\u0633\u0645");
        defaults.add("\u0646\u0648\u0631 \u0639\u0643\u0634");
        defaults.add("\u0639\u0632\u064A\u0632\u0629 \u0627\u0644\u0639\u0645\u0631");
        defaults.add("\u0623\u062D\u0645\u062F \u0641\u0627\u0639\u0648\u0631");
        defaults.add("\u0645\u062D\u0645\u0648\u062F \u0641\u0627\u0639\u0648\u0631");
        defaults.add("\u0639\u0628\u062F \u0627\u0644\u0645\u062D\u0645\u062F");
        defaults.add("\u0623\u062D\u0645\u062F \u0642\u0647\u0648\u062A\u064A\u0629");
        defaults.add("\u0639\u0628\u062F \u0627\u0644\u0643\u0631\u064A\u0645 \u0642\u0646\u0648\u0627\u062A\u064A");
        defaults.add("\u0639\u0632\u0627\u0645 \u0642\u0648\u0627\u0633");
        defaults.add("\u062C\u0648\u0631\u062C \u0628\u064A\u0637\u0627\u0631");
        defaults.add("\u062C\u0648\u0631\u062C \u0632\u062D\u0644\u0627\u0646\u064A");
        defaults.add("\u0647\u0645\u0627\u0645 \u0633\u0643\u0631");
        defaults.add("\u0645\u0638\u0647\u0631 \u0634\u0639\u064A\u0627");
        defaults.add("\u0645\u0639\u0646 \u062E\u0632\u0648\u0645");
        defaults.add("\u0631\u0627\u063A\u0628 \u062A\u0641\u0627\u062D\u0629");
        defaults.add("\u0645\u062D\u0645\u062F \u0633\u0631\u0627\u0647 \u063A\u0628\u0627\u0631\u064A");
        defaults.add("\u0623\u062D\u0645\u062F \u0627\u0644\u0639\u064A\u0633\u0649");
        defaults.add("\u0628\u0627\u0633\u0644 \u0645\u0646\u064A\u0631 \u0633\u0644\u064A\u0645\u0627\u0646");
        defaults.add("\u0646\u0647\u0649 \u0637\u0648\u0628\u0627\u0644");
        defaults.add("\u0645\u062D\u0645\u062F \u0628\u0633\u0627\u0645 \u062D\u0627\u064A\u0643");
        defaults.add("\u062A\u0648\u0641\u064A\u0642 \u063A\u0632\u0627\u0644 \u0623\u0633\u0648\u062F");
        defaults.add("\u0631\u064A\u0645 \u062E\u0631\u0645\u0648\u0634");
        defaults.add("\u0645\u064A\u0633 \u0627\u0644\u0642\u0627\u0633\u0645");
        defaults.add("\u0631\u0627\u0646\u064A\u0629 \u0644\u0637\u0641\u064A");
        defaults.add("\u0641\u064A\u0641\u064A\u0627\u0646 \u0641\u0642\u0633");
        defaults.add("\u0641\u064A \u0627\u0644\u0647\u064A\u0626\u0629 \u0627\u0644\u064A\u0633\u0648\u0639\u064A\u0629 \u0644\u062E\u062F\u0645\u0629 \u0627\u0644\u0644\u0627\u062C\u0626\u064A\u0646");
        defaults.add("\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0646\u0648\u0631 \u0627\u0644\u0627\u062D\u0633\u0627\u0646");
        defaults.add("\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0642\u0631\u0647 \u0643\u0648\u0632\u064A\u0627\u0646");
        defaults.add("\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0627\u0644\u0646\u0639\u0645\u0629 \u0627\u0644\u0634\u0627\u0641\u064A\u0629");
        defaults.add("\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0645\u0627\u0631 \u0623\u0641\u0631\u0627\u0645");
        defaults.add("\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0623\u0628\u0646\u0627\u0621 \u0627\u0644\u0643\u0644\u0645\u0629");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0644\u0628\u064A\u0627\u0646");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0641\u0627\u0639\u0648\u0631");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0644\u0633\u0644\u0627\u0645");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0644\u062C\u0627\u0628\u0631\u064A\u0629");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0633\u0644\u0648\u0645");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0646\u0637\u0648\u0646\u064A\u0627\u0646");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0645\u0638\u0644\u0648\u0645\u064A\u0627\u0646");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0632\u0627\u0647\u064A \u0623\u0632\u0631\u0642");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0644\u0634\u0647\u0628\u0627\u0621");
        defaults.add("\u0641\u064A \u0627\u0644\u0645\u0634\u0641\u0649 \u0627\u0644\u0633\u0648\u0631\u064A");
        defaults.add("\u0641\u064A \u0645\u0634\u0641\u0649 \u062D\u0644\u0628");
        defaults.add("\u0647\u0646\u0627\u0621 \u0627\u0644\u0645\u062D\u0645\u062F");
        defaults.add("\u0628\u0627\u0633\u0644 \u0628\u064A\u0636\u0627");
        defaults.add("\u0646\u0628\u064A\u0644 \u0627\u0646\u0637\u0627\u0643\u064A");
        defaults.add("\u063A\u0627\u062F\u0629 \u0631\u0633\u062A\u0645 \u0633\u0644\u064A\u0645");
        defaults.add("\u0645\u0646\u0630\u0631 \u0634\u0643\u0648\u0631");
        defaults.add("\u0641\u0627\u062F\u064A \u0634\u0643\u0648\u0631");
        defaults.add("\u064A\u0627\u0633\u0631 \u0639\u064A\u062F\u0648");
        defaults.add("\u0645\u062D\u0645\u062F \u0645\u0639\u0646 \u0627\u0644\u0632\u0639\u064A\u0645");
        defaults.add("\u0623\u0645\u062C\u062F \u0639\u0628\u062F \u0627\u0644\u062D\u064A");
        defaults.add("\u0645\u062D\u0645\u062F \u0634\u0627\u0634\u0648");
        defaults.add("\u063A\u0632\u0648\u0627\u0646 \u062D\u0645\u064A\u062F\u0629");
        defaults.add("\u0637\u0627\u0644\u0628 \u062D\u0645\u064A\u062F\u0629");
        defaults.add("\u0639\u0628\u062F \u0627\u0644\u0642\u0627\u062F\u0631 \u0628\u064A\u0637\u0627\u0631");
        defaults.add("\u0633\u0645\u064A\u0631 \u0628\u064A\u0628\u064A");
        defaults.add("\u062C\u0645\u0627\u0644 \u0627\u0644\u0639\u0631\u064A\u0627\u0646");
        defaults.add("\u0623\u064A\u0648\u0628 \u0639\u0644\u064A");
        defaults.add("\u0634\u064A\u0627\u0631 \u0645\u0635\u0637\u0641\u0649");
        defaults.add("\u0641\u0631\u062C \u0623\u064A\u063A\u0648");
        defaults.add("\u0647\u0648\u0627\u0646\u064A\u0633 \u0628\u0627\u0631\u0637\u0627\u0645\u064A\u0627\u0646");
        defaults.add("\u0645\u062D\u0645\u062F \u0631\u0627\u0645\u064A \u062D\u0627\u064A\u0643");
        defaults.add("\u0645\u062D\u0645\u0648\u062F \u0642\u0637\u0627\u0639");
        defaults.add("\u0637\u0627\u0631\u0642 \u062F\u0639\u0627\u0633");
        defaults.add("\u0623\u0633\u0627\u0645\u0629 \u0646\u0627\u0637\u0648\u0631");
        defaults.add("\u0639\u0628\u062F \u0627\u0644\u0641\u062A\u0627\u062D \u0634\u0648\u064A\u062D\u0646\u0629");
        defaults.add("\u0627\u0633\u0645\u0627\u0639\u064A\u0644 \u0627\u0644\u0634\u064A\u062E");
        defaults.add("\u0627\u0633\u0645\u0627\u0639\u064A\u0644 \u0631\u062D\u0645\u0648\u0646");
        defaults.add("\u062C\u0648\u0631\u062C \u062E\u064A\u0627\u0637");
        defaults.add("\u064A\u0627\u0633\u0631 \u0643\u0646\u064A\u0641\u0627\u062A\u064A");
        defaults.add("\u0623\u062D\u0645\u062F \u062E\u0631\u0628\u0648\u0637\u0644\u064A");
        defaults.add("\u0623\u062D\u0645\u062F \u0628\u064A\u0631\u0647 \u062C\u0643\u0644\u064A");
        defaults.add("\u0623\u062D\u0645\u062F \u0645\u062E\u0644\u0635 \u0635\u0628\u0627\u063A");
        defaults.add("\u0639\u0645\u0627\u0631 \u0645\u0644\u0642\u064A");
        defaults.add("\u0645\u062D\u0645\u062F \u0639\u0627\u0634\u0648\u0631");
        defaults.add("\u0631\u0627\u0645\u0627 \u0623\u0645\u0627\u0646\u0629");
        defaults.add("\u0637\u0627\u0644\u0628 \u0623\u0634\u0642\u0631");
        defaults.add("\u0645\u062D\u0645\u062F \u0637\u0627\u0647\u0631 \u0641\u0631\u0641\u0648\u0637\u064A");
        defaults.add("\u0623\u062D\u0645\u062F \u0646\u0627\u0635\u0631");
        defaults.add("\u0631\u0627\u0648\u064A\u0629 \u0627\u0644\u062D\u0633\u064A\u0646");
        defaults.add("\u0639\u0645\u0631 \u0633\u0631\u062F\u0627\u0646\u064A");
        defaults.add("\u0633\u0627\u0645\u0631 \u0646\u0633\u0637\u0647");
        defaults.add("\u0641\u0631\u0627\u0633 \u0633\u0644\u0637\u0627\u0646");
        defaults.add("\u0641\u0631\u0627\u0633 \u062F\u0647\u064A\u0645\u0634");
        defaults.add("\u0623\u062F\u0647\u0645 \u0645\u0633\u0644\u0645");
        defaults.add("\u0631\u0647\u0641 \u062A\u0631\u0643\u0645\u0627\u0646\u064A");

        txtDoctorCenter.setItems(defaults);
    }

    private String[] loadList(String category, String[] fallback) {
        if (clientManager.isConnected()) {
            if ("device".equals(category)) {
                waitingForDeviceList = true;
                clientManager.lookupGet(category);
            } else if ("supervisor".equals(category)) {
                waitingForSupervisorList = true;
                clientManager.lookupGet(category);
            }
        }
        return fallback;
    }

    // ==================== LOAD EXISTING IMAGES ====================
    /**
     * يحمّل كل صور المريض في يوم هذه الزيارة، لا صور هذه الزيارة وحدها.
     *
     * بعد فصل الزيارات حسب نوع الفحص صارت صور الجلسة الواحدة موزّعة على عدة زيارات.
     * التحميل حسب الزيارة كان يعرض آخر زيارة فقط، فتختفي الصور السابقة من الشاشة رغم
     * وجودها في القاعدة — فتعيد الموظفة إدخالها ويُحاسَب المريض مرتين.
     */
    private void loadExistingImages() {
        if (!clientManager.isConnected()) return;
        expectingImagesLoad = true;
        clientManager.getDayXrays(visitId);
    }

    // ==================== RESPONSE HANDLING ====================
    public void handleResponse(String command, String data) {
        if (SwingUtilities.isEventDispatchThread()) {
            processResponse(command, data);
        } else {
            SwingUtilities.invokeLater(() -> processResponse(command, data));
        }
    }

    /**
     * رد موجّه لعملية هذه النافذة (حفظ، تعديل، حذف، فحص التقرير) — لا يصل غيرها.
     *
     * قبله كانت هذه الردود تمرّ بالمستمع العام: ERROR من طلب نافذة أخرى يُلغي
     * الحفظ المعلّق هنا (فتُحفظ الصورة ولا تظهر في الجدول)، وGET_VISIT_BY_ID
     * طلبته لوحة المرضى لزيارة أخرى كان يُعتبر جواب فحص التقرير.
     */
    /** أُغلقت النافذة — ردودها المتأخرة تُهمل (isDisplayable خطأٌ أيضاً قبل أول ظهور). */
    private volatile boolean closed;

    private void onOwnReply(MessageProtocol reply) {
        if (closed) {
            pendingOp = PendingOp.NONE;
            return;
        }
        if (!reply.isSuccess()) {
            logger.error("فشل طلب " + reply.getRequestCommand() + ": " + reply.getMessage());
            boolean wasSaving = saveInFlight();
            pendingOp = PendingOp.NONE;
            pendingDeleteRow = -1;
            if (wasSaving) endSave();
            ModernDialog.showError((JFrame) getOwner(),
                reply.getMessage() != null ? reply.getMessage() : "حدث خطأ غير معروف");
            return;
        }
        String data = reply.getData();
        switch (reply.getCommand()) {
            case MessageProtocol.CMD_ADD_XRAY:
                processAddImage(data);
                break;
            case MessageProtocol.CMD_UPDATE_XRAY:
                processUpdateImage(data);
                break;
            case MessageProtocol.CMD_DELETE_XRAY:
                processDeleteImage(data);
                break;
            case MessageProtocol.CMD_GET_VISIT_BY_ID:
                if (pendingOp == PendingOp.CHECK_REPORT) {
                    pendingOp = PendingOp.NONE;
                    processReportCheck(gson.fromJson(data, Visit.class));
                }
                break;
            default:
                break;
        }
    }

    private void processResponse(String command, String data) {
        try {
            // أخطاء عمليات هذه النافذة تصل موجّهة إلى onOwnReply. ما يصل هنا خطأ طلبٍ
            // لنافذة أخرى، تعرضه لوحتا المرضى والزيارات. إلغاء pendingOp بسببه كان
            // يُضيّع ردّ حفظٍ ناجح فتُحفظ الصورة ولا تظهر في الجدول.
            if (MessageProtocol.CMD_ERROR.equals(command)) {
                logger.warning("خطأ من السيرفر لطلب نافذة أخرى: " + data);
                return;
            }

            switch (command) {
                // لا نستمع إلى CMD_GET_XRAYS_BY_VISIT: تطلبه لوحات أخرى لزيارات أخرى،
                // وكان ردّها الفارغ يمسح جدول هذه النافذة أمام المستخدم.
                case MessageProtocol.CMD_GET_DAY_XRAYS:
                    processLoadImages(data);
                    break;

                case MessageProtocol.CMD_GET_IMAGE_TYPES:
                    processImageTypes(data);
                    break;

                case MessageProtocol.CMD_GET_DOCTOR_CENTERS:
                    processDoctorCenters(data);
                    break;

                case MessageProtocol.CMD_ADD_IMAGE_TYPE:
                    processAddImageType(data);
                    break;

                case MessageProtocol.CMD_ADD_DOCTOR_CENTER:
                    processAddDoctorCenter(data);
                    break;

                case MessageProtocol.CMD_LOOKUP_GET:
                    processLookupGet(data);
                    break;

                case MessageProtocol.CMD_NOTIFY_DATA_CHANGED:
                    // جهاز آخر (أو واجهة السيرفر) عدّل صور الأشعة — أعد تحميل صور هذه الزيارة
                    if ("xrays".equals(data) || data == null) {
                        loadExistingImages();
                    }
                    // تغيّرت القوائم المرجعية — حدّث القوائم المنسدلة
                    if ("lookups".equals(data) || data == null) {
                        clientManager.getImageTypes();
                        clientManager.getDoctorCenters();
                        waitingForDeviceList = true;
                        clientManager.lookupGet("device");
                        waitingForSupervisorList = true;
                        clientManager.lookupGet("supervisor");
                    }
                    break;
            }
        } catch (Exception ex) {
            logger.error("خطأ في معالجة الاستجابة", ex);
        }
    }

    private void processLoadImages(String data) {
        List<XrayImage> images = ClientManager.parseXrayImagesList(data);
        if (images == null) return;

        // صور اليوم تأتي من عدة زيارات، فلا يصلح الفرز بـ visitId.
        // الحارس الوحيد هو أننا من طلب التحميل — وإلا تركنا الجدول كما هو.
        if (!expectingImagesLoad) return;

        expectingImagesLoad = false;
        tempImages.clear();
        tableModel.setRowCount(0);
        tempImages.addAll(images);
        for (XrayImage img : images) {
            tableModel.addRow(new Object[]{
                img.getImageName(),
                img.getDevice() != null ? img.getDevice() : "",
                img.getDoctorName(),
                img.getSupervisor(),
                img.getPrice(),
                img.getPaid(),
                img.getRemaining(),
                img.getImageDate() != null ?
                    new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.ROOT).format(img.getImageDate()) : ""
            });
        }
    }

    private void processAddImage(String data) {
        if (pendingOp != PendingOp.ADD_IMAGE) return;
        // finally: أي استثناء في تحديث الجدول كان سيُبقي زر الحفظ معطّلاً
        try {
            applyAddedImage(data);
        } finally {
            pendingOp = PendingOp.NONE;
            endSave();
        }
    }

    private void applyAddedImage(String data) {
        if (pendingImageData != null) {
            try {
                if (data != null && !data.isEmpty()) {
                    XrayImage saved = gson.fromJson(data, XrayImage.class);
                    if (saved != null && saved.getId() > 0) {
                        pendingImageData.setId(saved.getId());
                        // السيرفر قد ينقل الصورة إلى زيارة جديدة إن اختلف نوعها عن
                        // نوع الزيارة الحالية — كل نوع فحص له تقريره المستقل.
                        // نسجّل الزيارة على الصورة فقط، ولا نغيّر visitId الخاص بالنافذة:
                        // تغييره كان يجعل إعادة التحميل تعرض آخر زيارة وتُخفي ما سبقها،
                        // ويجعل الصورة التالية تُقارَن بالزيارة الخطأ فتتشظّى الفحوص.
                        if (saved.getVisitId() > 0 && saved.getVisitId() != this.visitId) {
                            pendingImageData.setVisitId(saved.getVisitId());
                            splitNotice = true;
                        }
                    }
                }
            } catch (Exception ignored) { }

            tempImages.add(pendingImageData);
            tableModel.addRow(new Object[]{
                pendingImageData.getImageName(),
                pendingImageData.getDevice(),
                pendingImageData.getDoctorName(),
                pendingImageData.getSupervisor(),
                pendingImageData.getPrice(),
                pendingImageData.getPaid(),
                pendingImageData.getRemaining(),
                pendingImageData.getImageDate() != null ?
                    new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.ROOT).format(pendingImageData.getImageDate()) : ""
            });
            logger.info("تم إضافة صورة: " + pendingImageData.getImageName());
            if (splitNotice) {
                splitNotice = false;
                ModernDialog.showInfo((JFrame) getOwner(),
                    "تم حفظ الصورة في زيارة جديدة لأن نوعها يختلف عن الزيارة السابقة،"
                    + "\nليكون لها تقريرها المستقل.");
            } else {
                ModernDialog.showInfo((JFrame) getOwner(), "تم حفظ الصورة بنجاح");
            }
            clearForm();
        }
    }

    private void processUpdateImage(String data) {
        if (pendingOp != PendingOp.UPDATE_IMAGE) return;
        try {
            applyUpdatedImage();
        } finally {
            pendingOp = PendingOp.NONE;
            endSave();
        }
    }

    private void applyUpdatedImage() {
        if (pendingImageData != null) {
            int idx = -1;
            for (int i = 0; i < tempImages.size(); i++) {
                if (tempImages.get(i).getId() == pendingImageData.getId()) {
                    idx = i;
                    break;
                }
            }
            if (idx >= 0) {
                tempImages.set(idx, pendingImageData);
                tableModel.removeRow(idx);
                tableModel.insertRow(idx, new Object[]{
                    pendingImageData.getImageName(),
                    pendingImageData.getDevice(),
                    pendingImageData.getDoctorName(),
                    pendingImageData.getSupervisor(),
                    pendingImageData.getPrice(),
                    pendingImageData.getPaid(),
                    pendingImageData.getRemaining(),
                    pendingImageData.getImageDate() != null ?
                        new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.ROOT).format(pendingImageData.getImageDate()) : ""
                });
            }
            ModernDialog.showInfo((JFrame) getOwner(), "تم تحديث الصورة بنجاح");
            clearForm();
        }
    }

    private void processDeleteImage(String data) {
        if (pendingOp != PendingOp.DELETE_IMAGE) return;

        if (pendingDeleteRow >= 0 && pendingDeleteRow < tempImages.size()) {
            XrayImage image = tempImages.get(pendingDeleteRow);
            tempImages.remove(pendingDeleteRow);
            tableModel.removeRow(pendingDeleteRow);
            logger.info("تم حذف الصورة: " + image.getImageName());
            ModernDialog.showSuccess((JFrame) getOwner(), "تم حذف الصورة بنجاح");
        }
        pendingOp = PendingOp.NONE;
        pendingDeleteRow = -1;
    }

    private void processImageTypes(String data) {
        List<String> types = ClientManager.parseStringList(data);
        if (types != null && !types.isEmpty()) {
            txtImageName.setItems(types);
        } else {
            loadDefaultImageTypes();
        }
    }

    private void processDoctorCenters(String data) {
        List<String> centers = ClientManager.parseStringList(data);
        if (centers != null && !centers.isEmpty()) {
            txtDoctorCenter.setItems(centers);
        } else {
            loadDefaultDoctorCenters();
        }
    }

    private void processAddImageType(String data) {
        if (data != null && !data.trim().isEmpty()) {
            txtImageName.addItem(data.trim());
            txtImageName.setText(data.trim());
            ModernDialog.showSuccess((JFrame) getOwner(), "تمت إضافة النوع بنجاح");
        } else {
            ModernDialog.showWarning((JFrame) getOwner(), "النوع موجود مسبقاً");
        }
    }

    private void processAddDoctorCenter(String data) {
        if (data != null && !data.trim().isEmpty()) {
            txtDoctorCenter.addItem(data.trim());
            txtDoctorCenter.setText(data.trim());
            ModernDialog.showSuccess((JFrame) getOwner(), "تمت الإضافة بنجاح");
        } else {
            ModernDialog.showWarning((JFrame) getOwner(), "النوع موجود مسبقاً");
        }
    }

    private void processLookupGet(String data) {
        String category = null;
        List<String> items = null;

        // التنسيق الجديد: {"category": "...", "items": [...]}
        try {
            com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(data).getAsJsonObject();
            if (obj.has("category") && obj.has("items")) {
                category = obj.get("category").getAsString();
                items = ClientManager.parseStringList(obj.get("items").toString());
            }
        } catch (Exception ignored) { }

        // التوافق مع التنسيق القديم: [...] مباشرة
        if (category == null) {
            items = ClientManager.parseStringList(data);
            // fallback: استمر في السلوك القديم بالاعتماد على العلمين
        }

        if (items == null || items.isEmpty()) return;

        if ("device".equals(category) || (!waitingForSupervisorList && waitingForDeviceList)) {
            waitingForDeviceList = false;
            cmbDevice.removeAllItems();
            for (String s : items) cmbDevice.addItem(s);
        } else if ("supervisor".equals(category) || waitingForSupervisorList) {
            waitingForSupervisorList = false;
            cmbSupervisor.removeAllItems();
            for (String s : items) cmbSupervisor.addItem(s);
        }
    }
}
