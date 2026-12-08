package com.server.xray.clinic.views.dialogs;

import com.server.xray.clinic.utils.Colors;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.print.PrintServiceLookup;
import javax.swing.*;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.image.BufferedImage;
import java.awt.print.*;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * معاينة الطباعة.
 *
 * المشاكل التي عولجت مقارنة بالنسخة السابقة:
 *  1. كانت كل صفحات المستند تُرسم دفعة واحدة بدقة 150 DPI قبل ظهور النافذة.
 *     صفحة A4 واحدة ≈ 8.7 ميغابايت في الذاكرة، فملف بـ 150 تقريراً كان يستهلك
 *     أكثر من 1.3 غيغابايت ويسبب OutOfMemoryError عند "طباعة الكل".
 *     الآن: رسم كسول لما هو ظاهر فقط + ذاكرة مؤقتة محدودة بعدد صفحات صغير.
 *  2. كان pdfFile.delete() يُنفَّذ قبل doc.close()، فيفشل الحذف على ويندوز
 *     وتتراكم ملفات report_*.pdf في مجلد TEMP.
 *     الآن: الإغلاق ثم الحذف، في مكان واحد بعد انتهاء النافذة.
 *  3. كانت الصفحات أعرض من النافذة والتمرير الأفقي معطّل، فتُقصّ الحواف.
 *     الآن: مقياس تلقائي ليطابق عرض النافذة، ويُعاد حسابه عند تغيير الحجم.
 */
public class PdfPreviewDialog {

    /** حد أقصى لعدد الصفحات المحفوظة في الذاكرة في أي لحظة. */
    private static final int CACHE_LIMIT = 6;
    private static final float MIN_SCALE = 0.35f;
    private static final float MAX_SCALE = 2.0f;
    /** دقة الطباعة (72 نقطة/إنش × المعامل). */
    private static final float PRINT_SCALE = 2.0f;

    public static void show(Window owner, File pdfFile, String jobName) {
        PDDocument doc = null;
        boolean[] printRequested = { false };

        try {
            doc = PDDocument.load(pdfFile);
            int pageCount = doc.getNumberOfPages();

            if (pageCount == 0) {
                ModernDialog.showWarning(owner, "\u0644\u0627 \u062a\u0648\u062c\u062f \u0635\u0641\u062d\u0627\u062a \u0644\u0644\u0637\u0628\u0627\u0639\u0629");
                return;
            }

            JDialog preview = new JDialog((Frame) owner,
                "\u0645\u0639\u0627\u064a\u0646\u0629 \u0627\u0644\u0637\u0628\u0627\u0639\u0629  (" + pageCount + " \u0635\u0641\u062d\u0629)", true);
            preview.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

            JPanel pagesPanel = new JPanel();
            pagesPanel.setLayout(new BoxLayout(pagesPanel, BoxLayout.Y_AXIS));
            pagesPanel.setBackground(new Color(180, 180, 180));
            pagesPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

            List<PageView> views = new ArrayList<PageView>(pageCount);
            float maxPtW = 1f;
            for (int i = 0; i < pageCount; i++) {
                PDPage page = doc.getPage(i);
                PDRectangle box = page.getCropBox();
                float ptW = box.getWidth();
                float ptH = box.getHeight();
                int rotation = page.getRotation();
                if (rotation == 90 || rotation == 270) {
                    float t = ptW; ptW = ptH; ptH = t;
                }
                if (ptW > maxPtW) maxPtW = ptW;

                PageView pv = new PageView(i, ptW, ptH);
                pv.setAlignmentX(Component.CENTER_ALIGNMENT);
                views.add(pv);
                pagesPanel.add(pv);
                if (i < pageCount - 1) pagesPanel.add(Box.createVerticalStrut(10));
            }

            JScrollPane scrollPane = new JScrollPane(pagesPanel);
            scrollPane.getViewport().setBackground(new Color(180, 180, 180));
            scrollPane.setBorder(BorderFactory.createEmptyBorder());
            scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
            scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
            scrollPane.getVerticalScrollBar().setUnitIncrement(24);

            JLabel lblPage = new JLabel();
            lblPage.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            lblPage.setForeground(new Color(70, 70, 70));

            final PreviewController controller =
                new PreviewController(doc, views, scrollPane.getViewport(), lblPage, maxPtW);

            scrollPane.getViewport().addChangeListener(new ChangeListener() {
                @Override public void stateChanged(ChangeEvent e) {
                    controller.updateVisible();
                }
            });
            scrollPane.addComponentListener(new ComponentAdapter() {
                @Override public void componentResized(ComponentEvent e) {
                    controller.fitToWidth();
                }
            });

            // ---------- الأزرار ----------
            JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 10));
            btnPanel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            btnPanel.setBackground(new Color(245, 245, 245));

            JButton btnPrintAction = styled("\u0637\u0628\u0627\u0639\u0629", Colors.PRIMARY);
            btnPrintAction.addActionListener(e -> {
                printRequested[0] = true;
                preview.dispose();
            });

            final File previewFile = pdfFile;
            JButton btnSavePdf = styled("\u062d\u0641\u0638 PDF", Colors.SUCCESS);
            btnSavePdf.addActionListener(e -> {
                JFileChooser fc = new JFileChooser();
                fc.setDialogTitle("\u062d\u0641\u0638 \u0645\u0644\u0641 PDF");
                fc.setSelectedFile(new File(jobName.replaceAll("[\\\\/:*?\"<>|]", "_") + ".pdf"));
                javax.swing.filechooser.FileNameExtensionFilter pdfFilter =
                    new javax.swing.filechooser.FileNameExtensionFilter("PDF Files", "pdf");
                fc.setFileFilter(pdfFilter);
                if (fc.showSaveDialog(preview) != JFileChooser.APPROVE_OPTION) return;
                File out = fc.getSelectedFile();
                if (!out.getName().toLowerCase().endsWith(".pdf")) {
                    out = new File(out.getAbsolutePath() + ".pdf");
                }
                try {
                    java.nio.file.Files.copy(previewFile.toPath(), out.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    ModernDialog.showSuccess(owner,
                        "\u062a\u0645 \u062d\u0641\u0638 \u0627\u0644\u0645\u0644\u0641 \u0628\u0646\u062c\u0627\u062d:\n" + out.getAbsolutePath());
                } catch (Exception ex) {
                    ModernDialog.showError(owner, "\u0641\u0634\u0644 \u062d\u0641\u0638 \u0645\u0644\u0641 PDF: " + ex.getMessage());
                }
            });

            JButton btnClosePreview = styled("\u0625\u063a\u0644\u0627\u0642", new Color(100, 100, 100));
            btnClosePreview.addActionListener(e -> preview.dispose());

            btnPanel.add(btnPrintAction);
            btnPanel.add(btnSavePdf);
            btnPanel.add(btnClosePreview);
            btnPanel.add(Box.createHorizontalStrut(15));
            btnPanel.add(lblPage);

            preview.getContentPane().setLayout(new BorderLayout());
            preview.getContentPane().add(scrollPane, BorderLayout.CENTER);
            preview.getContentPane().add(btnPanel, BorderLayout.SOUTH);
            preview.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

            Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
            preview.setSize(Math.min(780, screen.width - 80), Math.min(880, screen.height - 80));
            preview.setLocationRelativeTo(owner);

            // أول حساب للمقياس + رسم الصفحات الظاهرة بعد اكتمال التخطيط
            SwingUtilities.invokeLater(new Runnable() {
                @Override public void run() { controller.fitToWidth(); }
            });

            preview.setVisible(true);   // مُعطِّل: يعود بعد إغلاق النافذة

            controller.shutdown();      // إيقاف خيط الرسم وتحرير الصور

        } catch (Exception ex) {
            ModernDialog.showError(owner,
                "\u062d\u062f\u062b \u062e\u0637\u0623 \u0623\u062b\u0646\u0627\u0621 \u0627\u0644\u0645\u0639\u0627\u064a\u0646\u0629: " + ex.getMessage());
        } finally {
            // الترتيب مهم: يُغلق المستند أولاً ثم يُحذف الملف،
            // وإلا يفشل الحذف على ويندوز وتتراكم الملفات المؤقتة.
            if (doc != null) {
                try { doc.close(); } catch (Exception ignored) { }
            }
        }

        if (printRequested[0]) {
            print(owner, pdfFile, jobName);
        }

        try { pdfFile.delete(); } catch (Exception ignored) { }
    }

    private static JButton styled(String text, Color bg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFont(new Font("Segoe UI", Font.BOLD, 13));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setFocusPainted(false);
        return b;
    }

    // ==================== عرض صفحة واحدة ====================

    /** مكوّن صفحة: يعرف مقاسه الحقيقي، ويرسم صورة مؤقتة إن لم تُحمَّل بعد. */
    private static class PageView extends JComponent {
        final int index;
        final float ptW, ptH;
        private BufferedImage image;
        private boolean failed;

        PageView(int index, float ptW, float ptH) {
            this.index = index;
            this.ptW = ptW;
            this.ptH = ptH;
            applyScale(1f);
        }

        void applyScale(float scale) {
            int w = Math.max(1, Math.round(ptW * scale));
            int h = Math.max(1, Math.round(ptH * scale));
            Dimension d = new Dimension(w, h);
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
        }

        void setImage(BufferedImage img) {
            this.image = img;
            repaint();
        }

        BufferedImage getImage() { return image; }

        void setFailed(boolean f) { this.failed = f; repaint(); }

        @Override
        protected void paintComponent(Graphics g) {
            int w = getWidth(), h = getHeight();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, w, h);
            if (image != null) {
                g.drawImage(image, 0, 0, w, h, null);
            } else {
                g.setColor(new Color(150, 150, 150));
                g.setFont(new Font("Segoe UI", Font.PLAIN, 12));
                String msg = failed
                    ? "\u062a\u0639\u0630\u0631 \u0639\u0631\u0636 \u0627\u0644\u0635\u0641\u062d\u0629 " + (index + 1)
                    : "\u062c\u0627\u0631\u064d \u062a\u062d\u0645\u064a\u0644 \u0627\u0644\u0635\u0641\u062d\u0629 " + (index + 1) + " ...";
                FontMetrics fm = g.getFontMetrics();
                g.drawString(msg, (w - fm.stringWidth(msg)) / 2, h / 2);
            }
            g.setColor(new Color(120, 120, 120));
            g.drawRect(0, 0, w - 1, h - 1);
        }
    }

    // ==================== محرّك الرسم الكسول ====================

    private static class PreviewController {
        private final PDDocument doc;
        private final PDFRenderer renderer;
        private final List<PageView> pages;
        private final JViewport viewport;
        private final JLabel pageLabel;
        private final float maxPtW;

        /** خيط واحد فقط: PDFRenderer غير آمن للاستخدام المتزامن. */
        private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "pdf-preview-render");
            t.setDaemon(true);
            return t;
        });

        private final Set<Integer> pending = new LinkedHashSet<Integer>();
        private final LinkedHashSet<Integer> loaded = new LinkedHashSet<Integer>();

        private volatile boolean closed = false;
        private volatile long generation = 0;
        private float scale = 1f;

        PreviewController(PDDocument doc, List<PageView> pages, JViewport viewport,
                          JLabel pageLabel, float maxPtW) {
            this.doc = doc;
            this.renderer = new PDFRenderer(doc);
            this.pages = pages;
            this.viewport = viewport;
            this.pageLabel = pageLabel;
            this.maxPtW = maxPtW;
        }

        /** يحسب مقياساً يجعل أعرض صفحة تملأ عرض النافذة دون قص. */
        void fitToWidth() {
            if (closed) return;
            int available = viewport.getExtentSize().width - 24;
            if (available <= 0) return;
            float newScale = available / maxPtW;
            if (newScale < MIN_SCALE) newScale = MIN_SCALE;
            if (newScale > MAX_SCALE) newScale = MAX_SCALE;

            // تجاهل الفروق الطفيفة حتى لا يدور التخطيط على نفسه
            if (Math.abs(newScale - scale) / Math.max(scale, 0.01f) < 0.02f) {
                updateVisible();
                return;
            }

            scale = newScale;
            generation++;               // إلغاء أي رسم قيد التنفيذ بالمقياس القديم
            pending.clear();
            loaded.clear();
            for (PageView p : pages) {
                p.setImage(null);
                p.applyScale(scale);
            }
            Container parent = pages.get(0).getParent();
            if (parent != null) {
                parent.revalidate();
                parent.repaint();
            }
            SwingUtilities.invokeLater(this::updateVisible);
        }

        /** يرسم ما هو ظاهر (وصفحة قبله وبعده)، ويحرّر ما ابتعد عن الشاشة. */
        void updateVisible() {
            if (closed || pages.isEmpty()) return;

            Rectangle view = viewport.getViewRect();
            Rectangle window = new Rectangle(
                view.x, view.y - view.height / 2, view.width, view.height * 2);

            List<Integer> wanted = new ArrayList<Integer>();
            int firstVisible = -1;
            for (PageView p : pages) {
                Rectangle b = p.getBounds();
                if (firstVisible < 0 && b.intersects(view)) firstVisible = p.index;
                if (b.intersects(window) && wanted.size() < CACHE_LIMIT) {
                    wanted.add(Integer.valueOf(p.index));
                }
            }
            if (wanted.isEmpty()) wanted.add(Integer.valueOf(0));
            if (firstVisible < 0) firstVisible = wanted.get(0).intValue();

            if (pageLabel != null) {
                pageLabel.setText("\u0635\u0641\u062d\u0629 " + (firstVisible + 1)
                    + " \u0645\u0646 " + pages.size());
            }

            // تحرير الصفحات البعيدة -> هنا يتحدد سقف استهلاك الذاكرة
            for (PageView p : pages) {
                if (p.getImage() != null && !wanted.contains(Integer.valueOf(p.index))) {
                    p.setImage(null);
                    loaded.remove(Integer.valueOf(p.index));
                }
            }

            for (Integer idx : wanted) {
                PageView p = pages.get(idx.intValue());
                if (p.getImage() == null && !pending.contains(idx)) {
                    submit(idx.intValue());
                }
            }
        }

        private void submit(final int index) {
            final long gen = generation;
            final float renderScale = scale;
            pending.add(Integer.valueOf(index));
            worker.submit(new Runnable() {
                @Override public void run() {
                    if (closed || gen != generation) return;
                    BufferedImage img = null;
                    boolean ok = true;
                    try {
                        // ImageType.RGB بدل ARGB الافتراضي: ذاكرة أقل ولا حاجة لقناة الشفافية
                        img = renderer.renderImage(index, renderScale, ImageType.RGB);
                    } catch (Throwable t) {
                        ok = false;
                    }
                    final BufferedImage result = img;
                    final boolean success = ok;
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override public void run() {
                            pending.remove(Integer.valueOf(index));
                            if (closed || gen != generation) return;
                            PageView p = pages.get(index);
                            if (success && result != null) {
                                p.setImage(result);
                                loaded.add(Integer.valueOf(index));
                            } else {
                                p.setFailed(true);
                            }
                        }
                    });
                }
            });
        }

        void shutdown() {
            closed = true;
            generation++;
            worker.shutdownNow();
            try {
                worker.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            for (PageView p : pages) p.setImage(null);
            loaded.clear();
            pending.clear();
        }
    }

    // ==================== الطباعة ====================

    private static void print(Window owner, File pdfFile, String jobName) {
        PDDocument doc = null;
        try {
            doc = PDDocument.load(pdfFile);
            final int pageCount = doc.getNumberOfPages();
            if (pageCount == 0) {
                ModernDialog.showWarning(owner, "\u0644\u0627 \u062a\u0648\u062c\u062f \u0635\u0641\u062d\u0627\u062a \u0644\u0644\u0637\u0628\u0627\u0639\u0629");
                return;
            }

            if (PrintServiceLookup.lookupDefaultPrintService() == null) {
                ModernDialog.showError(owner, "\u0644\u0627 \u062a\u0648\u062c\u062f \u0637\u0627\u0628\u0639\u0629 \u0645\u062a\u0635\u0644\u0629");
                return;
            }

            PrinterJob job = PrinterJob.getPrinterJob();
            job.setJobName(jobName);

            final PDFRenderer renderer = new PDFRenderer(doc);

            job.setPrintable(new Printable() {
                @Override
                public int print(Graphics graphics, PageFormat pageFormat, int pageIndex) {
                    if (pageIndex >= pageCount) return Printable.NO_SUCH_PAGE;
                    BufferedImage image = null;
                    try {
                        // صفحة واحدة في الذاكرة في كل نداء، وتُحرَّر بعد الرسم
                        image = renderer.renderImage(pageIndex, PRINT_SCALE, ImageType.RGB);
                        Graphics2D g2 = (Graphics2D) graphics;
                        double ix = pageFormat.getImageableX();
                        double iy = pageFormat.getImageableY();
                        double iw = pageFormat.getImageableWidth();
                        double ih = pageFormat.getImageableHeight();
                        double scale = Math.min(iw / image.getWidth(), ih / image.getHeight());
                        int dw = (int) Math.round(image.getWidth() * scale);
                        int dh = (int) Math.round(image.getHeight() * scale);
                        int dx = (int) Math.round(ix + (iw - dw) / 2);
                        int dy = (int) Math.round(iy + (ih - dh) / 2);
                        g2.drawImage(image, dx, dy, dw, dh, null);
                        return Printable.PAGE_EXISTS;
                    } catch (Throwable ex) {
                        return Printable.NO_SUCH_PAGE;
                    } finally {
                        if (image != null) image.flush();
                    }
                }
            });

            if (job.printDialog()) {
                job.print();
            }
        } catch (Exception ex) {
            ModernDialog.showError(owner, "\u0641\u0634\u0644\u062a \u0627\u0644\u0637\u0628\u0627\u0639\u0629: " + ex.getMessage());
        } finally {
            if (doc != null) {
                try { doc.close(); } catch (Exception ignored) { }
            }
        }
    }
}
