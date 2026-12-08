package com.server.xray.clinic.views.dialogs;

import com.server.xray.clinic.database.dao.ReportTemplateDAO;
import com.server.xray.clinic.network.ServerManager;
import com.server.xray.clinic.utils.Colors;
import com.server.xray.clinic.views.components.RoundedButton;
import com.server.xray.clinic.views.components.RoundedSearchField;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.sql.SQLException;
import java.util.List;
import java.util.regex.Pattern;

public class ReportTemplateDialog extends JDialog {

    private final JFrame owner;
    private final ReportTemplateDAO dao;
    private DefaultTableModel model;
    private JTable table;
    private TableRowSorter<DefaultTableModel> sorter;
    private RoundedSearchField searchField;
    private JLabel lblCount;
    private JComboBox<String> categoryFilter;
    private final java.util.List<Integer> rowIds = new java.util.ArrayList<>();

    public ReportTemplateDialog(JFrame owner) {
        super(owner, "\u0625\u062F\u0627\u0631\u0629 \u0642\u0648\u0627\u0644\u0628 \u0627\u0644\u062A\u0642\u0627\u0631\u064A\u0631 \u0627\u0644\u062C\u0627\u0647\u0632\u0629", true);
        this.owner = owner;
        this.dao = ServerManager.getReportTemplateDAO();

        setSize(750, 550);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(15, 15, 15, 15));
        root.setBackground(Colors.BG_MAIN);
        root.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        root.add(buildTop(), BorderLayout.NORTH);
        root.add(buildTable(), BorderLayout.CENTER);
        root.add(buildButtons(), BorderLayout.SOUTH);

        setContentPane(root);
        reload();
    }

    private JPanel buildTop() {
        JPanel top = new JPanel(new BorderLayout(10, 0));
        top.setOpaque(false);
        top.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        searchField = new RoundedSearchField();
        searchField.setPreferredSize(new Dimension(0, 38));
        searchField.putClientProperty("JTextField.placeholderText", "\u0628\u062D\u062B...");
        searchField.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyReleased(java.awt.event.KeyEvent e) { applyFilter(); }
        });

        categoryFilter = new JComboBox<>(new String[]{
            "\u0627\u0644\u0643\u0644", "\u0637\u0628\u064A\u0639\u064A\u0629", "\u0645\u0631\u0636\u064A\u0629"
        });
        categoryFilter.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        categoryFilter.setPreferredSize(new Dimension(120, 38));
        categoryFilter.addActionListener(e -> applyFilter());

        lblCount = new JLabel("(0)");
        lblCount.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        lblCount.setForeground(Colors.TEXT_SECONDARY);

        JPanel leftPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        leftPanel.setOpaque(false);
        leftPanel.add(categoryFilter);
        leftPanel.add(lblCount);

        top.add(searchField, BorderLayout.CENTER);
        top.add(leftPanel, BorderLayout.WEST);
        return top;
    }

    private JScrollPane buildTable() {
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
        table.getColumnModel().getColumn(1).setPreferredWidth(80);
        table.getColumnModel().getColumn(1).setMaxWidth(100);
        table.getColumnModel().getColumn(2).setPreferredWidth(400);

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
                if (e.getClickCount() == 2) editSelected();
            }
        });

        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        sp.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        sp.getViewport().setBackground(Color.WHITE);
        return sp;
    }

    private JPanel buildButtons() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 8));
        p.setOpaque(false);
        p.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        RoundedButton btnAdd = new RoundedButton("\u0625\u0636\u0627\u0641\u0629",
            Colors.SUCCESS, new Color(56, 142, 60), Color.WHITE);
        RoundedButton btnEdit = new RoundedButton("\u062A\u0639\u062F\u064A\u0644",
            Colors.PRIMARY, Colors.PRIMARY_DARK, Color.WHITE);
        RoundedButton btnDelete = new RoundedButton("\u062D\u0630\u0641",
            Colors.ERROR, new Color(211, 47, 47), Color.WHITE);
        RoundedButton btnClose = new RoundedButton("\u0625\u063A\u0644\u0627\u0642",
            new Color(100, 100, 100), new Color(80, 80, 80), Color.WHITE);

        btnAdd.addActionListener(e -> addNew());
        btnEdit.addActionListener(e -> editSelected());
        btnDelete.addActionListener(e -> deleteSelected());
        btnClose.addActionListener(e -> dispose());

        p.add(btnAdd);
        p.add(btnEdit);
        p.add(btnDelete);
        p.add(btnClose);
        return p;
    }

    public void reload() {
        try {
            List<String[]> templates;
            synchronized (ServerManager.getDatabaseLock()) {
                templates = dao.getAll();
            }
            model.setRowCount(0);
            rowIds.clear();
            for (String[] t : templates) {
                rowIds.add(Integer.parseInt(t[0]));
                String preview = t[3] != null && t[3].length() > 80 ? t[3].substring(0, 80) + "..." : (t[3] != null ? t[3] : "");
                preview = preview.replace("\n", " ");
                model.addRow(new Object[]{ t[1], t[2], preview });
            }
            applyFilter();
        } catch (SQLException ex) {
            ModernDialog.showError(owner, "\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0627\u0644\u0642\u0648\u0627\u0626\u0645: " + ex.getMessage());
        }
    }

    private void applyFilter() {
        String q = searchField.getText().trim();
        String cat = (String) categoryFilter.getSelectedItem();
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
        lblCount.setText("(" + table.getRowCount() + ")");
    }

    private int getSelectedRowModel() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return -1;
        return table.convertRowIndexToModel(viewRow);
    }

    private void addNew() {
        String name = ModernDialog.showInput(owner, "\u0623\u062F\u062E\u0644 \u0627\u0633\u0645 \u0627\u0644\u0642\u0627\u0644\u0628:");
        if (name == null || name.trim().isEmpty()) return;
        String[] categories = {"\u0637\u0628\u064A\u0639\u064A\u0629", "\u0645\u0631\u0636\u064A\u0629"};
        String category = (String) JOptionPane.showInputDialog(owner, "\u0627\u062E\u062A\u0631 \u0627\u0644\u0641\u0626\u0629:",
            "\u0625\u0636\u0627\u0641\u0629 \u0642\u0627\u0644\u0628", JOptionPane.PLAIN_MESSAGE, null, categories, categories[0]);
        if (category == null) return;

        JTextArea contentArea = new JTextArea(15, 40);
        contentArea.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        contentArea.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        contentArea.setLineWrap(true);
        contentArea.setWrapStyleWord(true);
        JScrollPane sp = new JScrollPane(contentArea);
        int result = JOptionPane.showConfirmDialog(owner, sp, "\u0623\u062F\u062E\u0644 \u0645\u062D\u062A\u0648\u0649 \u0627\u0644\u0642\u0627\u0644\u0628",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;
        String content = contentArea.getText().trim();
        if (content.isEmpty()) return;

        try {
            boolean ok;
            synchronized (ServerManager.getDatabaseLock()) {
                ok = dao.insert(name.trim(), category, content);
            }
            if (ok) {
                reload();
                ModernDialog.showSuccess(owner, "\u062A\u0645\u062A \u0625\u0636\u0627\u0641\u0629 \u0627\u0644\u0642\u0627\u0644\u0628 \u0628\u0646\u062C\u0627\u062D");
                ServerManager.notifyDataChanged("templates");
            } else {
                ModernDialog.showWarning(owner, "\u0641\u0634\u0644\u062A \u0627\u0644\u0625\u0636\u0627\u0641\u0629");
            }
        } catch (SQLException ex) {
            ModernDialog.showError(owner, "\u0641\u0634\u0644 \u0627\u0644\u0625\u0636\u0627\u0641\u0629: " + ex.getMessage());
        }
    }

    private void editSelected() {
        int modelRow = getSelectedRowModel();
        if (modelRow < 0 || modelRow >= rowIds.size()) {
            ModernDialog.showWarning(owner, "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0642\u0627\u0644\u0628 \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644");
            return;
        }
        final int tplId = rowIds.get(modelRow);
        final String currentName = (String) model.getValueAt(modelRow, 0);
        final String currentCat = (String) model.getValueAt(modelRow, 1);

        String currentContent = "";
        try {
            synchronized (ServerManager.getDatabaseLock()) {
                for (String[] t : dao.getAll()) {
                    if (Integer.parseInt(t[0]) == tplId) {
                        currentContent = t[3];
                        break;
                    }
                }
            }
        } catch (SQLException ex) {
            ModernDialog.showError(owner, "\u0641\u0634\u0644 \u062A\u062D\u0645\u064A\u0644 \u0627\u0644\u0628\u064A\u0627\u0646\u0627\u062A: " + ex.getMessage());
            return;
        }

        JTextField nameField = new JTextField(currentName, 20);
        String[] categories = {"\u0637\u0628\u064A\u0639\u064A\u0629", "\u0645\u0631\u0636\u064A\u0629"};
        JComboBox<String> catCombo = new JComboBox<>(categories);
        catCombo.setSelectedItem(currentCat);
        JTextArea contentArea = new JTextArea(currentContent, 15, 40);
        contentArea.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        contentArea.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        contentArea.setLineWrap(true);
        contentArea.setWrapStyleWord(true);

        JPanel form = new JPanel(new GridBagLayout());
        form.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;

        gbc.gridx = 0; gbc.gridy = 0; form.add(new JLabel("\u0627\u0644\u0627\u0633\u0645:"), gbc);
        gbc.gridx = 1; form.add(nameField, gbc);
        gbc.gridx = 0; gbc.gridy = 1; form.add(new JLabel("\u0627\u0644\u0641\u0626\u0629:"), gbc);
        gbc.gridx = 1; form.add(catCombo, gbc);
        gbc.gridx = 0; gbc.gridy = 2; form.add(new JLabel("\u0627\u0644\u0645\u062D\u062A\u0648\u0649:"), gbc);
        gbc.gridx = 1;
        form.add(new JScrollPane(contentArea), gbc);

        int result = JOptionPane.showConfirmDialog(owner, form, "\u062A\u0639\u062F\u064A\u0644 \u0627\u0644\u0642\u0627\u0644\u0628",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;

        String newName = nameField.getText().trim();
        String newCat = (String) catCombo.getSelectedItem();
        String newContent = contentArea.getText().trim();
        if (newName.isEmpty() || newContent.isEmpty()) return;

        try {
            boolean ok;
            synchronized (ServerManager.getDatabaseLock()) {
                ok = dao.update(tplId, newName, newCat, newContent);
            }
            if (ok) {
                reload();
                ModernDialog.showSuccess(owner, "\u062A\u0645 \u0627\u0644\u062A\u062D\u062F\u064A\u062B \u0628\u0646\u062C\u0627\u062D");
                ServerManager.notifyDataChanged("templates");
            } else {
                ModernDialog.showWarning(owner, "\u0641\u0634\u0644 \u0627\u0644\u062A\u062D\u062F\u064A\u062B");
            }
        } catch (SQLException ex) {
            ModernDialog.showError(owner, "\u0641\u0634\u0644 \u0627\u0644\u062A\u062D\u062F\u064A\u062B: " + ex.getMessage());
        }
    }

    private void deleteSelected() {
        int modelRow = getSelectedRowModel();
        if (modelRow < 0 || modelRow >= rowIds.size()) {
            ModernDialog.showWarning(owner, "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0642\u0627\u0644\u0628 \u0645\u0646 \u0627\u0644\u062C\u062F\u0648\u0644");
            return;
        }
        final int tplId = rowIds.get(modelRow);
        final String name = (String) model.getValueAt(modelRow, 0);
        boolean confirmed = ModernDialog.showConfirm(owner,
            "\u0647\u0644 \u0623\u0646\u062A \u0645\u062A\u0623\u0643\u062F \u0645\u0646 \u062D\u0630\u0641 \u0627\u0644\u0642\u0627\u0644\u0628: " + name + "?");
        if (!confirmed) return;

        try {
            synchronized (ServerManager.getDatabaseLock()) {
                dao.delete(tplId);
            }
            reload();
            ModernDialog.showSuccess(owner, "\u062A\u0645 \u0627\u0644\u062D\u0630\u0641 \u0628\u0646\u062C\u0627\u062D");
            ServerManager.notifyDataChanged("templates");
        } catch (SQLException ex) {
            ModernDialog.showError(owner, "\u0641\u0634\u0644 \u0627\u0644\u062D\u0630\u0641: " + ex.getMessage());
        }
    }
}
