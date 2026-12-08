package com.server.xray.clinic.utils;

import com.server.xray.clinic.models.Patient;
import com.server.xray.clinic.models.XrayImage;
import com.server.xray.clinic.models.Visit;
import com.server.xray.clinic.network.ServerManager;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.text.SimpleDateFormat;
import javax.swing.text.StyleConstants;

public class PdfReportGenerator {

    /**
     * معامل تباعد الأسطر (ارتفاع السطر = حجم الخط × هذا المعامل).
     * 1.2 قريب من الارتفاع الطبيعي لخط تاهوما (~1.27) ومن تباعد المحرر،
     * فلا يخرج التقرير مفروداً أكثر مما كُتب.
     */
    private static final float LINE_SPACING = 1.2f;

    private static final String WIN_FONTS = "C:/Windows/Fonts/";

    private static final String[] FONT_CANDIDATES = {
        WIN_FONTS + "tahoma.ttf",
        WIN_FONTS + "arial.ttf",
        WIN_FONTS + "times.ttf"
    };

    private static final String[] BOLD_FONT_CANDIDATES = {
        WIN_FONTS + "tahomabd.ttf",
        WIN_FONTS + "arialbd.ttf",
        WIN_FONTS + "segoeuib.ttf",
        WIN_FONTS + "timesbd.ttf"
    };

    /** ربط أسماء الخطوط المعروضة في المحرر بملفات ويندوز: { عادي, عريض } */
    private static final Map<String, String[]> FONT_FILES = new HashMap<String, String[]>();
    static {
        FONT_FILES.put("segoe ui",           new String[]{"segoeui.ttf",       "segoeuib.ttf"});
        FONT_FILES.put("arial",              new String[]{"arial.ttf",         "arialbd.ttf"});
        FONT_FILES.put("times new roman",    new String[]{"times.ttf",         "timesbd.ttf"});
        FONT_FILES.put("tahoma",             new String[]{"tahoma.ttf",        "tahomabd.ttf"});
        FONT_FILES.put("verdana",            new String[]{"verdana.ttf",       "verdanab.ttf"});
        FONT_FILES.put("calibri",            new String[]{"calibri.ttf",       "calibrib.ttf"});
        FONT_FILES.put("courier new",        new String[]{"cour.ttf",          "courbd.ttf"});
        FONT_FILES.put("georgia",            new String[]{"georgia.ttf",       "georgiab.ttf"});
        FONT_FILES.put("candara",            new String[]{"candara.ttf",       "candarab.ttf"});
        FONT_FILES.put("corbel",             new String[]{"corbel.ttf",        "corbelb.ttf"});
        FONT_FILES.put("dubai",              new String[]{"dubai-regular.ttf", "dubai-bold.ttf"});
        FONT_FILES.put("traditional arabic", new String[]{"trado.ttf",         "tradbdo.ttf"});
        FONT_FILES.put("sakkal majalla",     new String[]{"majalla.ttf",       "majallab.ttf"});
        // Cambria بصيغة .ttc ولا يدعمها PDFBox مباشرة -> يسقط تلقائياً للخط الافتراضي
    }

    private static InputStream findFontStream() {
        InputStream is = PdfReportGenerator.class.getResourceAsStream("/fonts/tahoma.ttf");
        if (is != null) return is;
        for (String path : FONT_CANDIDATES) {
            File f = new File(path);
            if (f.exists()) {
                try { return new FileInputStream(f); } catch (Exception ignored) { }
            }
        }
        return null;
    }

    private static InputStream findBoldFontStream() {
        InputStream is = PdfReportGenerator.class.getResourceAsStream("/fonts/tahomabd.ttf");
        if (is != null) return is;
        for (String path : BOLD_FONT_CANDIDATES) {
            File f = new File(path);
            if (f.exists()) {
                try { return new FileInputStream(f); } catch (Exception ignored) { }
            }
        }
        return null;
    }

    // ==================== إدارة الخطوط ====================

    /** يحمّل خطوط المستند مرة واحدة ويخزّنها، مع سقوط آمن للخط الافتراضي. */
    private static class FontKit {
        private final PDDocument doc;
        private final PDType0Font base;
        private final PDType0Font baseBold;
        private final Map<String, PDType0Font> cache = new HashMap<String, PDType0Font>();

        FontKit(PDDocument doc) throws IOException {
            this.doc = doc;
            InputStream fs = findFontStream();
            if (fs == null) throw new IOException("No TTF font found for Arabic");
            PDType0Font b;
            try {
                b = PDType0Font.load(doc, fs, true);
            } finally {
                try { fs.close(); } catch (IOException ignored) { }
            }
            this.base = b;

            PDType0Font bb = null;
            InputStream bs = findBoldFontStream();
            if (bs != null) {
                try {
                    bb = PDType0Font.load(doc, bs, true);
                } catch (Exception ignored) {
                    bb = null;
                } finally {
                    try { bs.close(); } catch (IOException ignored) { }
                }
            }
            if (bb != null) {
                this.baseBold = bb;
            } else {
                System.err.println("[PDF] Warning: Could not load bold font - bold text will render as regular. " +
                                   "Add tahomabd.ttf to resources/fonts/");
                this.baseBold = b;
            }
        }

        PDType0Font get(String family, boolean bold) {
            if (family == null || family.trim().isEmpty()) {
                return bold ? baseBold : base;
            }
            String key = family.trim().toLowerCase() + (bold ? "#b" : "#r");
            if (cache.containsKey(key)) return cache.get(key);

            PDType0Font resolved = null;
            String[] files = FONT_FILES.get(family.trim().toLowerCase());
            if (files != null) {
                String file = bold ? files[1] : files[0];
                resolved = tryLoad(WIN_FONTS + file);
                if (resolved == null && bold) resolved = tryLoad(WIN_FONTS + files[0]);
            }
            if (resolved == null) resolved = bold ? baseBold : base;
            cache.put(key, resolved);
            return resolved;
        }

        /** عيّنة أشكال الحروف العربية المشكّلة التي ينتجها محوّل ICU. */
        private static final String ARABIC_SHAPE_PROBE = "\uFE8D\uFE95\uFEDF\uFEE4\uFEF2";
        private final Map<String, Boolean> capableCache = new HashMap<String, Boolean>();

        /** هل يدعم خط العائلة أشكال الحروف العربية المشكّلة كاملة؟ */
        boolean arabicCapable(String family, boolean bold) {
            if (family == null || family.trim().isEmpty()) return true;
            String key = family.trim().toLowerCase() + (bold ? "#b" : "#r");
            Boolean ok = capableCache.get(key);
            if (ok == null) {
                try {
                    get(family, bold).getStringWidth(ARABIC_SHAPE_PROBE);
                    ok = Boolean.TRUE;
                } catch (Exception e) {
                    ok = Boolean.FALSE;
                }
                capableCache.put(key, ok);
            }
            return ok.booleanValue();
        }

        private PDType0Font tryLoad(String path) {
            File f = new File(path);
            if (!f.exists()) return null;
            InputStream in = null;
            try {
                in = new FileInputStream(f);
                return PDType0Font.load(doc, in, true);
            } catch (Exception e) {
                return null;
            } finally {
                if (in != null) { try { in.close(); } catch (IOException ignored) { } }
            }
        }
    }

    /** ينظّف الأحرف غير الموجودة في الخط حتى لا ينهار توليد الـ PDF. */
    private static String sanitize(PDFont font, String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            font.getStringWidth(s);
            return s;
        } catch (Exception e) {
            StringBuilder sb = new StringBuilder(s.length());
            int i = 0;
            while (i < s.length()) {
                int cp = s.codePointAt(i);
                String ch = new String(Character.toChars(cp));
                try {
                    font.getStringWidth(ch);
                    sb.append(ch);
                } catch (Exception ignored) {
                    sb.append(' ');
                }
                i += Character.charCount(cp);
            }
            return sb.toString();
        }
    }

    private static float widthOf(PDFont font, String s, float size) {
        try {
            return font.getStringWidth(s) / 1000f * size;
        } catch (Exception e) {
            return 0f;
        }
    }

    // ==================== نموذج الكلمة المنسّقة ====================

    /** تنسيق واحد (بلا نص) كما جاء من محرر التقرير. */
    private static class Style {
        final boolean underline;
        final boolean bold;
        final int size;        // 0 = حجم الأساس
        final String family;   // null = الخط الافتراضي

        Style(boolean underline, boolean bold, int size, String family) {
            this.underline = underline;
            this.bold = bold;
            this.size = size;
            this.family = family;
        }

        boolean sameAs(Style o) {
            if (o == null) return false;
            if (underline != o.underline || bold != o.bold || size != o.size) return false;
            return family == null ? o.family == null : family.equals(o.family);
        }
    }

    /**
     * فقرة كاملة كتيّار حروف متصل + تنسيق كل حرف.
     *
     * هذا هو جوهر الإصلاح: النسخة السابقة كانت تقطّع كل مقطع منسّق عند الفراغات
     * ثم تعيد وصل كل القطع بفراغ واحد، فتُقحم فراغات لم يكتبها المستخدم كلما وقع
     * حدّ تنسيق بجوار علامة ترقيم. مثال: «التصوير (CT) للدماغ» مع تسطير CT فقط
     * كان يخرج «التصوير ( CT ) للدماغ».
     * هنا تبقى حروف المستخدم كما كتبها تماماً، والتنسيق يُنقل عبر مصفوفة موازية.
     */
    private static class StyledText {
        final String text;       // النص المنطقي كما كتبه المستخدم حرفاً بحرف
        final String shaped;     // نفس النص بعد تشكيل الحروف العربية (بنفس الطول)
        final boolean[] ligSpace; // فراغات دمج لام-ألف: لا تُقاس ولا تُرسم (قد تكون null)
        final int[] styleIds;    // معرّف تنسيق كل حرف
        final List<Style> styles;

        StyledText(String text, int[] styleIds, List<Style> styles) {
            this.text = text;
            this.styleIds = styleIds;
            this.styles = styles;
            String sh = ArabicPdfUtil.shape(text);
            // احتياط: لا نخاطر بخلط الفهارس إن تغيّر الطول لأي سبب
            this.shaped = (sh != null && sh.length() == text.length()) ? sh : text;
            this.ligSpace = ArabicPdfUtil.ligatureSpaces(text, this.shaped);
        }

        /** المقطع المشكّل الجاهز للقياس، بلا فراغات دمج لام-ألف. */
        String shapedRange(int from, int to) {
            if (ligSpace == null) return shaped.substring(from, to);
            StringBuilder sb = new StringBuilder(to - from);
            for (int i = from; i < to; i++) {
                if (!ligSpace[i]) sb.append(shaped.charAt(i));
            }
            return sb.toString();
        }

        int length() { return text.length(); }

        Style styleAt(int index) {
            if (index < 0 || index >= styleIds.length) return DEFAULT_STYLE;
            return styleOf(styleIds[index]);
        }

        Style styleOf(int styleId) {
            if (styleId < 0 || styleId >= styles.size()) return DEFAULT_STYLE;
            return styles.get(styleId);
        }
    }

    private static final Style DEFAULT_STYLE = new Style(false, false, 0, null);

    private static boolean isBreakable(char c) {
        return c == ' ' || c == '\t' || c == '\n';
    }

    // ==================== PAGE HELPER ====================

    private static class PageHelper {
        PDDocument doc;
        PDPageContentStream cs;
        FontKit fonts;
        float pageW, pageH, margin, rightX, contentW, headerEndY;
        int pageNum = 0;
        String patientName, doctorName, visitDate, ageStr;

        PageHelper(PDDocument doc, FontKit fonts, float pageW, float pageH, float margin) {
            this.doc = doc;
            this.fonts = fonts;
            this.pageW = pageW;
            this.pageH = pageH;
            this.margin = margin;
            this.rightX = pageW - margin;
            this.contentW = pageW - 2 * margin;
        }

        void setPatientInfo(String patientName, String doctorName, String visitDate, String ageStr) {
            this.patientName = patientName;
            this.doctorName = doctorName;
            this.visitDate = visitDate;
            this.ageStr = ageStr;
        }

        void startNewPage(boolean isFirst) throws IOException {
            if (cs != null) cs.close();
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            cs = new PDPageContentStream(doc, page);
            pageNum++;
            if (isFirst) drawFullHeader(); else drawCompactHeader();
        }

        float getTopY() { return headerEndY; }

        void drawFullHeader() throws IOException {
            float y = pageH - margin;
            y -= 22;
            drawText(y, 16, "\u0627\u0644\u0639\u064a\u0627\u062f\u0629 \u0627\u0644\u0634\u0639\u0627\u0639\u064a\u0629 \u0627\u0644\u062a\u062e\u0635\u0635\u064a\u0629", true, true);
            y -= 10;
            drawLine(margin, y, pageW - margin, y, 25, 118, 210, 2);
            y -= 18;
            drawText(y, 9,
                "\u0631\u0646\u064a\u0646 \u0645\u063a\u0646\u0627\u0637\u064a\u0633\u064a 1.5 \u062a\u0633\u0644\u0627" +
                " - \u0637\u0628\u0642\u064a \u0645\u062d\u0648\u0631\u064a \u0645\u062a\u0639\u062f\u062f \u0627\u0644\u0634\u0631\u0627\u0626\u062d -" +
                " \u062a\u0635\u0648\u064a\u0631 \u0623\u0634\u0639\u0629 \u062f\u064a\u062c\u062a\u0627\u0644 -" +
                " \u0628\u0627\u0646\u0648\u0631\u0627\u0645\u0627 \u062f\u064a\u062c\u062a\u0627\u0644 -" +
                " \u0645\u0627\u0645\u0648\u063a\u0631\u0641\u064a",
                true, true);
            y -= 10;
            drawLine(margin, y, pageW - margin, y, 25, 118, 210, 2);
            y -= 22;
            drawText(y, 11, "\u0627\u0644\u0637\u0628\u064a\u0628 \u0627\u0644\u0645\u0639\u0627\u0644\u062c: " + nz(doctorName), false, false);
            y -= 22;
            drawText(y, 11, "\u0627\u0633\u0645 \u0627\u0644\u0645\u0631\u064a\u0636: " + nz(patientName), false, false);
            drawText(y, 11, "\u0627\u0644\u0639\u0645\u0631: " + nz(ageStr), true, false);
            drawTextLeft(y, 11, "\u062a\u0627\u0631\u064a\u062e \u0627\u0644\u0635\u0648\u0631\u0629: " + nz(visitDate));
            y -= 30;
            headerEndY = y;
        }

        void drawCompactHeader() throws IOException {
            float y = pageH - margin - 10;
            drawText(y, 10, "\u0627\u0644\u0639\u064a\u0627\u062f\u0629 \u0627\u0644\u0634\u0639\u0627\u0639\u064a\u0629 \u0627\u0644\u062a\u062e\u0635\u0635\u064a\u0629  |  \u0635\u0641\u062d\u0629 " + pageNum, true, false);
            y -= 8;
            drawLine(margin, y, pageW - margin, y, 200, 200, 200, 0.5f);
            y -= 15;
            drawText(y, 10, nz(patientName) + "  |  " + nz(visitDate), false, false);
            y -= 15;
            headerEndY = y;
        }

        void drawFooter() throws IOException {
            float fy = margin + 25;
            drawLine(margin, fy + 16, pageW - margin, fy + 16, 25, 118, 210, 1);
            drawText(fy + 2, 8, "\u062d\u0644\u0628 - \u062f\u0648\u0627\u0631 \u0627\u0644\u0643\u0627\u0628\u0631\u064a - \u0645\u0642\u0627\u0628\u0644 \u0645\u062f\u064a\u0631\u064a\u0629 \u0627\u0644\u0627\u0635\u0644\u0627\u062d \u0627\u0644\u0632\u0631\u0627\u0639\u064a", true, false);
            drawText(fy - 12, 8, "\u0645\u0648\u0628\u0627\u064a\u0644/ \u0648\u0627\u062a\u0633 \u0627\u0628 0954445876", true, false);
        }

        private String nz(String s) { return s != null ? s : ""; }

        float checkPageBreak(float y, float needed) throws IOException {
            if (y - needed < margin + 50) {
                drawFooter();
                startNewPage(false);
                return getTopY();
            }
            return y;
        }

        // ---------- رسم سطر بسيط (ترويسة/تذييل) ----------

        void drawText(float y, float fontSize, String text, boolean center, boolean bold) throws IOException {
            PDFont f = fonts.get(null, bold);
            String processed = sanitize(f, ArabicPdfUtil.convertArabicText(text, true));
            float textW = widthOf(f, processed, fontSize);
            float x = center ? (pageW / 2f - textW / 2f) : (rightX - textW);
            if (x < margin) x = margin;
            showText(f, fontSize, x, y, processed);
        }

        void drawTextLeft(float y, float fontSize, String text) throws IOException {
            PDFont f = fonts.get(null, false);
            String processed = sanitize(f, ArabicPdfUtil.convertArabicText(text, true));
            showText(f, fontSize, margin, y, processed);
        }

        private void showText(PDFont font, float size, float x, float y, String text) throws IOException {
            if (text == null || text.isEmpty()) return;
            cs.beginText();
            cs.setFont(font, size);
            cs.newLineAtOffset(x, y);
            cs.showText(text);
            cs.endText();
        }

        void drawLine(float x1, float y1, float x2, float y2,
                      int r, int g, int b, float width) throws IOException {
            cs.setStrokingColor(r, g, b);
            cs.setLineWidth(width);
            cs.moveTo(x1, y1);
            cs.lineTo(x2, y2);
            cs.stroke();
        }

        // ---------- رسم متن التقرير المنسّق ----------

        /**
         * يرسم محتوى التقرير مع الحفاظ على: التسطير، التغليظ، الحجم، الخط،
         * المحاذاة، واتجاه الفقرة (RTL/LTR) القادم من المحرر.
         */
        float drawReportMarkup(float startY, float baseSize, String markup) throws IOException {
            int ms = ReportMarkup.parseFontSize(markup);
            if (ms > 0) baseSize = ms;
            boolean ltr = ReportMarkup.parseDirection(markup);

            List<ReportMarkup.Paragraph> paras = ReportMarkup.parseParagraphs(markup);
            float y = startY;

            for (int pi = 0; pi < paras.size(); pi++) {
                ReportMarkup.Paragraph para = paras.get(pi);
                int align = para.alignment;
                // في وضع LTR: المحاذاة الافتراضية (يمين) تصبح يسار
                if (ltr && align == StyleConstants.ALIGN_RIGHT) {
                    align = StyleConstants.ALIGN_LEFT;
                }

                StyledText st = buildStyledText(para);
                if (st.length() == 0) {
                    // سطر فارغ: يأخذ ارتفاع سطر كاملاً كما في المحرر تماماً،
                    // فما يراه الطبيب على الشاشة هو ما يخرج في الـ PDF.
                    float lead = baseSize * LINE_SPACING;
                    y = checkPageBreak(y, lead);
                    y -= lead;
                    continue;
                }

                // ارتفاع السطر الموحّد للفقرة كلها: يعتمد على حجم الأساس فقط،
                // فلا تظهر فجوات غير متساوية بين الأسطر ذات الحجم نفسه.
                float baseLead = baseSize * LINE_SPACING;
                List<int[]> lines = wrap(st, baseSize);
                for (int li = 0; li < lines.size(); li++) {
                    int from = lines.get(li)[0];
                    int to = lines.get(li)[1];
                    // لا نوسّع السطر إلا إذا احتوى فعلاً نصاً أكبر من الأساس،
                    // وبمقدار الفرق فقط لا بقفزة كاملة.
                    float lineMax = maxSize(st, from, to, baseSize);
                    float lead = baseLead;
                    if (lineMax > baseSize) {
                        lead += (lineMax - baseSize) * LINE_SPACING;
                    }
                    y = checkPageBreak(y, lead);
                    drawStyledRange(y, baseSize, st, from, to, align, !ltr);
                    y -= lead;
                }
            }
            return y;
        }

        /**
         * يحوّل فقرة إلى تيّار حروف متصل + معرّف تنسيق لكل حرف،
         * دون أي تقطيع أو إعادة وصل — فتبقى الفراغات وعلامات الترقيم كما كتبها المستخدم.
         */
        private StyledText buildStyledText(ReportMarkup.Paragraph para) {
            StringBuilder sb = new StringBuilder();
            List<Integer> ids = new ArrayList<Integer>();
            List<Style> styles = new ArrayList<Style>();

            for (ReportMarkup.Segment seg : para.segments) {
                if (seg.text == null || seg.text.isEmpty()) continue;

                Style style = new Style(seg.underline, seg.bold, seg.size, seg.fontFamily);
                int sid = -1;
                for (int k = 0; k < styles.size(); k++) {
                    if (styles.get(k).sameAs(style)) { sid = k; break; }
                }
                if (sid < 0) {
                    styles.add(style);
                    sid = styles.size() - 1;
                }

                String t = seg.text;
                for (int c = 0; c < t.length(); c++) {
                    char ch = t.charAt(c);
                    if (ch == '\r' || ch == '\n') continue;
                    sb.append(ch);
                    ids.add(Integer.valueOf(sid));
                }
            }

            int[] styleIds = new int[ids.size()];
            for (int i = 0; i < styleIds.length; i++) styleIds[i] = ids.get(i).intValue();
            return new StyledText(sb.toString(), styleIds, styles);
        }

        private float sizeOf(Style s, float baseSize) {
            return s.size > 0 ? s.size : baseSize;
        }

        private PDFont fontOf(Style s) {
            return fonts.get(s.family, s.bold);
        }

        /**
         * الخط الفعلي للرسم: إذا كان خط العائلة المختار لا يدعم أشكال الحروف
         * العربية المشكّلة (مثل Verdana/Candara/Corbel/Georgia) يُرسم المقطع
         * بالخط الأساس بدلاً من أن تتحول حروفه إلى فراغات في الـ PDF.
         */
        private PDFont effectiveFont(Style s, String shapedText) {
            PDFont f = fontOf(s);
            if (f == null) return fonts.get(null, s.bold);
            if (shapedText != null && !shapedText.isEmpty()
                    && ArabicPdfUtil.containsArabic(shapedText)
                    && !fonts.arabicCapable(s.family, s.bold)) {
                return fonts.get(null, s.bold);
            }
            return f;
        }

        /** عرض المجال [from, to) بقياس كل مجموعة حروف متجانسة التنسيق على حدة. */
        private float measure(StyledText st, int from, int to, float baseSize) {
            float total = 0;
            int i = from;
            while (i < to) {
                int sid = st.styleIds[i];
                int j = i + 1;
                while (j < to && st.styleIds[j] == sid) j++;
                Style s = st.styleOf(sid);
                String piece = st.shapedRange(i, j);
                PDFont f = effectiveFont(s, piece);
                total += widthOf(f, sanitize(f, piece), sizeOf(s, baseSize));
                i = j;
            }
            return total;
        }

        private float maxSize(StyledText st, int from, int to, float baseSize) {
            float m = baseSize;
            for (int i = from; i < to; i++) {
                float s = sizeOf(st.styleAt(i), baseSize);
                if (s > m) m = s;
            }
            return m;
        }

        /**
         * يقسّم الفقرة إلى أسطر عند الفراغات، ويُرجع مجالات [بداية، نهاية)
         * على النص الأصلي — بلا نسخ ولا إعادة تركيب.
         */
        private List<int[]> wrap(StyledText st, float baseSize) {
            List<int[]> lines = new ArrayList<int[]>();
            String s = st.text;
            int n = s.length();

            int start = 0;
            while (start < n && isBreakable(s.charAt(start))) start++;
            if (start >= n) {
                lines.add(new int[]{0, 0});
                return lines;
            }

            while (start < n) {
                int lastFit = -1;
                int probe = start;

                while (probe < n) {
                    int wordEnd = probe;
                    while (wordEnd < n && !isBreakable(s.charAt(wordEnd))) wordEnd++;
                    if (wordEnd == probe) wordEnd++;   // حماية من التوقف

                    if (measure(st, start, wordEnd, baseSize) > contentW) break;

                    lastFit = wordEnd;
                    int k = wordEnd;
                    while (k < n && isBreakable(s.charAt(k))) k++;
                    probe = k;
                }

                int end;
                if (lastFit > start) {
                    end = lastFit;
                } else {
                    // كلمة واحدة أعرض من السطر -> قصّ بالحرف حتى لا تخرج عن الهامش
                    end = start + 1;
                    while (end < n && measure(st, start, end + 1, baseSize) <= contentW) end++;
                }

                lines.add(new int[]{start, end});

                int next = end;
                while (next < n && isBreakable(s.charAt(next))) next++;
                start = (next > end) ? next : end;
            }

            if (lines.isEmpty()) lines.add(new int[]{0, 0});
            return lines;
        }

        private float alignX(int align, float totalW) {
            float x0;
            switch (align) {
                case StyleConstants.ALIGN_CENTER:
                    x0 = pageW / 2f - totalW / 2f;
                    break;
                case StyleConstants.ALIGN_LEFT:
                    x0 = margin;
                    break;
                default:
                    x0 = rightX - totalW;
            }
            return x0 < margin ? margin : x0;
        }

        /**
         * يمرّر المجال [from, to) على خوارزمية BiDi ثم يرسم المقاطع الناتجة
         * من اليسار إلى اليمين، كل مقطع بتنسيقه الأصلي.
         */
        private void drawStyledRange(float y, float baseSize, StyledText st,
                                     int from, int to, int align, boolean rtlBase)
                throws IOException {
            if (to <= from) return;

            String logical = st.text.substring(from, to);
            int[] ids = new int[to - from];
            System.arraycopy(st.styleIds, from, ids, 0, to - from);

            List<ArabicPdfUtil.Piece> pieces = ArabicPdfUtil.layout(logical, ids, rtlBase);

            // القياس أولاً لضبط المحاذاة
            float totalW = 0;
            float[] widths = new float[pieces.size()];
            String[] texts = new String[pieces.size()];
            PDFont[] usedFonts = new PDFont[pieces.size()];
            for (int i = 0; i < pieces.size(); i++) {
                ArabicPdfUtil.Piece p = pieces.get(i);
                Style s = st.styleOf(p.styleId);
                PDFont f = effectiveFont(s, p.text);
                usedFonts[i] = f;
                texts[i] = sanitize(f, p.text);
                widths[i] = widthOf(f, texts[i], sizeOf(s, baseSize));
                totalW += widths[i];
            }

            float x = alignX(align, totalW);
            for (int i = 0; i < pieces.size(); i++) {
                Style s = st.styleOf(pieces.get(i).styleId);
                float size = sizeOf(s, baseSize);
                showText(usedFonts[i], size, x, y, texts[i]);
                if (s.underline && !texts[i].trim().isEmpty()) {
                    float uy = y - Math.max(2f, size * 0.15f);
                    drawLine(x, uy, x + widths[i], uy, 0, 0, 0, 0.6f);
                }
                x += widths[i];
            }
        }

        void close() throws IOException {
            if (cs == null) return;
            drawFooter();
            cs.close();
            cs = null;
        }
    }

    // ==================== GENERATE ====================

    public static File generateMedicalReport(Patient patient, int visitId,
                                             String reportType, String reportContent,
                                             float reportFontSize) throws Exception {
        File outputFile = File.createTempFile("report_", ".pdf");
        outputFile.deleteOnExit();

        PDDocument doc = new PDDocument();
        try {
            float pageW = PDRectangle.A4.getWidth();
            float pageH = PDRectangle.A4.getHeight();
            float margin = 50;

            FontKit fonts = new FontKit(doc);
            PageHelper ph = new PageHelper(doc, fonts, pageW, pageH, margin);

            String doctorName = "";
            try {
                synchronized (ServerManager.getDatabaseLock()) {
                    List<XrayImage> imgs = ServerManager.getXrayImageDAO().getByVisitId(visitId);
                    if (imgs != null && !imgs.isEmpty() && imgs.get(0).getDoctorName() != null) {
                        doctorName = imgs.get(0).getDoctorName();
                    }
                }
            } catch (Exception ignored) { }

            // بالسنوات والأشهر والأيام: شرط > 0 كان يحذف عمر الرضيع
            // من التقرير المطبوع تماماً
            String ageStr = patient.getAgeText();

            String visitDate = "";
            try {
                Visit v;
                synchronized (ServerManager.getDatabaseLock()) {
                    v = ServerManager.getVisitDAO().getById(visitId);
                }
                if (v != null && v.getCreatedAt() != null) {
                    visitDate = new SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(v.getCreatedAt());
                }
            } catch (Exception ignored) { }

            ph.setPatientInfo(patient.getPatientName(), doctorName, visitDate, ageStr);
            ph.startNewPage(true);
            drawReportBody(ph, ph.getTopY(), reportFontSize, reportContent);
            ph.close();

            doc.save(outputFile);
        } finally {
            doc.close();
        }
        return outputFile;
    }

    // ==================== BATCH ====================

    public static class ReportBatchItem {
        public String patientName;
        public String doctorName;
        public String visitDate;
        public String ageStr;
        public String reportContent;

        public ReportBatchItem() { }

        public ReportBatchItem(String patientName, String doctorName, String visitDate,
                               String ageStr, String reportContent) {
            this.patientName = patientName;
            this.doctorName = doctorName;
            this.visitDate = visitDate;
            this.ageStr = ageStr;
            this.reportContent = reportContent;
        }
    }

    /** يولّد ملف PDF واحد: كل تقرير يبدأ في صفحة جديدة بترويسة كاملة. */
    public static File generateBatchReportsPDF(List<ReportBatchItem> items, float reportFontSize) throws Exception {
        if (items == null || items.isEmpty()) {
            throw new IOException("\u0644\u0627 \u062a\u0648\u062c\u062f \u062a\u0642\u0627\u0631\u064a\u0631 \u0644\u0644\u0637\u0628\u0627\u0639\u0629");
        }

        File outputFile = File.createTempFile("reports_", ".pdf");
        outputFile.deleteOnExit();

        PDDocument doc = new PDDocument();
        try {
            float pageW = PDRectangle.A4.getWidth();
            float pageH = PDRectangle.A4.getHeight();
            float margin = 50;

            FontKit fonts = new FontKit(doc);
            PageHelper ph = new PageHelper(doc, fonts, pageW, pageH, margin);

            for (int i = 0; i < items.size(); i++) {
                ReportBatchItem item = items.get(i);
                ph.setPatientInfo(
                    item.patientName != null ? item.patientName : "",
                    item.doctorName != null ? item.doctorName : "",
                    item.visitDate != null ? item.visitDate : "",
                    item.ageStr != null ? item.ageStr : "");
                ph.startNewPage(true);
                drawReportBody(ph, ph.getTopY(), reportFontSize, item.reportContent);
            }

            ph.close();
            doc.save(outputFile);
        } finally {
            doc.close();
        }
        return outputFile;
    }

    private static float drawReportBody(PageHelper ph, float y, float reportFontSize, String reportContent)
            throws IOException {
        if (reportContent == null || reportContent.trim().isEmpty()) return y;
        // خط فاصل رمادي بين الترويسة ومتن التقرير
        y = ph.checkPageBreak(y, 8 + reportFontSize + 7);
        y -= 8;
        ph.drawLine(ph.margin, y, ph.pageW - ph.margin, y, 200, 200, 200, 0.5f);
        y -= (reportFontSize + 7);
        return ph.drawReportMarkup(y, reportFontSize, reportContent);
    }
}
