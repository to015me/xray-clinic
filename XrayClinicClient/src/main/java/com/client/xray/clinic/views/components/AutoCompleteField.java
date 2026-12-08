package com.client.xray.clinic.views.components;

import com.client.xray.clinic.utils.Colors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

public class AutoCompleteField extends RoundedTextField {

    private JPopupMenu popup;
    private JList<String> suggestionList;
    private DefaultListModel<String> listModel;
    private List<String> allItems;
    private int visibleRows = 8;
    private boolean selecting = false;

    public AutoCompleteField() {
        super();
        this.allItems = new ArrayList<>();

        setHorizontalAlignment(RIGHT);

        listModel = new DefaultListModel<>();
        suggestionList = new JList<>(listModel);
        suggestionList.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        suggestionList.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
        suggestionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        suggestionList.setForeground(Colors.TEXT_PRIMARY);
        suggestionList.setBackground(Color.WHITE);
        suggestionList.setBorder(new EmptyBorder(4, 8, 4, 8));
        suggestionList.setFocusable(false);
        suggestionList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean isSelected, boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(
                    list, value, index, isSelected, cellHasFocus);
                label.setHorizontalAlignment(JLabel.LEFT);
                label.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
                return label;
            }
        });

        suggestionList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 1) {
                    selectSuggestion();
                }
            }
        });

        suggestionList.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    selectSuggestion();
                }
            }
        });

        getDocument().addDocumentListener(new DocumentListener() {
            private void update() {
                if (!selecting) {
                    filterSuggestions();
                }
            }
            public void insertUpdate(DocumentEvent e) { update(); }
            public void removeUpdate(DocumentEvent e) { update(); }
            public void changedUpdate(DocumentEvent e) { update(); }
        });

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    int idx = suggestionList.getSelectedIndex();
                    if (idx < suggestionList.getModel().getSize() - 1) {
                        suggestionList.setSelectedIndex(idx + 1);
                        suggestionList.ensureIndexIsVisible(idx + 1);
                    }
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP) {
                    int idx = suggestionList.getSelectedIndex();
                    if (idx > 0) {
                        suggestionList.setSelectedIndex(idx - 1);
                        suggestionList.ensureIndexIsVisible(idx - 1);
                    }
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    if (popup != null && popup.isVisible()) {
                        selectSuggestion();
                        e.consume();
                    }
                } else if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    if (popup != null && popup.isVisible()) {
                        popup.setVisible(false);
                    }
                }
            }
        });

        popup = new JPopupMenu();
        popup.setFocusable(false);
        popup.setLayout(new BorderLayout());
        JScrollPane scroll = new JScrollPane(suggestionList);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        popup.add(scroll, BorderLayout.CENTER);
        popup.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
    }

    private void filterSuggestions() {
        String text = getText().trim();
        listModel.clear();

        if (text.isEmpty()) {
            popup.setVisible(false);
            return;
        }

        boolean hasMatch = false;
        for (String item : allItems) {
            if (item.contains(text)) {
                listModel.addElement(item);
                if (!hasMatch) hasMatch = true;
            }
        }

        if (listModel.getSize() > 0) {
            suggestionList.setSelectedIndex(0);
            showPopup();
        } else {
            popup.setVisible(false);
        }
    }

    private void showPopup() {
        int height = Math.min(visibleRows, listModel.getSize()) * 22 + 8;
        popup.setPopupSize(getWidth(), height);
        popup.show(this, 0, getHeight());
    }

    private void selectSuggestion() {
        selecting = true;
        String selected = suggestionList.getSelectedValue();
        if (selected != null) {
            setText(selected);
        }
        popup.setVisible(false);
        selecting = false;
    }

    public String getSelectedItem() {
        return getText().trim();
    }

    public void setItems(List<String> items) {
        allItems.clear();
        allItems.addAll(items);
    }

    public void addItem(String item) {
        if (!allItems.contains(item)) {
            allItems.add(item);
        }
    }
}
