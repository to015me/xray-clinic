package com.client.xray.clinic.views.dialogs;

import com.client.xray.clinic.models.Patient;
import com.client.xray.clinic.models.Visit;
import com.client.xray.clinic.models.XrayImage;
import com.client.xray.clinic.network.ClientManager;
import com.client.xray.clinic.utils.Colors;
import com.client.xray.clinic.utils.PdfReportGenerator;
import com.client.xray.clinic.utils.ReportMarkup;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.io.File;

public class MedicalReportDialog extends JDialog {

    private Patient patient;
    private int visitId;
    private String reportType;
    private JTextPane txtReport;
    private JComboBox<Integer> fontSizeCombo;
    private JComboBox<String> fontCombo;
    private JToggleButton btnBold;
    private JToggleButton btnUnderline;
    private JToggleButton btnAlignRight;
    private JToggleButton btnAlignCenter;
    private JToggleButton btnAlignLeft;
    private JToggleButton btnDirection;
    private Style defaultStyle;
    private ClientManager clientManager;
    private String doctorName = "";
    private String visitDate = "";
    private boolean sizeSyncGuard;

    private static final java.util.prefs.Preferences PREFS =
        java.util.prefs.Preferences.userRoot().node("XrayClinic/Client");
    private static final String KEY_FONT_SIZE = "reportFontSize";
    private static final int[] SIZE_OPTIONS = {9, 10, 11, 12, 13, 14, 16, 18};

    public MedicalReportDialog(JFrame parent, Patient patient, int visitId, String reportType) {
        super(parent, "\u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0627\u0644\u0637\u0628\u064A\u0639\u064A", true);
        this.patient = patient;
        this.visitId = visitId;
        this.reportType = reportType;
        this.clientManager = ClientManager.getInstance();

        setSize(700, 550);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        buildUI();
        loadExistingReport();
    }

    /**
     * أُغلقت النافذة — الردود المتأخرة تُهمل. (isDisplayable لا يصلح: يكون خطأً
     * أيضاً قبل أول ظهور، فيُهمل ردّ تحميلٍ وصل قبل setVisible.)
     */
    private volatile boolean closed;

    @Override
    public void dispose() {
        closed = true;
        super.dispose();
    }

    private void buildUI() {
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(new EmptyBorder(15, 15, 15, 15));
        mainPanel.setBackground(Colors.BG_MAIN);
        mainPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        mainPanel.add(createHeaderPanel(), BorderLayout.NORTH);
        mainPanel.add(createReportPanel(), BorderLayout.CENTER);
        mainPanel.add(createBottomPanel(), BorderLayout.SOUTH);

        setContentPane(mainPanel);
    }

    private JPanel createHeaderPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Colors.BORDER, 1),
            new EmptyBorder(12, 18, 12, 18)
        ));
        panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(2, 15, 2, 15);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;

        String ageStr = "";
        if (patient.getBirthDate() != null) {
            ageStr = patient.getBirthDate();
            String ageText = patient.getAgeText();
            if (!ageText.isEmpty()) ageStr += " (" + ageText + ")";
        }

        gbc.gridx = 0; gbc.gridy = 0;
        panel.add(createInfoLine("\u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064A\u0636:", patient.getPatientName()), gbc);
        gbc.gridx = 1;
        panel.add(createInfoLine("\u0627\u0633\u0645 \u0627\u0644\u0623\u0628:", patient.getFatherName()), gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(createInfoLine("\u0627\u0633\u0645 \u0627\u0644\u0623\u0645:", patient.getMotherName()), gbc);
        gbc.gridx = 1;
        panel.add(createInfoLine("\u062A\u0627\u0631\u064A\u062E \u0627\u0644\u0645\u064A\u0644\u0627\u062F / \u0627\u0644\u0639\u0645\u0631:", ageStr), gbc);

        gbc.gridx = 0; gbc.gridy = 2;
        gbc.gridwidth = 2;
        JLabel lblType = new JLabel("\u0646\u0648\u0639 \u0627\u0644\u062A\u0642\u0631\u064A\u0631: " + reportType);
        lblType.setFont(new Font("Segoe UI", Font.BOLD, 14));
        lblType.setForeground(reportType != null && reportType.contains("\u0637\u0628\u064A\u0639\u064A") ? Colors.SUCCESS : Colors.ERROR);
        lblType.setHorizontalAlignment(SwingConstants.RIGHT);
        panel.add(lblType, gbc);

        return panel;
    }

    private JLabel createInfoLine(String label, String value) {
        JLabel lbl = new JLabel("<html><b>" + label + "</b> " + (value != null ? value : "") + "</html>");
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        lbl.setForeground(Colors.TEXT_PRIMARY);
        return lbl;
    }

    private JPanel createReportPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setOpaque(false);

        JPanel titleBar = new JPanel(new BorderLayout(5, 0));
        titleBar.setOpaque(false);
        titleBar.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel lblTitle = new JLabel("\u0646\u0635 \u0627\u0644\u062A\u0642\u0631\u064A\u0631:");
        lblTitle.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblTitle.setForeground(Colors.TEXT_PRIMARY);
        lblTitle.setHorizontalAlignment(SwingConstants.RIGHT);

        JPanel sizePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        sizePanel.setOpaque(false);
        sizePanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel lblSize = new JLabel("\u062D\u062C\u0645 \u0627\u0644\u062E\u0637:");
        lblSize.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        lblSize.setForeground(Colors.TEXT_PRIMARY);

        txtReport = new JTextPane();
        txtReport.setEditorKit(new WrapEditorKit());
        txtReport.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        txtReport.setBackground(Color.WHITE);
        txtReport.setBorder(new EmptyBorder(5, 5, 5, 5));

        Style defaultStyle = txtReport.addStyle("defaultStyle", null);
        this.defaultStyle = defaultStyle;
        StyleConstants.setFontFamily(defaultStyle, "Segoe UI");
        StyleConstants.setFontSize(defaultStyle, 14);
        StyleConstants.setForeground(defaultStyle, Color.BLACK);
        StyleConstants.setAlignment(defaultStyle, StyleConstants.ALIGN_RIGHT);
        txtReport.setLogicalStyle(defaultStyle);

        fontSizeCombo = new JComboBox<>(new Integer[]{9, 10, 11, 12, 13, 14, 16, 18});
        fontSizeCombo.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        fontSizeCombo.setFocusable(false);
        fontSizeCombo.addActionListener(e -> {
            Integer size = (Integer) fontSizeCombo.getSelectedItem();
            if (size == null || txtReport.getStyledDocument() == null) return;
            MutableAttributeSet input = txtReport.getInputAttributes();
            StyleConstants.setFontSize(input, size);
            if (!sizeSyncGuard) {
                int selStart = txtReport.getSelectionStart();
                int selEnd = txtReport.getSelectionEnd();
                if (selStart != selEnd) {
                    MutableAttributeSet attrs = new SimpleAttributeSet(txtReport.getCharacterAttributes());
                    StyleConstants.setFontSize(attrs, size);
                    txtReport.getStyledDocument().setCharacterAttributes(selStart, selEnd - selStart, attrs, true);
                }
                PREFS.putInt(KEY_FONT_SIZE, size);
            }
            StyleConstants.setFontSize(defaultStyle, size);
            txtReport.setLogicalStyle(defaultStyle);
            txtReport.repaint();
        });
        setFontSizeComboValue(lastUsedFontSize());

        // خطوط فقط تدعم أشكال الحروف العربية المشكّلة حتى تظهر في ملف الـ PDF
        fontCombo = new JComboBox<>(new String[]{
            "Segoe UI", "Arial", "Times New Roman", "Tahoma",
            "Calibri", "Courier New", "Cambria", "Dubai",
            "Traditional Arabic", "Sakkal Majalla"
        });
        fontCombo.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        fontCombo.setFocusable(false);
        fontCombo.setPreferredSize(new Dimension(150, 24));
        fontCombo.setSelectedItem("Segoe UI");
        fontCombo.addActionListener(e -> {
            String font = (String) fontCombo.getSelectedItem();
            if (font == null || txtReport.getStyledDocument() == null) return;
            MutableAttributeSet input = txtReport.getInputAttributes();
            StyleConstants.setFontFamily(input, font);
            int selStart = txtReport.getSelectionStart();
            int selEnd = txtReport.getSelectionEnd();
            if (selStart != selEnd) {
                MutableAttributeSet attrs = new SimpleAttributeSet(txtReport.getCharacterAttributes());
                StyleConstants.setFontFamily(attrs, font);
                txtReport.getStyledDocument().setCharacterAttributes(selStart, selEnd - selStart, attrs, true);
            }
            StyleConstants.setFontFamily(defaultStyle, font);
            txtReport.setLogicalStyle(defaultStyle);
            txtReport.repaint();
        });

        btnBold = new JToggleButton("B");
        btnBold.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnBold.setToolTipText("تغليظ (Ctrl+B)");
        btnBold.setFocusable(false);
        btnBold.setPreferredSize(new Dimension(34, 24));
        btnBold.addActionListener(e -> {
            new StyledEditorKit.BoldAction().actionPerformed(
                new ActionEvent(btnBold, ActionEvent.ACTION_PERFORMED, "bold"));
        });

        btnUnderline = new JToggleButton("U");
        btnUnderline.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnUnderline.setToolTipText("\u062A\u0633\u0637\u064A\u0631 (Ctrl+U)");
        btnUnderline.setFocusable(false);
        btnUnderline.setPreferredSize(new Dimension(34, 24));
        btnUnderline.addActionListener(e -> {
            new StyledEditorKit.UnderlineAction().actionPerformed(
                new ActionEvent(btnUnderline, ActionEvent.ACTION_PERFORMED, "underline"));
        });

        btnAlignRight = new JToggleButton("R");
        btnAlignRight.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnAlignRight.setToolTipText("\u0645\u062d\u0627\u0630\u0627\u0629 \u064a\u0645\u064a\u0646 (Ctrl+R)");
        btnAlignRight.setFocusable(false);
        btnAlignRight.setPreferredSize(new Dimension(34, 24));
        btnAlignRight.addActionListener(e -> applyAlignment(StyleConstants.ALIGN_RIGHT));

        btnAlignCenter = new JToggleButton("C");
        btnAlignCenter.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnAlignCenter.setToolTipText("\u0645\u062d\u0627\u0630\u0627\u0629 \u0648\u0633\u0637 (Ctrl+E)");
        btnAlignCenter.setFocusable(false);
        btnAlignCenter.setPreferredSize(new Dimension(34, 24));
        btnAlignCenter.addActionListener(e -> applyAlignment(StyleConstants.ALIGN_CENTER));

        btnAlignLeft = new JToggleButton("L");
        btnAlignLeft.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnAlignLeft.setToolTipText("\u0645\u062D\u0627\u0630\u0627\u0629 \u064a\u0633\u0627\u0631 (Ctrl+L)");
        btnAlignLeft.setFocusable(false);
        btnAlignLeft.setPreferredSize(new Dimension(34, 24));
        btnAlignLeft.addActionListener(e -> applyAlignment(StyleConstants.ALIGN_LEFT));

        btnDirection = new JToggleButton("RTL/LTR");
        btnDirection.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnDirection.setToolTipText("\u062A\u0628\u062F\u064A\u0644 \u062C\u0647\u0629 \u0627\u0644\u0643\u062A\u0627\u0628\u0629 \u064A\u0645\u064A\u0646 \u2013 \u064A\u0633\u0627\u0631 (Ctrl+D)");
        btnDirection.setFocusable(false);
        btnDirection.setPreferredSize(new Dimension(84, 24));
        btnDirection.setBackground(Colors.PRIMARY);
        btnDirection.setForeground(Color.WHITE);
        btnDirection.setContentAreaFilled(true);
        btnDirection.setOpaque(true);
        btnDirection.setBorderPainted(true);
        btnDirection.setSelected(false);
        btnDirection.addActionListener(e -> applyDirection(btnDirection.isSelected()));

        ButtonGroup alignGroup = new ButtonGroup();
        alignGroup.add(btnAlignRight);
        alignGroup.add(btnAlignCenter);
        alignGroup.add(btnAlignLeft);
        btnAlignRight.setSelected(true);

        txtReport.getInputMap().put(KeyStroke.getKeyStroke("control B"), "bold");
        txtReport.getActionMap().put("bold", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                new StyledEditorKit.BoldAction().actionPerformed(
                    new ActionEvent(txtReport, ActionEvent.ACTION_PERFORMED, "bold"));
                btnBold.setSelected(StyleConstants.isBold(txtReport.getCharacterAttributes()));
            }
        });

        txtReport.getInputMap().put(KeyStroke.getKeyStroke("control U"), "underline");
        txtReport.getActionMap().put("underline", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                new StyledEditorKit.UnderlineAction().actionPerformed(
                    new ActionEvent(txtReport, ActionEvent.ACTION_PERFORMED, "underline"));
                btnUnderline.setSelected(StyleConstants.isUnderline(txtReport.getCharacterAttributes()));
            }
        });

        txtReport.getInputMap().put(KeyStroke.getKeyStroke("control R"), "alignRight");
        txtReport.getActionMap().put("alignRight", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                applyAlignment(StyleConstants.ALIGN_RIGHT);
            }
        });
        txtReport.getInputMap().put(KeyStroke.getKeyStroke("control E"), "alignCenter");
        txtReport.getActionMap().put("alignCenter", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                applyAlignment(StyleConstants.ALIGN_CENTER);
            }
        });
        txtReport.getInputMap().put(KeyStroke.getKeyStroke("control L"), "alignLeft");
        txtReport.getActionMap().put("alignLeft", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                applyAlignment(StyleConstants.ALIGN_LEFT);
            }
        });
        txtReport.getInputMap().put(KeyStroke.getKeyStroke("control D"), "toggleDirection");
        txtReport.getActionMap().put("toggleDirection", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                btnDirection.setSelected(!btnDirection.isSelected());
                applyDirection(btnDirection.isSelected());
            }
        });

        txtReport.addCaretListener(e -> {
            if (btnBold != null) {
                btnBold.setSelected(
                    StyleConstants.isBold(txtReport.getCharacterAttributes()));
            }
            if (btnUnderline != null) {
                btnUnderline.setSelected(
                    StyleConstants.isUnderline(txtReport.getCharacterAttributes()));
            }
            if (btnAlignRight != null) {
                int align = StyleConstants.getAlignment(txtReport.getParagraphAttributes());
                btnAlignRight.setSelected(align == StyleConstants.ALIGN_RIGHT);
                btnAlignCenter.setSelected(align == StyleConstants.ALIGN_CENTER);
                btnAlignLeft.setSelected(align == StyleConstants.ALIGN_LEFT);
            }
            if (fontSizeCombo != null) {
                StyledDocument doc = txtReport.getStyledDocument();
                int caret = Math.min(Math.max(txtReport.getCaretPosition(), 0), doc.getLength());
                AttributeSet ls = doc.getLogicalStyle(caret);
                int logical = ls != null ? StyleConstants.getFontSize(ls) : -1;
                int resolved = Math.round(StyleConstants.getFontSize(txtReport.getCharacterAttributes()));
                if (resolved > 0 && resolved != logical && containsComboValue(resolved)) {
                    Object cur = fontSizeCombo.getSelectedItem();
                    if (cur == null || !Integer.valueOf(resolved).equals(cur)) {
                        setFontSizeComboValue(resolved);
                    }
                }
            }
            if (fontCombo != null) {
                String fn = StyleConstants.getFontFamily(txtReport.getCharacterAttributes());
                Object curFont = fontCombo.getSelectedItem();
                if (curFont == null || !fn.equals(curFont)) {
                    fontCombo.setSelectedItem(fn);
                }
            }
        });

        sizePanel.add(fontCombo);
        sizePanel.add(lblSize);
        sizePanel.add(fontSizeCombo);
        sizePanel.add(btnBold);
        sizePanel.add(btnUnderline);
        sizePanel.add(btnAlignRight);
        sizePanel.add(btnAlignCenter);
        sizePanel.add(btnAlignLeft);
        sizePanel.add(btnDirection);

        titleBar.add(lblTitle, BorderLayout.WEST);
        titleBar.add(sizePanel, BorderLayout.EAST);

        JScrollPane scroll = new JScrollPane(txtReport);
        scroll.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        scroll.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        scroll.getViewport().setBackground(Color.WHITE);

        panel.add(titleBar, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createBottomPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 10));
        panel.setOpaque(false);
        panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JButton btnSave = new JButton("\u062D\u0641\u0638 \u0627\u0644\u062A\u0642\u0631\u064A\u0631");
        btnSave.setBackground(Colors.SUCCESS);
        btnSave.setForeground(Color.WHITE);
        btnSave.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnSave.setFocusable(false);
        btnSave.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JButton btnTemplate = new JButton("\u0642\u0627\u0644\u0628 \u062C\u0627\u0647\u0632");
        btnTemplate.setBackground(Colors.PRIMARY);
        btnTemplate.setForeground(Color.WHITE);
        btnTemplate.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnTemplate.setFocusable(false);
        btnTemplate.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JButton btnPrint = new JButton("\u0637\u0628\u0627\u0639\u0629 \u0627\u0644\u062A\u0642\u0631\u064A\u0631");
        btnPrint.setBackground(Colors.PRIMARY);
        btnPrint.setForeground(Color.WHITE);
        btnPrint.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnPrint.setFocusable(false);
        btnPrint.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JButton btnPdf = new JButton("PDF \u062D\u0641\u0638");
        btnPdf.setBackground(new Color(211, 47, 47));
        btnPdf.setForeground(Color.WHITE);
        btnPdf.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnPdf.setFocusable(false);
        btnPdf.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JButton btnClose = new JButton("\u0625\u063A\u0644\u0627\u0642");
        btnClose.setBackground(new Color(100, 100, 100));
        btnClose.setForeground(Color.WHITE);
        btnClose.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnClose.setFocusable(false);
        btnClose.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        btnSave.addActionListener(e -> saveReport());
        btnTemplate.addActionListener(e -> openTemplateSelection());
        btnPrint.addActionListener(e -> printReport());
        btnPdf.addActionListener(e -> saveAsPdf());
        btnClose.addActionListener(e -> dispose());

        panel.add(btnSave);
        panel.add(btnTemplate);
        panel.add(btnPrint);
        panel.add(btnPdf);
        panel.add(btnClose);
        return panel;
    }

    private void openTemplateSelection() {
        TemplateSelectionDialog dlg = new TemplateSelectionDialog(this, reportType);
        dlg.setVisible(true);
        String content = dlg.getSelectedContent();
        if (content != null && !content.isEmpty()) {
            String current = textToMarkup().trim();
            if (current.isEmpty()) {
                int fs = ReportMarkup.applyTo(txtReport, content);
                if (fs > 0) setFontSizeComboValue(fs);
            } else {
                ReportMarkup.applyTo(txtReport, current + "\n\n" + ReportMarkup.removeSizeMarker(content));
            }
        }
    }

    /**
     * يحمّل تقرير هذه الزيارة وطبيبها.
     *
     * الردود موجّهة (request/requestId): كان المستمع العام يقبل أول GET_REPORT يصل،
     * ولوحة الزيارات ترسل الأمر نفسه عند كل إعادة تحميل — فقد يظهر في المحرر تقرير
     * مريض آخر، ويُحفظ فوق تقرير هذا المريض إن ضغط الطبيب «حفظ».
     */
    private void loadExistingReport() {
        clientManager.getReport(visitId, reply -> SwingUtilities.invokeLater(() -> {
            if (closed || !reply.isSuccess()) return;
            String data = reply.getData();
            if (data == null || data.isEmpty() || "null".equals(data)) return;
            // دفاع إضافي: السيرفر يعيد رقم الزيارة مع التقرير
            com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(data).getAsJsonObject();
            if (obj.has("visitId") && obj.get("visitId").getAsInt() != visitId) {
                com.client.xray.clinic.utils.Logger.getInstance().warning("أُهمل تقرير لزيارة أخرى: " + obj.get("visitId").getAsInt());
                return;
            }
            Visit visit = ClientManager.parseVisit(data);
            if (visit == null) return;
            if (visit.getReportContent() != null && !visit.getReportContent().trim().isEmpty()) {
                int fs = ReportMarkup.applyTo(txtReport, visit.getReportContent());
                if (fs > 0) setFontSizeComboValue(fs);
                syncDirectionButton();
            }
            if (visit.getVisitDate() != null && !visit.getVisitDate().isEmpty()) {
                visitDate = visit.getVisitDate();
            }
        }));

        clientManager.getXraysByVisit(visitId, reply -> SwingUtilities.invokeLater(() -> {
            if (closed || !reply.isSuccess() || reply.getData() == null) return;
            java.util.List<XrayImage> imgs = ClientManager.parseXrayImagesList(reply.getData());
            if (imgs != null && !imgs.isEmpty() && imgs.get(0).getDoctorName() != null
                    && !imgs.get(0).getDoctorName().trim().isEmpty()) {
                doctorName = imgs.get(0).getDoctorName();
            }
        }));
    }

    private void saveReport() {
        String content = textToMarkup().trim();
        if (ReportMarkup.plainText(content).trim().isEmpty()) {
            int choice = JOptionPane.showConfirmDialog(this,
                "\u0627\u0644\u0645\u062D\u062A\u0648\u0649 \u0641\u0627\u0631\u063A. \u0647\u0644 \u062A\u0631\u064A\u062F \u062D\u0641\u0638 \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0628\u062F\u0648\u0646 \u0646\u0635\u061F",
                "\u062A\u0623\u0643\u064A\u062F \u0627\u0644\u062D\u0641\u0638",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (choice != JOptionPane.YES_OPTION) return;
        }

        // \u0631\u062F \u0645\u0648\u062C\u0651\u0647: ERROR \u0645\u0646 \u0637\u0644\u0628 \u0646\u0627\u0641\u0630\u0629 \u0623\u062E\u0631\u0649 \u0643\u0627\u0646 \u064A\u064F\u0639\u0631\u0636 \u00AB\u0641\u0634\u0644 \u062D\u0641\u0638 \u0627\u0644\u062A\u0642\u0631\u064A\u0631\u00BB \u0648\u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0645\u062D\u0641\u0648\u0638\u060C
        // \u0648 SAVE_REPORT \u0645\u0646 \u0646\u0627\u0641\u0630\u0629 \u0623\u062E\u0631\u0649 \u0643\u0627\u0646 \u064A\u064F\u0639\u0631\u0636 \u00AB\u062A\u0645 \u0627\u0644\u062D\u0641\u0638\u00BB \u0648\u0647\u0630\u0627 \u0627\u0644\u062D\u0641\u0638 \u0644\u0645 \u064A\u0646\u062A\u0647\u0650 \u0628\u0639\u062F
        clientManager.saveReport(visitId, reportType, content, reply -> SwingUtilities.invokeLater(() -> {
            if (reply.isSuccess()) {
                ModernDialog.showSuccess((JFrame) getOwner(), "\u062A\u0645 \u062D\u0641\u0638 \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0628\u0646\u062C\u0627\u062D");
            } else {
                ModernDialog.showError((JFrame) getOwner(), "\u0641\u0634\u0644 \u062D\u0641\u0638 \u0627\u0644\u062A\u0642\u0631\u064A\u0631: " + reply.getMessage());
            }
        }));
    }

    // ============ SAVE AS PDF ============

    private void saveAsPdf() {
        String content = textToMarkup().trim();
        if (ReportMarkup.plainText(content).trim().isEmpty()) {
            ModernDialog.showWarning((JFrame) getOwner(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u0625\u062F\u062E\u0627\u0644 \u0646\u0635 \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0623\u0648\u0644\u0627\u064B");
            return;
        }

        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("\u062D\u0641\u0638 \u0643\u0648\u062F PDF");
        fileChooser.setSelectedFile(new File(
            patient.getPatientName() + "_" + reportType + ".pdf"));

        javax.swing.filechooser.FileNameExtensionFilter pdfFilter =
            new javax.swing.filechooser.FileNameExtensionFilter("PDF Files", "pdf");
        fileChooser.setFileFilter(pdfFilter);

        int result = fileChooser.showSaveDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) return;

        File outputFile = fileChooser.getSelectedFile();
        if (!outputFile.getName().toLowerCase().endsWith(".pdf")) {
            outputFile = new File(outputFile.getAbsolutePath() + ".pdf");
        }

        try {
            File tempFile = PdfReportGenerator
                .generateMedicalReport(patient, reportType, content, doctorName, visitDate, getReportFontSize());
            java.nio.file.Files.copy(tempFile.toPath(), outputFile.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            tempFile.delete();
            ModernDialog.showSuccess((JFrame) getOwner(),
                "\u062A\u0645 \u062D\u0641\u0638 \u0627\u0644\u0645\u0644\u0641 \u0628\u0646\u062C\u0627\u062D:\n" + outputFile.getAbsolutePath());
        } catch (Exception ex) {
            ModernDialog.showError((JFrame) getOwner(),
                "\u0641\u0634\u0644 \u062D\u0641\u0638 \u0645\u0644\u0641 PDF: " + ex.getMessage());
        }
    }

    // ============ PRINT ============

    private File generateTempPdf() throws Exception {
        String content = textToMarkup().trim();
        return PdfReportGenerator
            .generateMedicalReport(patient, reportType, content, doctorName, visitDate, getReportFontSize());
    }

    private float getReportFontSize() {
        Integer size = (Integer) fontSizeCombo.getSelectedItem();
        return size != null ? size : 14;
    }

    private int lastUsedFontSize() {
        int saved = PREFS.getInt(KEY_FONT_SIZE, 14);
        int best = 14;
        int bestDiff = Integer.MAX_VALUE;
        for (int o : SIZE_OPTIONS) {
            int d = Math.abs(o - saved);
            if (d < bestDiff) {
                bestDiff = d;
                best = o;
            }
        }
        return best;
    }

    private boolean containsComboValue(int size) {
        for (int i = 0; i < fontSizeCombo.getItemCount(); i++) {
            Object o = fontSizeCombo.getItemAt(i);
            if (o instanceof Integer && (Integer) o == size) return true;
        }
        return false;
    }

    private void setFontSizeComboValue(int size) {
        sizeSyncGuard = true;
        try {
            fontSizeCombo.setSelectedItem(size);
        } finally {
            sizeSyncGuard = false;
        }
    }

    private String textToMarkup() {
        return ReportMarkup.toMarkup(txtReport.getStyledDocument(), (int) getReportFontSize(),
            btnDirection != null && btnDirection.isSelected());
    }

    private void applyDirection(boolean ltr) {
        txtReport.setComponentOrientation(ltr
            ? ComponentOrientation.LEFT_TO_RIGHT
            : ComponentOrientation.RIGHT_TO_LEFT);
        if (btnDirection != null) {
            btnDirection.setSelected(ltr);
            btnDirection.setText(ltr ? "\u064A\u0633\u0627\u0631 LTR" : "\u064A\u0645\u064A\u0646 RTL");
        }
        if (defaultStyle != null) {
            StyleConstants.setAlignment(defaultStyle,
                ltr ? StyleConstants.ALIGN_LEFT : StyleConstants.ALIGN_RIGHT);
        }
        applyAlignment(ltr ? StyleConstants.ALIGN_LEFT : StyleConstants.ALIGN_RIGHT);
    }

    private void syncDirectionButton() {
        if (btnDirection == null) return;
        boolean ltr = txtReport.getComponentOrientation().isLeftToRight();
        btnDirection.setSelected(ltr);
        btnDirection.setText(ltr ? "\u064A\u0633\u0627\u0631 LTR" : "\u064A\u0645\u064A\u0646 RTL");
    }

    private void applyAlignment(int align) {
        StyledDocument doc = txtReport.getStyledDocument();
        if (doc.getLength() == 0) return;
        int selStart = txtReport.getSelectionStart();
        int selEnd = txtReport.getSelectionEnd();
        if (selStart == selEnd) selEnd = selStart;
        int p0 = doc.getParagraphElement(Math.min(selStart, doc.getLength())).getStartOffset();
        int p1End = Math.max(selStart, Math.min(selEnd, doc.getLength()) - 1);
        int p1 = doc.getParagraphElement(Math.max(p1End, 0)).getEndOffset();
        MutableAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setAlignment(attrs, align);
        doc.setParagraphAttributes(p0, p1 - p0, attrs, false);
    }

    private void printReport() {
        String content = textToMarkup().trim();
        if (ReportMarkup.plainText(content).trim().isEmpty()) {
            ModernDialog.showWarning((JFrame) getOwner(), "\u0627\u0644\u0631\u062C\u0627\u0621 \u0625\u062F\u062E\u0627\u0644 \u0646\u0635 \u0627\u0644\u062A\u0642\u0631\u064A\u0631 \u0623\u0648\u0644\u0627\u064B");
            return;
        }

        try {
            File tempPdf = generateTempPdf();
            PdfPreviewDialog.show(getOwner(), tempPdf,
                "\u062A\u0642\u0631\u064A\u0631 \u0641\u062D\u0635 - " + patient.getPatientName());
        } catch (Exception ex) {
            ModernDialog.showError((JFrame) getOwner(),
                "\u062D\u062F\u062B \u062E\u0637\u0623 \u0623\u062B\u0646\u0627\u0621 \u0627\u0644\u0645\u0639\u0627\u064A\u0646\u0629: " + ex.getMessage());
        }
    }

    private static class WrapEditorKit extends StyledEditorKit {
        private final ViewFactory defaultFactory = elem -> {
            String kind = elem.getName();
            if (kind != null) {
                if (kind.equals(AbstractDocument.ContentElementName)) {
                    return new WrapLabelView(elem);
                } else if (kind.equals(AbstractDocument.ParagraphElementName)) {
                    return new ParagraphView(elem);
                } else if (kind.equals(AbstractDocument.SectionElementName)) {
                    return new BoxView(elem, View.Y_AXIS);
                } else if (kind.equals(StyleConstants.ComponentElementName)) {
                    return new ComponentView(elem);
                } else if (kind.equals(StyleConstants.IconElementName)) {
                    return new IconView(elem);
                }
            }
            return new LabelView(elem);
        };

        @Override
        public ViewFactory getViewFactory() {
            return defaultFactory;
        }
    }

    private static class WrapLabelView extends LabelView {
        WrapLabelView(Element elem) {
            super(elem);
        }

        @Override
        public float getMinimumSpan(int axis) {
            switch (axis) {
                case View.X_AXIS:
                    return 0;
                case View.Y_AXIS:
                    return super.getMinimumSpan(axis);
                default:
                    throw new IllegalArgumentException("Invalid axis: " + axis);
            }
        }
    }
}
