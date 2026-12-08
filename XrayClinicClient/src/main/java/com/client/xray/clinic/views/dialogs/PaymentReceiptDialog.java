package com.client.xray.clinic.views.dialogs;

import com.client.xray.clinic.models.Patient;
import com.client.xray.clinic.models.XrayImage;
import com.client.xray.clinic.network.ClientManager;
import com.client.xray.clinic.utils.Colors;
import com.client.xray.clinic.views.components.RoundedPanel;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.geom.Rectangle2D;
import java.awt.print.*;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.List;

public class PaymentReceiptDialog extends JDialog {

    private Patient patient;
    private int visitId;
    private List<XrayImage> images;

    /**
     * يفتح الإيصال بكل صور المريض في يوم هذه الزيارة.
     *
     * الصور صارت موزّعة على عدة زيارات (زيارة لكل نوع فحص ليكون لكل فحص تقريره
     * المستقل)، لكن المريض يدفع مرة واحدة — فالإيصال يجمع زيارات اليوم كلها.
     * إن تعذّر جلبها نعرض القائمة المتاحة بدل ألّا يُفتح الإيصال إطلاقاً.
     */
    public static void open(JFrame parent, Patient patient, int visitId, List<XrayImage> fallback) {
        ClientManager cm = ClientManager.getInstance();
        if (!cm.isConnected() || visitId <= 0) {
            new PaymentReceiptDialog(parent, patient, visitId, fallback).setVisible(true);
            return;
        }

        final boolean[] done = {false};

        // مهلة: لو لم يصل رد لا نترك الموظف أمام نافذة لا تُفتح
        final Timer timeout = new Timer(3000, null);
        timeout.addActionListener(e -> {
            if (done[0]) return;
            done[0] = true;
            new PaymentReceiptDialog(parent, patient, visitId, fallback).setVisible(true);
        });
        timeout.setRepeats(false);
        timeout.start();

        // رد موجّه: المستمع العام كان يقبل أي GET_DAY_XRAYS، ونافذة الصور تطلب الأمر
        // نفسه — والإيصال مبالغ مالية يجب أن تخص هذا المريض وحده
        cm.getDayXrays(visitId, reply -> SwingUtilities.invokeLater(() -> {
            if (done[0]) return;
            done[0] = true;
            timeout.stop();
            List<XrayImage> dayImages = reply.isSuccess()
                    ? ClientManager.parseXrayImagesList(reply.getData()) : null;
            new PaymentReceiptDialog(parent, patient, visitId,
                    dayImages != null && !dayImages.isEmpty() ? dayImages : fallback).setVisible(true);
        }));
    }

    public PaymentReceiptDialog(JFrame parent, Patient patient, int visitId, List<XrayImage> images) {
        super(parent, "\u0625\u064a\u0635\u0627\u0644 \u0627\u0644\u062f\u0641\u0639", true);
        this.patient = patient;
        this.visitId = visitId;
        this.images = images;

        setSize(600, 500);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        buildUI();
    }

    private void buildUI() {
        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(new EmptyBorder(15, 15, 15, 15));
        mainPanel.setBackground(Colors.BG_MAIN);
        mainPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        mainPanel.add(createHeaderPanel(), BorderLayout.NORTH);
        mainPanel.add(createReceiptPreview(), BorderLayout.CENTER);
        mainPanel.add(createBottomPanel(), BorderLayout.SOUTH);

        setContentPane(mainPanel);
    }

    private JPanel createHeaderPanel() {
        RoundedPanel card = new RoundedPanel(12);
        card.setLayout(new BorderLayout(10, 5));
        card.setBorder(new EmptyBorder(12, 18, 12, 18));

        JLabel title = new JLabel("\u0625\u064a\u0635\u0627\u0644 \u0627\u0644\u062f\u0641\u0639");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(Colors.PRIMARY);

        JPanel infoPanel = new JPanel(new GridLayout(3, 2, 10, 5));
        infoPanel.setOpaque(false);
        infoPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        infoPanel.add(createInfoLabel("\u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064a\u0636:", patient.getPatientName()));
        infoPanel.add(createInfoLabel("\u0627\u0633\u0645 \u0627\u0644\u0623\u0628:", patient.getFatherName()));
        infoPanel.add(createInfoLabel("\u0627\u0633\u0645 \u0627\u0644\u0623\u0645:", patient.getMotherName()));
        infoPanel.add(createInfoLabel("\u062a\u0627\u0631\u064a\u062e \u0627\u0644\u0632\u064a\u0627\u0631\u0629:",
            images.isEmpty() || images.get(0).getImageDate() == null ? "" : new SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(images.get(0).getImageDate())));

        BigDecimal total = calculateTotal();
        BigDecimal paid = calculatePaid();
        BigDecimal remaining = total.subtract(paid);

        infoPanel.add(createInfoLabel("\u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a:", total.toPlainString() + " \u0644.\u0633"));
        infoPanel.add(createInfoLabel("\u0627\u0644\u0645\u062f\u0641\u0648\u0639:", paid.toPlainString() + " \u0644.\u0633"));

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

    private JPanel createReceiptPreview() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createLineBorder(Colors.BORDER));
        panel.setBackground(Color.WHITE);

        JTextArea preview = new JTextArea();
        preview.setEditable(false);
        preview.setFont(new Font("Monospaced", Font.PLAIN, 12));
        preview.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        preview.setText(generateReceiptText());

        JScrollPane scroll = new JScrollPane(preview);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private String generateReceiptText() {
        StringBuilder sb = new StringBuilder();
        sb.append("\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\n");
        sb.append("        \u0627\u0644\u0639\u064a\u0627\u062f\u0629 \u0627\u0644\u0634\u0639\u0627\u0639\u064a\u0629 \u0627\u0644\u062a\u062e\u0635\u0635\u064a\u0629\n");
        sb.append("        \u0625\u064a\u0635\u0627\u0644 \u062f\u0641\u0639\n");
        sb.append("\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\n\n");
        sb.append("\u0627\u0644\u0645\u0631\u064a\u0636: ").append(patient.getPatientName()).append("\n");
        sb.append("\u0627\u0644\u0623\u0628:     ").append(patient.getFatherName() != null ? patient.getFatherName() : "").append("\n");
        sb.append("\u0627\u0644\u0623\u0645:     ").append(patient.getMotherName() != null ? patient.getMotherName() : "").append("\n");
        sb.append("\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\n");
        sb.append(String.format("  %-20s %8s %8s\n", "\u0627\u0644\u062e\u062f\u0645\u0629", "\u0627\u0644\u0633\u0639\u0631", "\u0627\u0644\u0645\u062f\u0641\u0648\u0639"));
        sb.append("\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\n");

        for (XrayImage img : images) {
            String name = img.getImageName() != null ? img.getImageName() : "";
            if (name.length() > 20) name = name.substring(0, 17) + "...";
            sb.append(String.format("  %-20s %8s %8s\n",
                name,
                img.getPrice() != null ? img.getPrice().toPlainString() : "0",
                img.getPaid() != null ? img.getPaid().toPlainString() : "0"));
        }

        sb.append("\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\n");

        BigDecimal total = calculateTotal();
        BigDecimal paid = calculatePaid();
        BigDecimal remaining = total.subtract(paid);

        sb.append(String.format("  \u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a:     %s \u0644.\u0633\n", total.toPlainString()));
        sb.append(String.format("  \u0627\u0644\u0645\u062f\u0641\u0648\u0639:     %s \u0644.\u0633\n", paid.toPlainString()));
        sb.append(String.format("  \u0627\u0644\u0628\u0627\u0642\u064a:       %s \u0644.\u0633\n", remaining.toPlainString()));
        sb.append("\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\u2500\n\n");
        sb.append("  \u0645\u0648\u0628\u0627\u064a\u0644/ \u0648\u0627\u062a\u0633 \u0627\u0628 0954445876\n");
        sb.append("\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\u2550\n");
        return sb.toString();
    }

    private BigDecimal calculateTotal() {
        BigDecimal total = BigDecimal.ZERO;
        for (XrayImage img : images) {
            if (img.getPrice() != null) total = total.add(img.getPrice());
        }
        return total;
    }

    private BigDecimal calculatePaid() {
        BigDecimal paid = BigDecimal.ZERO;
        for (XrayImage img : images) {
            if (img.getPaid() != null) paid = paid.add(img.getPaid());
        }
        return paid;
    }

    private JPanel createBottomPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 10));
        panel.setOpaque(false);
        panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JButton btnPrint = new JButton("\u0637\u0628\u0627\u0639\u0629 \u0627\u0644\u0625\u064a\u0635\u0627\u0644");
        btnPrint.setBackground(Colors.PRIMARY);
        btnPrint.setForeground(Color.WHITE);
        btnPrint.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnPrint.setFocusable(false);
        btnPrint.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JButton btnClose = new JButton("\u0625\u063a\u0644\u0627\u0642");
        btnClose.setBackground(new Color(100, 100, 100));
        btnClose.setForeground(Color.WHITE);
        btnClose.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnClose.setFocusable(false);
        btnClose.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        btnPrint.addActionListener(e -> printReceipt());
        btnClose.addActionListener(e -> dispose());

        panel.add(btnPrint);
        panel.add(btnClose);
        return panel;
    }

    // ============ PRINT ============
    private static final int MARGIN = 50;

    private void printReceipt() {
        PrinterJob job = PrinterJob.getPrinterJob();
        job.setJobName("\u0625\u064a\u0635\u0627\u0644 \u062f\u0641\u0639 - " + patient.getPatientName());
        job.setPrintable((graphics, pageFormat, pageIndex) -> {
            if (pageIndex > 0) return Printable.NO_SUCH_PAGE;
            return printPage(graphics, pageFormat);
        });

        if (job.printDialog()) {
            try {
                job.print();
            } catch (PrinterException ex) {
                ModernDialog.showError((JFrame) getOwner(),
                    "\u0641\u0634\u0644\u062a \u0627\u0644\u0637\u0628\u0627\u0639\u0629: " + ex.getMessage());
            }
        }
    }

    private int printPage(Graphics g, PageFormat pf) {
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        double cx = pf.getImageableX();
        double cy = pf.getImageableY();
        double cw = pf.getImageableWidth();

        double y = cy + MARGIN;

        Font fTitle = new Font("Segoe UI", Font.BOLD, 16);
        Font fInfo = new Font("Segoe UI", Font.PLAIN, 12);
        Font fInfoBold = new Font("Segoe UI", Font.BOLD, 12);
        Font fTable = new Font("Segoe UI", Font.PLAIN, 11);
        Font fFooter = new Font("Segoe UI", Font.PLAIN, 9);

        // Title
        g2.setFont(fTitle);
        g2.setColor(Color.BLACK);
        drawCentered(g2, "\u0627\u0644\u0639\u064a\u0627\u062f\u0629 \u0627\u0644\u0634\u0639\u0627\u0639\u064a\u0629 \u0627\u0644\u062a\u062e\u0635\u0635\u064a\u0629", cx, y, cw, fTitle);
        y += 20;
        g2.setFont(new Font("Segoe UI", Font.BOLD, 13));
        drawCentered(g2, "\u0625\u064a\u0635\u0627\u0644 \u062f\u0641\u0639", cx, y, cw, new Font("Segoe UI", Font.BOLD, 13));
        y += 20;

        // Line
        g2.setColor(Colors.PRIMARY);
        g2.setStroke(new BasicStroke(2));
        g2.drawLine((int) cx + 10, (int) y, (int) (cx + cw - 10), (int) y);
        y += 20;

        // Patient info
        g2.setColor(Color.BLACK);
        g2.setFont(fInfoBold);
        drawRightAligned(g2, "\u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064a\u0636: " + patient.getPatientName(), cx + cw - MARGIN, y);
        y += 18;
        drawRightAligned(g2, "\u0627\u0633\u0645 \u0627\u0644\u0623\u0628: " + (patient.getFatherName() != null ? patient.getFatherName() : ""), cx + cw - MARGIN, y);
        y += 18;
        drawRightAligned(g2, "\u0627\u0633\u0645 \u0627\u0644\u0623\u0645: " + (patient.getMotherName() != null ? patient.getMotherName() : ""), cx + cw - MARGIN, y);
        y += 25;

        // Table header
        g2.setColor(new Color(245, 245, 245));
        g2.fillRect((int) cx + 10, (int) y, (int) (cw - 20), 20);
        g2.setColor(Color.BLACK);
        g2.setFont(fInfoBold);
        drawRightAligned(g2, "\u0627\u0644\u062e\u062f\u0645\u0629", cx + cw - 100, y + 14);
        drawRightAligned(g2, "\u0627\u0644\u0633\u0639\u0631", cx + cw - 220, y + 14);
        drawRightAligned(g2, "\u0627\u0644\u0645\u062f\u0641\u0648\u0639", cx + cw - 300, y + 14);
        y += 25;

        // Table rows
        g2.setFont(fTable);
        for (XrayImage img : images) {
            String name = img.getImageName() != null ? img.getImageName() : "";
            String price = img.getPrice() != null ? img.getPrice().toPlainString() : "0";
            String paid = img.getPaid() != null ? img.getPaid().toPlainString() : "0";

            drawRightAligned(g2, name, cx + cw - 100, y + 12);
            drawRightAligned(g2, price + " \u0644.\u0633", cx + cw - 220, y + 12);
            drawRightAligned(g2, paid + " \u0644.\u0633", cx + cw - 300, y + 12);
            y += 18;
        }

        // Totals
        y += 5;
        g2.setColor(Colors.PRIMARY);
        g2.setStroke(new BasicStroke(1));
        g2.drawLine((int) cx + 10, (int) y, (int) (cx + cw - 10), (int) y);
        y += 15;

        BigDecimal total = calculateTotal();
        BigDecimal paidTotal = calculatePaid();
        BigDecimal remaining = total.subtract(paidTotal);

        g2.setColor(Color.BLACK);
        g2.setFont(fInfoBold);
        drawRightAligned(g2, "\u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a: " + total.toPlainString() + " \u0644.\u0633", cx + cw - MARGIN, y);
        y += 18;
        drawRightAligned(g2, "\u0627\u0644\u0645\u062f\u0641\u0648\u0639: " + paidTotal.toPlainString() + " \u0644.\u0633", cx + cw - MARGIN, y);
        y += 18;
        g2.setColor(remaining.compareTo(BigDecimal.ZERO) > 0 ? Colors.ERROR : Colors.SUCCESS);
        drawRightAligned(g2, "\u0627\u0644\u0628\u0627\u0642\u064a: " + remaining.toPlainString() + " \u0644.\u0633", cx + cw - MARGIN, y);
        y += 25;

        // Footer
        g2.setColor(Colors.PRIMARY);
        g2.setStroke(new BasicStroke(1));
        g2.drawLine((int) cx + 10, (int) (pf.getHeight() - MARGIN - 30), (int) (cx + cw - 10), (int) (pf.getHeight() - MARGIN - 30));

        g2.setColor(new Color(80, 80, 80));
        g2.setFont(fFooter);
        drawCentered(g2, "\u062d\u0644\u0628 - \u062f\u0648\u0627\u0631 \u0627\u0644\u0643\u0627\u0628\u0631\u064a - \u0645\u0642\u0627\u0628\u0644 \u0645\u062f\u064a\u0631\u064a\u0629 \u0627\u0644\u0627\u0635\u0644\u0627\u062d \u0627\u0644\u0632\u0631\u0627\u0639\u064a",
            cx, pf.getHeight() - MARGIN - 22, cw, fFooter);
        drawCentered(g2, "\u0645\u0648\u0628\u0627\u064a\u0644/ \u0648\u0627\u062a\u0633 \u0627\u0628 0954445876",
            cx, pf.getHeight() - MARGIN - 12, cw, fFooter);

        return Printable.PAGE_EXISTS;
    }

    private void drawCentered(Graphics2D g2, String text, double x, double y, double width, Font font) {
        FontRenderContext frc = g2.getFontRenderContext();
        Rectangle2D bounds = font.getStringBounds(text, frc);
        double tx = x + (width - bounds.getWidth()) / 2;
        g2.drawString(text, (int) tx, (int) (y + bounds.getHeight()));
    }

    private void drawRightAligned(Graphics2D g2, String text, double x, double y) {
        FontRenderContext frc = g2.getFontRenderContext();
        Rectangle2D bounds = g2.getFont().getStringBounds(text, frc);
        g2.drawString(text, (int) (x - bounds.getWidth()), (int) (y + bounds.getHeight()));
    }
}
