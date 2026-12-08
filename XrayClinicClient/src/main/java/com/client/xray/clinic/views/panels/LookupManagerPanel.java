package com.client.xray.clinic.views.panels;

import com.client.xray.clinic.network.ClientManager;
import com.client.xray.clinic.network.MessageProtocol;
import com.client.xray.clinic.utils.Colors;
import com.client.xray.clinic.views.components.RoundedButton;
import com.client.xray.clinic.views.components.RoundedSearchField;
import com.client.xray.clinic.views.dialogs.ModernDialog;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.util.List;

public class LookupManagerPanel extends JPanel {

    private final JFrame owner;
    private final String category;
    private final String itemLabel;
    private final Runnable onChange;
    private final ClientManager clientManager;

    private DefaultTableModel model;
    private JTable table;
    private TableRowSorter<DefaultTableModel> sorter;
    private RoundedSearchField searchField;
    private JLabel lblCount;

    public LookupManagerPanel(JFrame owner, String category, String itemLabel, Runnable onChange) {
        this.owner = owner;
        this.category = category;
        this.itemLabel = itemLabel;
        this.onChange = onChange;
        this.clientManager = ClientManager.getInstance();

        setLayout(new BorderLayout(10, 10));
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        setBorder(new EmptyBorder(15, 15, 15, 15));
        setBackground(Colors.BG_MAIN);

        add(buildTop(), BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);
        add(buildButtons(), BorderLayout.SOUTH);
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

        lblCount = new JLabel("(0)");
        lblCount.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        lblCount.setForeground(Colors.TEXT_SECONDARY);

        top.add(searchField, BorderLayout.CENTER);
        top.add(lblCount, BorderLayout.WEST);
        return top;
    }

    private JScrollPane buildTable() {
        model = new DefaultTableModel(new String[]{"\u0627\u0644\u0627\u0633\u0645"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        table.setRowHeight(34);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        table.getTableHeader().setBackground(new Color(245, 245, 245));
        table.setSelectionBackground(Colors.SELECTED_BG);
        // لون النص مع الخلفية الفاتحة: الافتراضي في FlatLaf أبيض فيختفي النص
        table.setSelectionForeground(Colors.TEXT_PRIMARY);
        table.setShowVerticalLines(false);
        table.setGridColor(new Color(240, 240, 240));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        DefaultTableCellRenderer rtl = new DefaultTableCellRenderer();
        rtl.setHorizontalAlignment(SwingConstants.RIGHT);
        rtl.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        table.getColumnModel().getColumn(0).setCellRenderer(rtl);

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

        btnAdd.addActionListener(e -> addNew());
        btnEdit.addActionListener(e -> editSelected());
        btnDelete.addActionListener(e -> deleteSelected());

        p.add(btnAdd);
        p.add(btnEdit);
        p.add(btnDelete);
        return p;
    }

    public void reload() {
        clientManager.lookupGet(category);
    }

    public void handleLookupResponse(String command, String data) {
        if (MessageProtocol.CMD_LOOKUP_GET.equals(command)) {
            List<String> names = null;
            String respCategory = null;
            try {
                com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(data).getAsJsonObject();
                if (obj.has("category") && obj.has("items")) {
                    respCategory = obj.get("category").getAsString();
                    names = ClientManager.parseStringList(obj.get("items").toString());
                }
            } catch (Exception ignored) { }
            if (names == null) names = ClientManager.parseStringList(data);
            if (respCategory != null && !category.equals(respCategory)) return;
            if (names != null) {
                model.setRowCount(0);
                for (String n : names) model.addRow(new Object[]{n});
                applyFilter();
            }
        } else if (MessageProtocol.CMD_LOOKUP_ADD.equals(command)) {
            ModernDialog.showSuccess(owner, "\u062A\u0645\u062A \u0627\u0644\u0625\u0636\u0627\u0641\u0629 \u0628\u0646\u062C\u0627\u062D");
            reload();
            fireChange();
        } else if (MessageProtocol.CMD_LOOKUP_DELETE.equals(command)) {
            ModernDialog.showSuccess(owner, "\u062A\u0645 \u0627\u0644\u062D\u0630\u0641 \u0628\u0646\u062C\u0627\u062D");
            reload();
            fireChange();
        } else if (MessageProtocol.CMD_LOOKUP_RENAME.equals(command)) {
            ModernDialog.showSuccess(owner, "\u062A\u0645 \u0627\u0644\u062A\u0639\u062F\u064A\u0644 \u0628\u0646\u062C\u0627\u062D");
            reload();
            fireChange();
        } else if (MessageProtocol.CMD_NOTIFY_DATA_CHANGED.equals(command)) {
            // جهاز آخر عدّل القوائم بينما النافذة مفتوحة
            if ("lookups".equals(data) || data == null) {
                reload();
            }
        } else if (MessageProtocol.CMD_ERROR.equals(command)) {
            ModernDialog.showError(owner, data);
        }
    }

    private void applyFilter() {
        String q = searchField.getText().trim();
        if (q.isEmpty()) {
            sorter.setRowFilter(null);
        } else {
            sorter.setRowFilter(RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(q), 0));
        }
        lblCount.setText("(" + table.getRowCount() + ")");
    }

    private String getSelectedName() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return null;
        int modelRow = table.convertRowIndexToModel(viewRow);
        Object v = model.getValueAt(modelRow, 0);
        return v != null ? v.toString() : null;
    }

    private void addNew() {
        String name = JOptionPane.showInputDialog(owner, "\u0623\u062F\u062E\u0644 " + itemLabel + " \u0627\u0644\u062C\u062F\u064A\u062F:");
        if (name == null || name.trim().isEmpty()) return;
        clientManager.lookupAdd(category, name.trim());
    }

    private void editSelected() {
        String current = getSelectedName();
        if (current == null) {
            ModernDialog.showWarning(owner, "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0639\u0646\u0635\u0631 \u0645\u0646 \u0627\u0644\u0642\u0627\u0626\u0645\u0629");
            return;
        }
        Object input = JOptionPane.showInputDialog(
            owner, "\u062A\u0639\u062F\u064A\u0644 " + itemLabel + ":", "\u062A\u0639\u062F\u064A\u0644",
            JOptionPane.PLAIN_MESSAGE, null, null, current);
        if (input == null) return;
        String newName = input.toString().trim();
        if (newName.isEmpty() || newName.equals(current)) return;
        clientManager.lookupRename(category, current, newName);
    }

    private void deleteSelected() {
        String current = getSelectedName();
        if (current == null) {
            ModernDialog.showWarning(owner, "\u0627\u0644\u0631\u062C\u0627\u0621 \u0627\u062E\u062A\u064A\u0627\u0631 \u0639\u0646\u0635\u0631 \u0645\u0646 \u0627\u0644\u0642\u0627\u0626\u0645\u0629");
            return;
        }
        boolean confirmed = ModernDialog.showConfirm(owner,
            "\u0647\u0644 \u0623\u0646\u062A \u0645\u062A\u0623\u0643\u062F \u0645\u0646 \u062D\u0630\u0641: " + current + "?");
        if (!confirmed) return;
        clientManager.lookupDelete(category, current);
    }

    private void fireChange() {
        if (onChange != null) onChange.run();
    }
}
