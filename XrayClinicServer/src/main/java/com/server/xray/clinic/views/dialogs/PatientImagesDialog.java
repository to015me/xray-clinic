package com.server.xray.clinic.views.dialogs;

import com.server.xray.clinic.database.dao.XrayImageDAO;
import com.server.xray.clinic.models.Patient;
import com.server.xray.clinic.models.XrayImage;
import com.server.xray.clinic.network.ServerManager;
import com.server.xray.clinic.utils.Colors;
import com.server.xray.clinic.utils.NumericDocument;
import com.server.xray.clinic.utils.DateFmt;
import com.server.xray.clinic.utils.Logger;
import com.server.xray.clinic.utils.NumberInput;
import com.server.xray.clinic.views.components.AutoCompleteField;
import com.server.xray.clinic.views.components.RoundedButton;
import com.server.xray.clinic.views.components.RoundedComboBox;
import com.server.xray.clinic.views.components.RoundedPanel;
import com.server.xray.clinic.views.components.RoundedTextField;
import org.jdesktop.swingx.JXDatePicker;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class PatientImagesDialog extends JDialog {

    private Logger logger = Logger.getInstance();
    private XrayImageDAO xrayImageDAO;

    private Patient patient;
    private int visitId;
    /** زيارة التقرير المطلوب عرضه — منفصلة عن visitId الذي يبقى زيارة النافذة. */
    private int reportVisitId;

    // Header
    private JLabel lblPatientName, lblFatherName, lblMotherName, lblAdmissionId;

    // Form fields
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

    // Table
    private DefaultTableModel tableModel;
    private JTable tblImages;
    private List<XrayImage> tempImages;

    // Buttons
    private RoundedButton btnNewImage, btnSave, btnReport, btnReceipt, btnDelete, btnCancel, btnExit;

    // null = وضع إضافة، غير null = وضع تعديل الصورة ذات هذا المعرف
    private Integer editingImageId = null;

    public PatientImagesDialog(JFrame parent, Patient patient, int visitId) {
        super(parent, "\u0635\u0648\u0631 \u0627\u0644\u0645\u0631\u064A\u0636", true);
        this.patient = patient;
        this.visitId = visitId;
        this.xrayImageDAO = ServerManager.getXrayImageDAO();
        this.tempImages = new ArrayList<>();

        setSize(900, 650);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        buildUI();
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

        // Row 0: device | doctor/center | date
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

        // Row 1: image name | supervisor | time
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

        // Row 2: price | paid | remaining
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
            private void update() {
                updateRemaining();
            }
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
        btnCancel = new RoundedButton("\u0625\u0644\u063A\u0627\u0621",
            Colors.WARNING, new Color(245, 124, 0), Color.WHITE);
        btnExit = new RoundedButton("\u062E\u0631\u0648\u062C",
            new Color(100, 100, 100), new Color(80, 80, 80), Color.WHITE);

        btnDelete.addActionListener(e -> deleteImage());
        btnCancel.addActionListener(e -> clearForm());
        btnExit.addActionListener(e -> dispose());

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

    /** رسالة السبب الأصلي بلا غلاف ExecutionException — هي ما يفهمه المستخدم. */
    private static String rootMessage(Throwable t) {
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t.getMessage() != null ? t.getMessage() : t.toString();
    }

    private void saveImage() {
        if (!validateForm()) return;
        try {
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
            // تنبيه فوري قبل الحفظ؛ القاعدة ترفضه أيضاً (XrayImageDAO.validateAmounts)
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

            final XrayImage image = new XrayImage();
            image.setVisitId(visitId);
            image.setImageName(imageName);
            image.setDevice(device);
            image.setDoctorName(doctorCenter);
            image.setSupervisor(supervisor);
            image.setPrice(price);
            image.setPaid(paid);
            image.setCenter(doctorCenter);
            image.setImageDate(new java.sql.Timestamp(cal.getTimeInMillis()));

            final java.util.Date rowDate = cal.getTime();
            final Integer editId = editingImageId;

            if (editId != null) {
                image.setId(editId);
                btnSave.setEnabled(false);
                new SwingWorker<Void, Void>() {
                    @Override
                    protected Void doInBackground() throws Exception {
                        synchronized (ServerManager.getDatabaseLock()) {
                            // تغيير النوع قد يستلزم نقل الصورة إلى زيارة أخرى
                            ServerManager.updateXrayInResolvedVisit(image);
                        }
                        return null;
                    }

                    @Override
                    protected void done() {
                        btnSave.setEnabled(true);
                        try {
                            get();
                            int idx = -1;
                            for (int i = 0; i < tempImages.size(); i++) {
                                if (tempImages.get(i).getId() == editId) { idx = i; break; }
                            }
                            if (idx >= 0) {
                                tempImages.set(idx, image);
                                tableModel.removeRow(idx);
                                tableModel.insertRow(idx, new Object[]{
                                    image.getImageName(), image.getDevice(), image.getDoctorName(),
                                    image.getSupervisor(), image.getPrice(), image.getPaid(),
                                    image.getRemaining(),
                                    new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.ROOT).format(rowDate)
                                });
                            }
                            logger.info("\u062A\u0645 \u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0635\u0648\u0631\u0629: " + image.getImageName());
                            ServerManager.notifyDataChanged("xrays");
                            ModernDialog.showInfo((JFrame) getOwner(), "\u062A\u0645 \u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0635\u0648\u0631\u0629 \u0628\u0646\u062C\u0627\u062D");
                            clearForm();
                        } catch (Exception ex) {
                            logger.error("\u0641\u0634\u0644 \u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0635\u0648\u0631\u0629", ex);
                            ModernDialog.showError((JFrame) getOwner(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u062A\u062D\u062F\u064A\u062B:\n" + rootMessage(ex));
                        }
                    }
                }.execute();
                return;
            }

            // الحفظ في الخلفية: لا نجمّد الواجهة إذا كان القفل مشغولاً بطلب من عميل آخر
            btnSave.setEnabled(false);
            new SwingWorker<Integer, Void>() {
                @Override
                protected Integer doInBackground() throws Exception {
                    synchronized (ServerManager.getDatabaseLock()) {
                        // نوع صورة مختلف ⇒ فحص مستقل ⇒ زيارة مستقلة بتقريرها الخاص،
                        // وكلاهما في معاملة واحدة فلا تبقى زيارة فارغة عند فشل الإدراج
                        return ServerManager.addXrayInResolvedVisit(image).getId();
                    }
                }

                @Override
                protected void done() {
                    btnSave.setEnabled(true);
                    try {
                        int id = get();
                        if (id > 0) {
                            image.setId(id);
                            // لا نغيّر visitId الخاص بالنافذة: تغييره كان يجعل إعادة
                            // التحميل تعرض آخر زيارة وتُخفي ما سبقها، ويجعل الصورة
                            // التالية تُقارَن بالزيارة الخطأ فتتشظّى الفحوص.
                            boolean split = image.getVisitId() != visitId;
                            tempImages.add(image);
                            tableModel.addRow(new Object[]{
                                image.getImageName(),
                                image.getDevice(),
                                image.getDoctorName(),
                                image.getSupervisor(),
                                image.getPrice(),
                                image.getPaid(),
                                image.getRemaining(),
                                new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.ROOT).format(rowDate)
                            });
                            logger.info("\u062A\u0645 \u0625\u0636\u0627\u0641\u0629 \u0635\u0648\u0631\u0629: " + image.getImageName());
                            // إشعار العملاء المتصلين (الإضافة تمت من واجهة السيرفر)
                            ServerManager.notifyDataChanged("xrays");
                            ModernDialog.showInfo((JFrame) getOwner(), split
                                ? "تم حفظ الصورة في زيارة جديدة لأن نوعها يختلف عن الزيارة السابقة،"
                                  + "\nليكون لها تقريرها المستقل."
                                : "\u062A\u0645 \u062D\u0641\u0638 \u0627\u0644\u0635\u0648\u0631\u0629 \u0628\u0646\u062C\u0627\u062D");
                            clearForm();
                        } else {
                            ModernDialog.showError((JFrame) getOwner(), "\u0641\u0634\u0644\u062A \u0625\u0636\u0627\u0641\u0629 \u0627\u0644\u0635\u0648\u0631\u0629");
                        }
                    } catch (Exception ex) {
                        logger.error("\u0641\u0634\u0644 \u062D\u0641\u0638 \u0627\u0644\u0635\u0648\u0631\u0629", ex);
                        ModernDialog.showError((JFrame) getOwner(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u062D\u0641\u0638:\n" + rootMessage(ex));
                    }
                }
            }.execute();
        } catch (Exception ex) {
            logger.error("\u0641\u0634\u0644 \u062D\u0641\u0638 \u0627\u0644\u0635\u0648\u0631\u0629", ex);
            ModernDialog.showError((JFrame) getOwner(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u062D\u0641\u0638");
        }
    }

    private void clearForm() {
        txtImageName.setText("");
        cmbDevice.setSelectedIndex(0);
        txtDoctorCenter.setText("");
        txtPrice.setText("");
        txtPaid.setText("");
        txtRemaining.setText("0");
        dtpImageDate.setDate(new Date());
        spnTime.setValue(new Date());
        editingImageId = null;
        btnSave.setText("\u062D\u0641\u0638");
    }

    private void deleteImage() {
        int row = tblImages.getSelectedRow();
        if (row < 0) {
            ModernDialog.showWarning((JFrame) getOwner(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u062A\u062D\u062F\u064A\u062F \u0635\u0648\u0631\u0629 \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644");
            return;
        }
        final XrayImage image = tempImages.get(row);
        boolean confirmed = ModernDialog.showConfirm((JFrame) getOwner(),
            "\u0647\u0644 \u0623\u0646\u062A \u0645\u062A\u0623\u0643\u062F \u0645\u0646 \u062D\u0630\u0641 \u0627\u0644\u0635\u0648\u0631\u0629: " + image.getImageName() + "\u061F");
        if (!confirmed) return;
        final int rowToRemove = row;
        btnDelete.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    xrayImageDAO.delete(image.getId());
                }
                return null;
            }

            @Override
            protected void done() {
                btnDelete.setEnabled(true);
                try {
                    get();
                    tempImages.remove(rowToRemove);
                    tableModel.removeRow(rowToRemove);
                    logger.info("\u062A\u0645 \u062D\u0630\u0641 \u0627\u0644\u0635\u0648\u0631\u0629: " + image.getImageName());
                    ServerManager.notifyDataChanged("xrays");
                    ModernDialog.showSuccess((JFrame) getOwner(), "\u062A\u0645 \u062D\u0630\u0641 \u0627\u0644\u0635\u0648\u0631\u0629 \u0628\u0646\u062C\u0627\u062D");
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062D\u0630\u0641 \u0627\u0644\u0635\u0648\u0631\u0629", ex);
                    ModernDialog.showError((JFrame) getOwner(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u062D\u0630\u0641");
                }
            }
        }.execute();
    }

    private void loadSelectedRow() {
        int row = tblImages.getSelectedRow();
        if (row < 0 || row >= tempImages.size()) return;

        XrayImage img = tempImages.get(row);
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
        editingImageId = img.getId();
        btnSave.setText("\u062A\u062D\u062F\u064A\u062B");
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
        // بعد فصل الزيارات قد يحوي الجدول صوراً من زيارات مختلفة،
        // فالتقرير يخصّ زيارة الصورة المحدّدة لا زيارة النافذة.
        // يُحفظ في متغيّر منفصل: الكتابة على visitId كانت تجعل الصورة التالية
        // تُقارَن بزيارة الصف المحدّد فتُنشأ زيارة ثالثة للفحص نفسه.
        reportVisitId = visitId;
        int selectedRow = tblImages.getSelectedRow();
        if (selectedRow >= 0 && selectedRow < tempImages.size()) {
            int rowVisit = tempImages.get(selectedRow).getVisitId();
            if (rowVisit > 0) reportVisitId = rowVisit;
        }
        try {
            com.server.xray.clinic.models.Visit visit;
            synchronized (ServerManager.getDatabaseLock()) {
                visit = ServerManager.getVisitDAO().getById(reportVisitId);
            }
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
        } catch (SQLException ignored) { }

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
        new PaymentReceiptDialog((JFrame) getOwner(), patient, visitId).setVisible(true);
    }

    // ==================== ADD NEW ====================
    private void addNewImageType() {
        String name = ModernDialog.showInput(this, "\u0625\u0636\u0627\u0641\u0629 \u0646\u0648\u0639 \u0635\u0648\u0631\u0629 \u062c\u062f\u064a\u062f", "\u0623\u062F\u062E\u0644 \u0627\u0633\u0645 \u0627\u0644\u0635\u0648\u0631\u0629 \u0627\u0644\u062C\u062F\u064A\u062F\u0629:");
        if (name == null || name.trim().isEmpty()) return;
        name = name.trim();
        try {
            com.server.xray.clinic.database.dao.ImageTypeDAO dao = ServerManager.getImageTypeDAO();
            boolean added;
            // الكتابة فقط داخل القفل — عرض الحوار داخله كان يحجز القاعدة عن العملاء
            synchronized (ServerManager.getDatabaseLock()) {
                added = dao.insert(name);
            }
            if (added) {
                txtImageName.addItem(name);
                txtImageName.setText(name);
                ServerManager.notifyDataChanged("lookups");
                ModernDialog.showSuccess((JFrame) getOwner(), "\u062A\u0645\u062A \u0625\u0636\u0627\u0641\u0629 \u0627\u0644\u0646\u0648\u0639 \u0628\u0646\u062C\u0627\u062D");
            } else {
                ModernDialog.showWarning((JFrame) getOwner(), "\u0627\u0644\u0646\u0648\u0639 \u0645\u0648\u062C\u0648\u062F \u0645\u0633\u0628\u0642\u0627\u064B");
            }
        } catch (SQLException ex) {
            logger.error("\u0641\u0634\u0644 \u0625\u0636\u0627\u0641\u0629 \u0646\u0648\u0639 \u0627\u0644\u0635\u0648\u0631\u0629", ex);
            ModernDialog.showError((JFrame) getOwner(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u0625\u0636\u0627\u0641\u0629");
        }
    }

    private void addNewDoctorCenter() {
        String name = ModernDialog.showInput(this, "\u0625\u0636\u0627\u0641\u0629 \u0637\u0628\u064a\u0628 / \u0645\u0631\u0643\u0632 \u062c\u062f\u064a\u062f", "\u0623\u062F\u062E\u0644 \u0627\u0633\u0645 \u0627\u0644\u0637\u0628\u064A\u0628 / \u0627\u0644\u0645\u0631\u0643\u0632 \u0627\u0644\u062C\u062F\u064A\u062F:");
        if (name == null || name.trim().isEmpty()) return;
        name = name.trim();
        try {
            com.server.xray.clinic.database.dao.DoctorCenterDAO dao = ServerManager.getDoctorCenterDAO();
            boolean added;
            synchronized (ServerManager.getDatabaseLock()) {
                added = dao.insert(name);
            }
            if (added) {
                txtDoctorCenter.addItem(name);
                txtDoctorCenter.setText(name);
                ServerManager.notifyDataChanged("lookups");
                ModernDialog.showSuccess((JFrame) getOwner(), "\u062A\u0645\u062A \u0627\u0644\u0625\u0636\u0627\u0641\u0629 \u0628\u0646\u062C\u0627\u062D");
            } else {
                ModernDialog.showWarning((JFrame) getOwner(), "\u0627\u0644\u0646\u0648\u0639 \u0645\u0648\u062C\u0648\u062F \u0645\u0633\u0628\u0642\u0627\u064B");
            }
        } catch (SQLException ex) {
            logger.error("\u0641\u0634\u0644 \u0625\u0636\u0627\u0641\u0629 \u0637\u0628\u064A\u0628/\u0645\u0631\u0643\u0632", ex);
            ModernDialog.showError((JFrame) getOwner(), "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u0625\u0636\u0627\u0641\u0629");
        }
    }

    // ==================== LOAD IMAGE TYPES ====================
    /**
     * خارج خيط الواجهة: البذر أول مرة يكتب مئات الصفوف، وقفل قاعدة البيانات
     * قد يكون مشغولاً بطلب عميل. تنفيذه على الـ EDT كان يُجمّد فتح النافذة.
     */
    private void loadImageTypes() {
        new SwingWorker<java.util.List<String>, Void>() {
            @Override
            protected java.util.List<String> doInBackground() throws Exception {
                com.server.xray.clinic.database.dao.ImageTypeDAO dao = ServerManager.getImageTypeDAO();
                synchronized (ServerManager.getDatabaseLock()) {
                    if (dao.count() == 0) {
                        java.util.List<String> seed = java.util.Arrays.asList(
                            // \u0635\u0648\u0631 \u0639\u0627\u062F\u064A\u0629
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0631\u0643\u0628\u062A\u064A\u0646 \u0648\u0627\u0642\u0641\u0627\u064B",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062C\u0645\u062C\u0645\u0629 \u062C\u0627\u0646\u0628\u064A\u0629",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062C\u0645\u062C\u0645\u0629 \u0623\u0645\u0627\u0645\u064A\u0629",
                            "\u0633\u0641\u0627\u0644\u0648 \u0645\u0646\u0631\u064A\u0643",
                            "\u062C\u064A\u0648\u0628 \u0627\u0646\u0641\u064A\u0629 \u0627\u0645\u0627\u0645\u064A\u0629 \u062E\u0644\u0641\u064A\u0629",
                            "\u062C\u064A\u0648\u0628 \u0627\u0646\u0641\u064A\u0629 \u0648\u0636\u0639\u064A\u0629 \u0648\u0648\u062A\u0631\u0632",
                            "\u0627\u0646\u0641 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0627\u0646\u0641 \u062C\u0627\u0646\u0628\u064A \u0648\u0636\u0639\u064A\u0646",
                            "\u0628\u0644\u0639\u0648\u0645 \u0627\u0646\u0641\u064A \u0644\u062F\u0631\u0627\u0633\u0629 \u0648\u0636\u0639 \u0627\u0644\u0646\u0627\u0645\u064A\u0627\u062A",
                            "\u062C\u0627\u0646\u0628\u064A\u0629 \u0644\u0644\u0633\u0631\u062C \u0627\u0644\u062A\u0631\u0643\u064A",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u063A\u0634\u0627\u0621 \u0648\u0636\u0639\u064A\u0629 \u0634\u0648\u0644\u0631",
                            "\u0631\u0642\u0628\u064A \u062C\u0627\u0646\u0628\u064A",
                            "\u0631\u0642\u0628\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0631\u0642\u0628\u064A \u0648\u0636\u0639\u064A\u0646",
                            "\u0631\u0642\u0628\u064A \u0645\u0627\u0626\u0644 \u0627\u064A\u0633\u0631",
                            "\u0631\u0642\u0628\u064A \u0645\u0627\u0626\u0644 \u0627\u064A\u0645\u0646",
                            "\u0631\u0642\u0628\u064A \u0641\u0631\u0637 \u0628\u0633\u064A\u0637",
                            "\u0631\u0642\u0628\u064A \u0641\u0631\u0637 \u0639\u0637\u0641",
                            "\u0638\u0647\u0631\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0638\u0647\u0631\u064A \u062C\u0627\u0646\u0628\u064A",
                            "\u0638\u0647\u0631\u064A \u0648\u0636\u0639\u064A\u0646",
                            "\u0642\u0637\u0646\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0642\u0637\u0646\u064A \u062C\u0627\u0646\u0628\u064A",
                            "\u0642\u0637\u0646\u064A \u0641\u0631\u0637 \u0639\u0637\u0641",
                            "\u0642\u0637\u0646\u064A \u0641\u0631\u0637 \u0628\u0633\u064A\u0637",
                            "\u0642\u0637\u0646\u064A \u0645\u0627\u0626\u0644 \u0627\u064A\u0633\u0631",
                            "\u0642\u0637\u0646\u064A \u0645\u0627\u0626\u0644 \u0627\u064A\u0645\u0646",
                            "\u0642\u0637\u0646\u064A \u0648\u0636\u0639\u064A\u0646",
                            "\u0639\u0645\u0648\u062F \u0638\u0647\u0631\u064A \u0642\u0637\u0646\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A \u0644\u062F\u0631\u0627\u0633\u0629 \u062C\u0646\u0641",
                            "\u0639\u0645\u0648\u062F \u0638\u0647\u0631\u064A \u0642\u0637\u0646\u064A \u062C\u0627\u0646\u0628\u064A \u0644\u062F\u0631\u0627\u0633\u0629 \u0627\u0644\u062D\u062F\u0628",
                            "\u0639\u062C\u0632 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0639\u062C\u0632 \u062C\u0627\u0646\u0628\u064A",
                            "\u0642\u0637\u0646\u064A \u0639\u062C\u0632\u064A \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A \u062A\u062D\u0631\u064A \u0634\u0648\u0643 \u0645\u0634\u0642\u0648\u0642",
                            "\u0639\u062C\u0632 \u0648\u0636\u0639\u064A\u0646",
                            "\u0639\u0635\u0639\u0635 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0639\u0635\u0639\u0635 \u062C\u0627\u0646\u0628\u064A",
                            "\u0639\u0635\u0639\u0635 \u0648\u0636\u0639\u064A\u0646",
                            "\u0643\u062A\u0641 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0643\u062A\u0641 \u062C\u0627\u0646\u0628\u064A",
                            "\u0643\u062A\u0641 \u0639\u0628\u0631 \u0627\u0644\u0627\u0628\u0637",
                            "\u0643\u062A\u0641 \u0648\u0636\u0639\u064A\u0646",
                            "\u0644\u0648\u062D \u0627\u0644\u0643\u062A\u0641 \u062C\u0627\u0646\u0628\u064A",
                            "\u0639\u0636\u062F \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0639\u0636\u062F \u062C\u0627\u0646\u0628\u064A \u0627\u0648 \u0639\u0628\u0631 \u062C\u062F\u0627\u0631 \u0627\u0644\u0635\u062F\u0631",
                            "\u0639\u0636\u062F \u0648\u0636\u0639\u064A\u0646",
                            "\u0631\u0623\u0633 \u0639\u0638\u0645 \u0627\u0644\u0639\u0636\u062F \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0631\u0623\u0633 \u0639\u0638\u0645 \u0627\u0644\u0639\u0636\u062F \u062C\u0627\u0646\u0628\u064A \u0627\u0648 \u0639\u0628\u0631 \u062C\u062F\u0627\u0631 \u0627\u0644\u0635\u062F\u0631",
                            "\u0631\u0623\u0633 \u0639\u0638\u0645 \u0627\u0644\u0639\u0636\u062F \u0648\u0636\u0639\u064A\u0646",
                            "\u0645\u0631\u0641\u0642 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0645\u0631\u0641\u0642 \u062C\u0627\u0646\u0628\u064A",
                            "\u0645\u0631\u0641\u0642 \u0648\u0636\u0639\u064A\u0646",
                            "\u0645\u0631\u0641\u0642 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646",
                            "\u0633\u0627\u0639\u062F \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0633\u0627\u0639\u062F \u062C\u0627\u0646\u0628\u064A",
                            "\u0633\u0627\u0639\u062F \u0648\u0636\u0639\u064A\u0646",
                            "\u0645\u0639\u0635\u0645 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0645\u0639\u0635\u0645 \u062C\u0627\u0646\u0628\u064A",
                            "\u0645\u0639\u0635\u0645 \u0648\u0636\u0639\u064A\u0646",
                            "\u0645\u0639\u0635\u0645\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0645\u0639\u0635\u0645\u064A\u0646 \u062C\u0627\u0646\u0628\u064A\u0629",
                            "\u0645\u0639\u0635\u0645\u064A\u0646 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646",
                            "\u0648\u0636\u0639\u064A\u0627\u062A \u0627\u0644\u0632\u0648\u0631\u0642\u064A \u0627\u0644\u062B\u0644\u0627\u062B",
                            "\u0632\u0648\u0631\u0642\u064A \u0648\u0636\u0639\u064A\u0646",
                            "\u0635\u0648\u0631\u0629 \u0644\u0644\u0646\u0641\u0642 \u0627\u0644\u0631\u0633\u063A\u064A",
                            "\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u062C\u0627\u0646\u0628\u064A",
                            "\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u0645\u0627\u0626\u0644\u0629",
                            "\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u0648\u0636\u0639\u064A\u0646",
                            "\u0627\u0645\u0634\u0627\u0637 \u064A\u062F\u064A\u0646 \u0627\u0645\u0627\u0645\u064A\u0629",
                            "\u0627\u0645\u0634\u0627\u0637 \u064A\u062F \u062C\u0627\u0646\u0628\u064A\u0629",
                            "\u0627\u0645\u0634\u0627\u0637 \u064A\u062F\u064A\u0646 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646",
                            "\u0627\u0635\u0628\u0639 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0627\u0635\u0628\u0639 \u062C\u0627\u0646\u0628\u064A",
                            "\u0627\u0635\u0628\u0639 \u0648\u0636\u0639\u064A\u0646",
                            "\u062D\u0648\u0636 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u062D\u0648\u0636 \u062C\u0627\u0646\u0628\u064A",
                            "\u062D\u0648\u0636 \u0645\u0639 \u062F\u0648\u0631\u0627\u0646 \u0635\u0641\u0631",
                            "\u062D\u0648\u0636 \u0645\u0639 \u062F\u0648\u0631\u0627\u0646 \u062F\u0627\u062E\u0644\u064A",
                            "\u062D\u0648\u0636 \u0645\u0639 \u062F\u0648\u0631\u0627\u0646 \u062E\u0627\u0631\u062C\u064A",
                            "\u062D\u0648\u0636 \u0648\u0636\u0639\u064A\u0629 \u0627\u0644\u0636\u0641\u062F\u0639",
                            "\u062D\u0648\u0636 \u0648\u0636\u0639\u064A\u0629 \u0641\u0627\u0646 \u0631\u0648\u0632\u0646",
                            "\u062D\u0648\u0636 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646",
                            "\u0648\u0631\u0643 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0648\u0631\u0643 \u062C\u0627\u0646\u0628\u064A",
                            "\u0648\u0631\u0643 \u0645\u0627\u0626\u0644",
                            "\u0648\u0631\u0643 \u0648\u0636\u0639\u064A\u0646",
                            "\u0648\u0631\u0643\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0648\u0631\u0643\u064A\u0646 \u0648\u0636\u0639\u064A\u0646",
                            "\u0641\u062E\u0630 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0641\u062E\u0630 \u062C\u0627\u0646\u0628\u064A",
                            "\u0641\u062E\u0630 \u0648\u0636\u0639\u064A\u0646",
                            "\u0641\u062E\u0630\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0631\u0643\u0628\u0629 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0631\u0643\u0628\u0629 \u062C\u0627\u0646\u0628\u064A",
                            "\u0631\u0643\u0628\u0629 \u0645\u0645\u0627\u0633\u064A\u0629 (sky view)",
                            "\u0631\u0643\u0628\u062A\u064A\u0646 \u0627\u0645\u0627\u0645\u064A\u0629 \u062E\u0644\u0641\u064A\u0629",
                            "\u0631\u0643\u0628\u062A\u064A\u0646 \u0628\u0627\u0644\u0648\u0636\u0639\u064A\u0646",
                            "\u0631\u0643\u0628\u062A\u064A\u0646 \u0645\u0645\u0627\u0633\u064A\u0629",
                            "\u0627\u0644\u0631\u0636\u0641\u0629 \u062C\u0627\u0646\u0628\u064A\u0629",
                            "\u0633\u0627\u0642 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0633\u0627\u0642 \u062C\u0627\u0646\u0628\u064A",
                            "\u0633\u0627\u0642 \u0648\u0636\u0639\u064A\u0646",
                            "\u0633\u0627\u0642\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0643\u0627\u062D\u0644 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0643\u0627\u062D\u0644 \u062C\u0627\u0646\u0628\u064A",
                            "\u0631\u0643\u0628\u0629 \u0648\u0636\u0639\u064A\u0646",
                            "\u0643\u0627\u062D\u0644 \u0628\u0648\u0636\u0639\u064A\u0629 \u0645\u0648\u0631\u062A\u064A\u0632",
                            "\u0643\u0627\u062D\u0644 \u0628\u0648\u0636\u0639\u064A\u0629 (stres view)",
                            "\u0643\u0627\u062D\u0644\u064A\u0646 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0643\u0627\u062D\u0644 \u0648\u0636\u0639\u064A\u0646",
                            "\u0643\u0627\u062D\u0644\u064A\u0646 \u062C\u0627\u0646\u0628\u064A",
                            "\u0639\u0642\u0628 \u062C\u0627\u0646\u0628\u064A",
                            "\u0639\u0642\u0628 axial",
                            "\u0639\u0642\u0628 \u0648\u0636\u0639\u064A\u0646",
                            "\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u062C\u0627\u0646\u0628\u064A",
                            "\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0627\u0626\u0644\u0629",
                            "\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0648\u0636\u0639\u064A\u0646",
                            "\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0639 \u0627\u0644\u0643\u0627\u062D\u0644 \u0627\u0645\u0627\u0645\u064A \u062E\u0644\u0641\u064A",
                            "\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0639 \u0627\u0644\u0643\u0627\u062D\u0644 \u062C\u0627\u0646\u0628\u064A",
                            "\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0639 \u0627\u0644\u0643\u0627\u062D\u0644 \u0645\u0627\u0626\u0644",
                            "\u0627\u0645\u0634\u0627\u0637 \u0642\u062F\u0645 \u0645\u0639 \u0627\u0644\u0643\u0627\u062D\u0644 \u0648\u0636\u0639\u064A\u0646",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u0627\u0645\u0627\u0645\u064A\u0629 \u062E\u0644\u0641\u064A\u0629",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u062E\u0644\u0641\u064A\u0629 \u0627\u0645\u0627\u0645\u064A\u0629",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u0642\u0645\u064A\u0629 \u0644\u0644\u0631\u0626\u0629",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u062C\u0627\u0646\u0628\u064A\u0629",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0635\u062F\u0631 \u0648\u0636\u0639\u064A\u0646",
                            "\u0635\u0648\u0631\u0629 \u0644\u0644\u0642\u0635 \u062C\u0627\u0646\u0628\u064A\u0629",
                            "\u0635\u0648\u0631\u0629 \u0644\u0644\u0642\u0635 \u0627\u0645\u0627\u0645\u064A\u0629 \u062E\u0644\u0641\u064A\u0629",
                            "\u0635\u0648\u0631\u0629 \u0644\u0644\u0642\u0635 \u0648\u0636\u0639\u064A\u0646",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062A\u0631\u0642\u0648\u0629 \u0645\u0627\u0626\u0644\u0629",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062A\u0631\u0642\u0648\u0629 \u0648\u0636\u0639\u064A\u0646",
                            "\u0635\u0648\u0631\u0629 \u0644\u0644\u0645\u0641\u0635\u0644 \u0627\u0644\u062A\u0631\u0642\u0648\u064A \u0627\u0644\u0627\u062E\u0631\u0645\u064A \u0637\u0631\u0641 \u0648\u0627\u062D\u062F",
                            "\u0635\u0648\u0631\u0629 \u0644\u0644\u0645\u0641\u0635\u0644 \u0627\u0644\u062A\u0631\u0642\u0648\u064A \u0627\u0644\u0627\u062E\u0631\u0645\u064A \u0628\u0627\u0644\u0637\u0631\u0641\u064A\u0646",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0628\u0637\u0646 \u0648\u0627\u0642\u0641\u0627",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0628\u0637\u0646 \u062C\u0627\u0646\u0628\u064A",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u0628\u0637\u0646 \u0648\u0636\u0639\u064A\u0646",
                            "\u0635\u0648\u0631\u0629 \u0628\u0633\u064A\u0637\u0629 \u0644\u0644\u062C\u0647\u0627\u0632 \u0627\u0644\u0628\u0648\u0644\u064A (K.U.B)",
                            "\u062A\u0635\u0648\u064A\u0631 \u0638\u0644\u064A\u0644 \u0644\u0644\u062C\u0647\u0627\u0632 \u0627\u0644\u0628\u0648\u0644\u064A \u0628\u0627\u0644\u0637\u0631\u064A\u0642 \u0627\u0644\u0646\u0627\u0632\u0644 (I.V.B)",
                            "\u062A\u0635\u0648\u064A\u0631 \u0627\u0644\u0645\u062B\u0627\u0646\u0629 \u0628\u0627\u0644\u0637\u0631\u064A\u0642 \u0627\u0644\u0631\u0627\u062C\u0639 (V.C.U.G)",
                            "\u0635\u0648\u0631\u0629 \u062D\u0648\u0636 \u0628\u0633\u064A\u0637\u0629",
                            // \u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u063A\u062F\u0629 \u0627\u0644\u0633\u0641\u0644\u064A\u0629",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0639\u0645\u0648\u062F \u0627\u0644\u0638\u0647\u0631\u064A",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u062F\u0645\u0627\u063A \u0645\u0639 \u0627\u0644\u062A\u0631\u0643\u064A\u0632 \u0639\u0644\u0649 \u0627\u0644\u062C\u064A\u0648\u0628",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0633\u0631\u062C \u0627\u0644\u062A\u0631\u0643\u064A \u0645\u0639 \u0627\u0644\u062D\u0642\u0646",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0631\u0643\u0628\u0629",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0642\u062F\u0645",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0643\u062A\u0641 (\u0623\u0648 \u0627\u0644\u0643\u062A\u0641)",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0645\u0631\u0641\u0642",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0645\u062A\u0639\u062F\u062F \u0627\u0644\u0634\u0631\u0627\u0626\u062D",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0639\u0646\u0642",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0628\u0637\u0646 \u0648 \u0627\u0644\u062D\u0648\u0636",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u062B\u064F\u0644\u064E\u0651\u0629 \u0627\u0644\u0633\u0641\u0644\u064A\u0629",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u062C\u064A\u0648\u0628",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0639\u0645\u0648\u062F \u0627\u0644\u0641\u0642\u0631\u064A",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0639\u0645\u0648\u062F \u0627\u0644\u0631\u0642\u0628\u064A",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0628\u0637\u0646",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u062D\u0648\u0636",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u0635\u062F\u0631",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u062E\u0634\u0627\u0621\u0627\u062A",
                            "\u062A\u0635\u0648\u064A\u0631 \u0637\u0628\u0642\u064A \u0645\u062D\u0648\u0631\u064A \u0644\u0644\u062D\u062C\u0627\u062C\u064A\u0646 (\u0645\u062D\u062C\u0631 \u0627\u0644\u0639\u064A\u0646)",
                            // \u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0643\u062A\u0641 \u0627\u0644\u0623\u064A\u0633\u0631",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0628\u0637\u0646",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0645\u0639\u0635\u0645 \u0627\u0644\u0623\u064A\u0645\u0646",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0645\u0639\u0635\u0645 \u0627\u0644\u0623\u064A\u0633\u0631",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0639\u0642\u0628 (\u0627\u0644\u0643\u0639\u0628)",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0645\u0631\u0641\u0642",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0641\u062E\u0630",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0645\u063A\u0644\u0642 1.5 \u062A\u0633\u0644\u0627 \u0644\u0644\u063A\u062F\u0629 \u0627\u0644\u0646\u062E\u0627\u0645\u064A\u0629",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0643\u062A\u0641 \u0627\u0644\u0623\u064A\u0645\u0646",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u064A\u062F \u0627\u0644\u064A\u0645\u0646\u0649",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0631\u0643\u0628\u0629 \u0627\u0644\u064A\u0645\u0646\u0649",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0631\u0643\u0628\u0629 \u0627\u0644\u064A\u0633\u0631\u0649",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0639\u0645\u0648\u062F \u0627\u0644\u0631\u0642\u0628\u064A",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0643\u0627\u062D\u0644 \u0627\u0644\u0623\u064A\u0633\u0631",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0643\u0627\u062D\u0644 \u0627\u0644\u0623\u064A\u0645\u0646",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0639\u0645\u0648\u062F \u0627\u0644\u0638\u0647\u0631\u064A",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u062D\u0648\u0636",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u062F\u0645\u0627\u063A",
                            "\u0631\u0646\u064A\u0646 \u0645\u063A\u0646\u0627\u0637\u064A\u0633\u064A \u0644\u0644\u0639\u0645\u0648\u062F \u0627\u0644\u0641\u0642\u0631\u064A"
                        );
                        // معاملة واحدة بدل fsync لكل إدخال
                        ServerManager.inTransaction(() -> {
                            for (String name : seed) {
                                try { dao.insert(name); } catch (SQLException ignored) { }
                            }
                        });
                    }
                    return dao.getAll();
                }
            }

            @Override
            protected void done() {
                try {
                    txtImageName.setItems(get());
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0623\u0646\u0648\u0627\u0639 \u0627\u0644\u0635\u0648\u0631", ex);
                }
            }
        }.execute();
    }

    // ==================== LOAD DOCTOR CENTERS ====================
    /**
     * خارج خيط الواجهة: البذر أول مرة يكتب مئات الصفوف، وقفل قاعدة البيانات
     * قد يكون مشغولاً بطلب عميل. تنفيذه على الـ EDT كان يُجمّد فتح النافذة.
     */
    private void loadDoctorCenters() {
        new SwingWorker<java.util.List<String>, Void>() {
            @Override
            protected java.util.List<String> doInBackground() throws Exception {
                com.server.xray.clinic.database.dao.DoctorCenterDAO dao = ServerManager.getDoctorCenterDAO();
                synchronized (ServerManager.getDatabaseLock()) {
                    if (dao.count() == 0) {
                        java.util.List<String> seed = java.util.Arrays.asList(
                            "\u0645\u062D\u0645\u062F \u0642\u0627\u0636\u064A",
                            "\u0645\u062D\u0645\u062F \u0633\u0648\u0627\u0633",
                            "\u0623\u062D\u0645\u062F \u0631\u064A\u062D\u0627\u0648\u064A",
                            "\u0645\u062D\u0645\u062F \u062D\u0643\u0645\u062A \u0636\u0627\u0634\u0648\u0627\u0644\u064A",
                            "\u0647\u0627\u0646\u064A \u0639\u0628\u062F \u0627\u0644\u0646\u0648\u0631",
                            "\u0643\u0646\u062F\u0629 \u0639\u0628\u062F \u0627\u0644\u0646\u0648\u0631",
                            "\u0648\u0644\u064A\u062F \u0639\u0628\u062F \u0627\u0644\u0646\u0648\u0631",
                            "\u0645\u0627\u0632\u0646 \u062D\u0628\u064A\u0628",
                            "\u062C\u0644\u0627\u0644 \u0622\u0634\u062C\u064A",
                            "\u0632\u0627\u0647\u0631 \u0622\u0634\u062C\u064A",
                            "\u0645\u062C\u062F\u064A \u0646\u0635\u0631 \u0627\u0644\u0644\u0647",
                            "\u0645\u062C\u062F\u064A \u062E\u0627\u0646\u062C\u064A",
                            "\u0632\u0627\u0647\u0631 \u0627\u0644\u062E\u0644\u0641",
                            "\u0633\u0644\u0627\u0645 \u0627\u0644\u062E\u0644\u0641",
                            "\u0631\u0632\u0642 \u0627\u0644\u0644\u0647 \u0645\u0627\u0644\u0648",
                            "\u064A\u0648\u0633\u0641 \u062D\u0646\u0627",
                            "\u0623\u0646\u0637\u0648\u0627\u0646 \u062F\u0628\u0633",
                            "\u0623\u0646\u0637\u0648\u0627\u0646 \u062A\u0648\u0645\u0627",
                            "\u0623\u0646\u0637\u0648\u0627\u0646 \u0639\u062A\u0629",
                            "\u0623\u0646\u0637\u0648\u0627\u0646 \u062C\u0628\u0648\u0631",
                            "\u064A\u0648\u0633\u0641 \u062D\u0627\u062C \u0642\u0627\u0633\u0645",
                            "\u0646\u0648\u0631 \u0639\u0643\u0634",
                            "\u0639\u0632\u064A\u0632\u0629 \u0627\u0644\u0639\u0645\u0631",
                            "\u0623\u062D\u0645\u062F \u0641\u0627\u0639\u0648\u0631",
                            "\u0645\u062D\u0645\u0648\u062F \u0641\u0627\u0639\u0648\u0631",
                            "\u0639\u0628\u062F \u0627\u0644\u0645\u062D\u0645\u062F",
                            "\u0623\u062D\u0645\u062F \u0642\u0647\u0648\u062A\u064A\u0629",
                            "\u0639\u0628\u062F \u0627\u0644\u0643\u0631\u064A\u0645 \u0642\u0646\u0648\u0627\u062A\u064A",
                            "\u0639\u0632\u0627\u0645 \u0642\u0648\u0627\u0633",
                            "\u062C\u0648\u0631\u062C \u0628\u064A\u0637\u0627\u0631",
                            "\u062C\u0648\u0631\u062C \u0632\u062D\u0644\u0627\u0646\u064A",
                            "\u0647\u0645\u0627\u0645 \u0633\u0643\u0631",
                            "\u0645\u0638\u0647\u0631 \u0634\u0639\u064A\u0627",
                            "\u0645\u0639\u0646 \u062E\u0632\u0648\u0645",
                            "\u0631\u0627\u063A\u0628 \u062A\u0641\u0627\u062D\u0629",
                            "\u0645\u062D\u0645\u062F \u0633\u0631\u0627\u0647 \u063A\u0628\u0627\u0631\u064A",
                            "\u0623\u062D\u0645\u062F \u0627\u0644\u0639\u064A\u0633\u0649",
                            "\u0628\u0627\u0633\u0644 \u0645\u0646\u064A\u0631 \u0633\u0644\u064A\u0645\u0627\u0646",
                            "\u0646\u0647\u0649 \u0637\u0648\u0628\u0627\u0644",
                            "\u0645\u062D\u0645\u062F \u0628\u0633\u0627\u0645 \u062D\u0627\u064A\u0643",
                            "\u062A\u0648\u0641\u064A\u0642 \u063A\u0632\u0627\u0644 \u0623\u0633\u0648\u062F",
                            "\u0631\u064A\u0645 \u062E\u0631\u0645\u0648\u0634",
                            "\u0645\u064A\u0633 \u0627\u0644\u0642\u0627\u0633\u0645",
                            "\u0631\u0627\u0646\u064A\u0629 \u0644\u0637\u0641\u064A",
                            "\u0641\u064A\u0641\u064A\u0627\u0646 \u0641\u0642\u0633",
                            "\u0641\u064A \u0627\u0644\u0647\u064A\u0626\u0629 \u0627\u0644\u064A\u0633\u0648\u0639\u064A\u0629 \u0644\u062E\u062F\u0645\u0629 \u0627\u0644\u0644\u0627\u062C\u0626\u064A\u0646",
                            "\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0646\u0648\u0631 \u0627\u0644\u0627\u062D\u0633\u0627\u0646",
                            "\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0642\u0631\u0647 \u0643\u0648\u0632\u064A\u0627\u0646",
                            "\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0627\u0644\u0646\u0639\u0645\u0629 \u0627\u0644\u0634\u0627\u0641\u064A\u0629",
                            "\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0645\u0627\u0631 \u0623\u0641\u0631\u0627\u0645",
                            "\u0641\u064A \u0645\u0633\u062A\u0648\u0635\u0641 \u0623\u0628\u0646\u0627\u0621 \u0627\u0644\u0643\u0644\u0645\u0629",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0644\u0628\u064A\u0627\u0646",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0641\u0627\u0639\u0648\u0631",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0644\u0633\u0644\u0627\u0645",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0644\u062C\u0627\u0628\u0631\u064A\u0629",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0633\u0644\u0648\u0645",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0646\u0637\u0648\u0646\u064A\u0627\u0646",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0645\u0638\u0644\u0648\u0645\u064A\u0627\u0646",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0632\u0627\u0647\u064A \u0623\u0632\u0631\u0642",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u0627\u0644\u0634\u0647\u0628\u0627\u0621",
                            "\u0641\u064A \u0627\u0644\u0645\u0634\u0641\u0649 \u0627\u0644\u0633\u0648\u0631\u064A",
                            "\u0641\u064A \u0645\u0634\u0641\u0649 \u062D\u0644\u0628",
                            "\u0647\u0646\u0627\u0621 \u0627\u0644\u0645\u062D\u0645\u062F",
                            "\u0628\u0627\u0633\u0644 \u0628\u064A\u0636\u0627",
                            "\u0646\u0628\u064A\u0644 \u0627\u0646\u0637\u0627\u0643\u064A",
                            "\u063A\u0627\u062F\u0629 \u0631\u0633\u062A\u0645 \u0633\u0644\u064A\u0645",
                            "\u0645\u0646\u0630\u0631 \u0634\u0643\u0648\u0631",
                            "\u0641\u0627\u062F\u064A \u0634\u0643\u0648\u0631",
                            "\u064A\u0627\u0633\u0631 \u0639\u064A\u062F\u0648",
                            "\u0645\u062D\u0645\u062F \u0645\u0639\u0646 \u0627\u0644\u0632\u0639\u064A\u0645",
                            "\u0623\u0645\u062C\u062F \u0639\u0628\u062F \u0627\u0644\u062D\u064A",
                            "\u0645\u062D\u0645\u062F \u0634\u0627\u0634\u0648",
                            "\u063A\u0632\u0648\u0627\u0646 \u062D\u0645\u064A\u062F\u0629",
                            "\u0637\u0627\u0644\u0628 \u062D\u0645\u064A\u062F\u0629",
                            "\u0639\u0628\u062F \u0627\u0644\u0642\u0627\u062F\u0631 \u0628\u064A\u0637\u0627\u0631",
                            "\u0633\u0645\u064A\u0631 \u0628\u064A\u0628\u064A",
                            "\u062C\u0645\u0627\u0644 \u0627\u0644\u0639\u0631\u064A\u0627\u0646",
                            "\u0623\u064A\u0648\u0628 \u0639\u0644\u064A",
                            "\u0634\u064A\u0627\u0631 \u0645\u0635\u0637\u0641\u0649",
                            "\u0641\u0631\u062C \u0623\u064A\u063A\u0648",
                            "\u0647\u0648\u0627\u0646\u064A\u0633 \u0628\u0627\u0631\u0637\u0627\u0645\u064A\u0627\u0646",
                            "\u0645\u062D\u0645\u062F \u0631\u0627\u0645\u064A \u062D\u0627\u064A\u0643",
                            "\u0645\u062D\u0645\u0648\u062F \u0642\u0637\u0627\u0639",
                            "\u0637\u0627\u0631\u0642 \u062F\u0639\u0627\u0633",
                            "\u0623\u0633\u0627\u0645\u0629 \u0646\u0627\u0637\u0648\u0631",
                            "\u0639\u0628\u062F \u0627\u0644\u0641\u062A\u0627\u062D \u0634\u0648\u064A\u062D\u0646\u0629",
                            "\u0627\u0633\u0645\u0627\u0639\u064A\u0644 \u0627\u0644\u0634\u064A\u062E",
                            "\u0627\u0633\u0645\u0627\u0639\u064A\u0644 \u0631\u062D\u0645\u0648\u0646",
                            "\u062C\u0648\u0631\u062C \u062E\u064A\u0627\u0637",
                            "\u064A\u0627\u0633\u0631 \u0643\u0646\u064A\u0641\u0627\u062A\u064A",
                            "\u0623\u062D\u0645\u062F \u062E\u0631\u0628\u0648\u0637\u0644\u064A",
                            "\u0623\u062D\u0645\u062F \u0628\u064A\u0631\u0647 \u062C\u0643\u0644\u064A",
                            "\u0623\u062D\u0645\u062F \u0645\u062E\u0644\u0635 \u0635\u0628\u0627\u063A",
                            "\u0639\u0645\u0627\u0631 \u0645\u0644\u0642\u064A",
                            "\u0645\u062D\u0645\u062F \u0639\u0627\u0634\u0648\u0631",
                            "\u0631\u0627\u0645\u0627 \u0623\u0645\u0627\u0646\u0629",
                            "\u0637\u0627\u0644\u0628 \u0623\u0634\u0642\u0631",
                            "\u0645\u062D\u0645\u062F \u0637\u0627\u0647\u0631 \u0641\u0631\u0641\u0648\u0637\u064A",
                            "\u0623\u062D\u0645\u062F \u0646\u0627\u0635\u0631",
                            "\u0631\u0627\u0648\u064A\u0629 \u0627\u0644\u062D\u0633\u064A\u0646",
                            "\u0639\u0645\u0631 \u0633\u0631\u062F\u0627\u0646\u064A",
                            "\u0633\u0627\u0645\u0631 \u0646\u0633\u0637\u0647",
                            "\u0641\u0631\u0627\u0633 \u0633\u0644\u0637\u0627\u0646",
                            "\u0641\u0631\u0627\u0633 \u062F\u0647\u064A\u0645\u0634",
                            "\u0623\u062F\u0647\u0645 \u0645\u0633\u0644\u0645",
                            "\u0631\u0647\u0641 \u062A\u0631\u0643\u0645\u0627\u0646\u064A"
                        );
                        // معاملة واحدة بدل fsync لكل إدخال
                        ServerManager.inTransaction(() -> {
                            for (String name : seed) {
                                try { dao.insert(name); } catch (SQLException ignored) { }
                            }
                        });
                    }
                    return dao.getAll();
                }
            }

            @Override
            protected void done() {
                try {
                    txtDoctorCenter.setItems(get());
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0623\u0646\u0648\u0627\u0639 \u0627\u0644\u0623\u0637\u0628\u0627\u0621/\u0627\u0644\u0645\u0631\u0627\u0643\u0632", ex);
                }
            }
        }.execute();
    }

    private String[] loadList(String category, String[] fallback) {
        try {
            java.util.List<String> items;
            synchronized (ServerManager.getDatabaseLock()) {
                items = ServerManager.getLookupDAO(category).getAll();
            }
            if (items != null && !items.isEmpty()) return items.toArray(new String[0]);
        } catch (Exception ignored) {}
        return fallback;
    }

    // ==================== LOAD EXISTING IMAGES ====================
    private void loadExistingImages() {
        new SwingWorker<List<XrayImage>, Void>() {
            @Override
            protected List<XrayImage> doInBackground() throws Exception {
                synchronized (ServerManager.getDatabaseLock()) {
                    // صور اليوم كلها: بعد فصل الزيارات حسب نوع الفحص صارت صور
                    // الجلسة الواحدة موزّعة على عدة زيارات، والتحميل بالزيارة
                    // وحدها كان يُخفي ما سبق فتُعاد الصور ويُحاسَب المريض مرتين.
                    return xrayImageDAO.getByPatientDayOfVisit(visitId);
                }
            }

            @Override
            protected void done() {
                try {
                    List<XrayImage> existing = get();
                    if (existing != null) {
                        tempImages.addAll(existing);
                        for (XrayImage img : existing) {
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
                } catch (Exception ex) {
                    logger.error("\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0627\u0644\u0635\u0648\u0631", ex);
                }
            }
        }.execute();
    }
}
