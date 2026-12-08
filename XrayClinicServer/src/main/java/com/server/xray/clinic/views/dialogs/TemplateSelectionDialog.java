package com.server.xray.clinic.views.dialogs;

import com.server.xray.clinic.database.dao.ReportTemplateDAO;
import com.server.xray.clinic.network.ServerManager;
import com.server.xray.clinic.utils.Colors;

import javax.swing.*;
import javax.swing.RowFilter;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.sql.SQLException;
import java.util.List;
import java.util.regex.Pattern;

public class TemplateSelectionDialog extends JDialog {

    private String selectedContent = null;
    private JTable table;
    private DefaultTableModel model;
    private TableRowSorter<DefaultTableModel> sorter;
    private JTextField searchField;
    private JComboBox<String> categoryCombo;

    public TemplateSelectionDialog(JDialog owner, String reportType) {
        super(owner, "\u0627\u062E\u062A\u0631 \u0642\u0627\u0644\u0628 \u0627\u0644\u062A\u0642\u0631\u064A\u0631", true);

        setSize(550, 420);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(15, 15, 15, 15));
        root.setBackground(Colors.BG_MAIN);
        root.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel lblInfo = new JLabel("\u0627\u062E\u062A\u0631 \u0642\u0627\u0644\u0628\u0627\u064B \u0645\u0646 \u0627\u0644\u0642\u0627\u0626\u0645\u0629 \u0627\u0644\u062C\u0627\u0647\u0632\u0629 \u0644\u0625\u062F\u062E\u0627\u0644\u0647 \u0645\u0628\u0627\u0634\u0631\u0627\u062A \u0627\u0644\u062A\u0642\u0631\u064A\u0631:");
        lblInfo.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblInfo.setForeground(Colors.TEXT_PRIMARY);
        lblInfo.setHorizontalAlignment(SwingConstants.RIGHT);
        root.add(lblInfo, BorderLayout.NORTH);

        model = new DefaultTableModel(new String[]{
            "\u0627\u0644\u0627\u0633\u0645", "\u0627\u0644\u0641\u0626\u0629", "\u0627\u0644\u0645\u062D\u062A\u0648\u0649"
        }, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        table.setRowHeight(36);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        table.getTableHeader().setBackground(new Color(245, 245, 245));
        table.setSelectionBackground(Colors.SELECTED_BG);
        // لون النص مع الخلفية الفاتحة: الافتراضي في FlatLaf أبيض فيختفي النص
        table.setSelectionForeground(Colors.TEXT_PRIMARY);
        table.setShowVerticalLines(false);
        table.setGridColor(new Color(240, 240, 240));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(2).setPreferredWidth(320);

        DefaultTableCellRenderer rtl = new DefaultTableCellRenderer();
        rtl.setHorizontalAlignment(SwingConstants.RIGHT);
        rtl.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        for (int i = 0; i < model.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(rtl);
        }

        sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);

        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) selectTemplate();
            }
        });

        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        sp.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        sp.getViewport().setBackground(Color.WHITE);

        JPanel center = new JPanel(new BorderLayout(8, 8));
        center.setOpaque(false);
        center.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        center.add(createFilterBar(), BorderLayout.NORTH);
        center.add(sp, BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 8));
        btnPanel.setOpaque(false);
        btnPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JButton btnSelect = new JButton("\u0627\u0633\u062A\u062E\u062F\u0627\u0645");
        btnSelect.setBackground(Colors.PRIMARY);
        btnSelect.setForeground(Color.WHITE);
        btnSelect.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnSelect.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JButton btnCancel = new JButton("\u0625\u063A\u0644\u0627\u0642");
        btnCancel.setBackground(new Color(100, 100, 100));
        btnCancel.setForeground(Color.WHITE);
        btnCancel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnCancel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        btnSelect.addActionListener(e -> selectTemplate());
        btnCancel.addActionListener(e -> dispose());

        btnPanel.add(btnSelect);
        btnPanel.add(btnCancel);
        root.add(btnPanel, BorderLayout.SOUTH);

        setContentPane(root);
        loadTemplates();
    }

    private final java.util.List<Integer> rowIds = new java.util.ArrayList<>();

    private void loadTemplates() {
        try {
            ReportTemplateDAO dao = ServerManager.getReportTemplateDAO();
            List<String[]> templates;
            synchronized (ServerManager.getDatabaseLock()) {
                templates = dao.getAll();
            }
            model.setRowCount(0);
            rowIds.clear();
            for (String[] t : templates) {
                rowIds.add(Integer.parseInt(t[0]));
                String preview = t[3] != null && t[3].length() > 100 ? t[3].substring(0, 100) + "..." : (t[3] != null ? t[3] : "");
                preview = preview.replace("\n", " ");
                model.addRow(new Object[]{ t[1], t[2], preview });
            }
            applyFilter();
        } catch (SQLException ex) {
            ModernDialog.showError(getOwner(), "\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0627\u0644\u0642\u0648\u0627\u0626\u0645: " + ex.getMessage());
        }
    }

    private JPanel createFilterBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        bar.setOpaque(false);
        bar.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel lblSearch = new JLabel("\u0627\u0644\u0628\u062D\u062B:");
        lblSearch.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        searchField = new JTextField(18);
        searchField.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
        });

        JLabel lblCat = new JLabel("\u0627\u0644\u0641\u0626\u0629:");
        lblCat.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        categoryCombo = new JComboBox<>(new String[]{
            "\u0627\u0644\u0643\u0644", "\u0637\u0628\u064A\u0639\u064A\u0629", "\u0645\u0631\u0636\u064A\u0629"
        });
        categoryCombo.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        categoryCombo.addActionListener(e -> applyFilter());

        bar.add(lblSearch);
        bar.add(searchField);
        bar.add(lblCat);
        bar.add(categoryCombo);
        return bar;
    }

    private void applyFilter() {
        String q = searchField != null ? searchField.getText().trim() : "";
        String cat = categoryCombo != null ? (String) categoryCombo.getSelectedItem() : "\u0627\u0644\u0643\u0644";
        RowFilter<DefaultTableModel, Object> rf = null;

        if (q.isEmpty() && ("\u0627\u0644\u0643\u0644".equals(cat))) {
            sorter.setRowFilter(null);
        } else {
            java.util.List<RowFilter<DefaultTableModel, Object>> filters = new java.util.ArrayList<>();
            if (!q.isEmpty()) {
                filters.add(RowFilter.regexFilter("(?i)" + Pattern.quote(q), 0, 2));
            }
            if (!"\u0627\u0644\u0643\u0644".equals(cat)) {
                final String catF = cat;
                filters.add(new RowFilter<DefaultTableModel, Object>() {
                    @Override
                    public boolean include(Entry<? extends DefaultTableModel, ? extends Object> entry) {
                        return catF.equals(entry.getStringValue(1));
                    }
                });
            }
            rf = RowFilter.andFilter(filters);
            sorter.setRowFilter(rf);
        }
    }

    private void selectTemplate() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            ModernDialog.showWarning(getOwner(), "\u0627\u062E\u062A\u0631 \u0642\u0627\u0644\u0628\u0627\u064B \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644");
            return;
        }
        int modelRow = table.convertRowIndexToModel(viewRow);
        if (modelRow < 0 || modelRow >= rowIds.size()) {
            dispose();
            return;
        }
        final int tplId = rowIds.get(modelRow);

        ReportTemplateDAO dao = ServerManager.getReportTemplateDAO();
        try {
            synchronized (ServerManager.getDatabaseLock()) {
                for (String[] t : dao.getAll()) {
                    if (Integer.parseInt(t[0]) == tplId) {
                        selectedContent = t[3];
                        break;
                    }
                }
            }
        } catch (SQLException ex) {
            ModernDialog.showError(getOwner(), "\u0641\u0634\u0644: " + ex.getMessage());
            return;
        }
        dispose();
    }

    public String getSelectedContent() {
        return selectedContent;
    }
}
