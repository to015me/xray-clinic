package com.client.xray.clinic.utils;

import javax.swing.JTextPane;
import java.awt.ComponentOrientation;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.util.ArrayList;
import java.util.List;

public class ReportMarkup {

    public static final String MARKER_CENTER = "[C]";
    public static final String MARKER_LEFT = "[L]";
    public static final String MARKER_RTL = "[RTL]";
    public static final String MARKER_LTR = "[LTR]";

    private static final java.util.regex.Pattern SIZE_PATTERN =
        java.util.regex.Pattern.compile("^\\[S(\\d+)\\]");
    private static final java.util.regex.Pattern DIRECTION_PATTERN =
        java.util.regex.Pattern.compile("\\[(RTL|LTR)\\]");

    public static int parseFontSize(String markup) {
        if (markup == null) return 0;
        java.util.regex.Matcher m = SIZE_PATTERN.matcher(markup);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ex) {
                return 0;
            }
        }
        return 0;
    }

    public static String removeSizeMarker(String markup) {
        if (markup == null) return markup;
        return SIZE_PATTERN.matcher(markup).replaceFirst("");
    }

    public static String removeDirectionMarker(String markup) {
        if (markup == null) return markup;
        return DIRECTION_PATTERN.matcher(markup).replaceAll("");
    }

    public static class Segment {
        public String text;
        public boolean underline;
        public boolean bold;
        public int size;
        public String fontFamily;

        public Segment(String text, boolean underline) {
            this(text, underline, false, 0, null);
        }

        public Segment(String text, boolean underline, int size) {
            this(text, underline, false, size, null);
        }

        public Segment(String text, boolean underline, boolean bold, int size) {
            this(text, underline, bold, size, null);
        }

        public Segment(String text, boolean underline, boolean bold, int size, String fontFamily) {
            this.text = text;
            this.underline = underline;
            this.bold = bold;
            this.size = size;
            this.fontFamily = fontFamily;
        }
    }

    public static class Paragraph {
        public int alignment;
        public List<Segment> segments;

        public Paragraph(int alignment, List<Segment> segments) {
            this.alignment = alignment;
            this.segments = segments;
        }
    }

    // ==================================================================
    //  الفاصل بين الفقرات هو '\n' وحده. ولذلك يجب ألا يتسرّب أي '\n'
    //  أو '\r' إلى داخل نص المقاطع، وإلا صار فاصلاً ثانياً عند القراءة
    //  فظهر سطر فارغ بين كل سطرين. هذه الدالة هي الضمانة البنيوية لذلك.
    // ==================================================================
    private static String stripBreaks(String s) {
        if (s == null) return "";
        if (s.indexOf('\n') < 0 && s.indexOf('\r') < 0) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\n' && c != '\r') sb.append(c);
        }
        return sb.toString();
    }

    /** يوحّد نهايات الأسطر: CRLF و CR المفردة تصبح LF. */
    private static String normalizeNewlines(String s) {
        if (s == null) return "";
        if (s.indexOf('\r') < 0) return s;
        return s.replace("\r\n", "\n").replace('\r', '\n');
    }

    public static String toMarkup(StyledDocument doc, int fontSize) {
        return toMarkup(doc, fontSize, false);
    }

    public static String toMarkup(StyledDocument doc, int fontSize, boolean ltr) {
        if (doc == null || doc.getLength() == 0) return "";
        int eff = dominantSize(doc, fontSize);
        return "[S" + eff + "]" + (ltr ? MARKER_LTR : MARKER_RTL) + toMarkupBody(doc, eff);
    }

    public static boolean parseDirection(String markup) {
        if (markup == null) return false;
        java.util.regex.Matcher m = DIRECTION_PATTERN.matcher(markup);
        return m.find() && MARKER_LTR.equals(m.group(0));
    }

    private static int dominantSize(StyledDocument doc, int fallback) {
        try {
            int logicalSize = StyleConstants.getFontSize(doc.getLogicalStyle(0));
            Element root = doc.getDefaultRootElement();
            int len = doc.getLength();
            java.util.Map<Integer, Integer> counts = new java.util.HashMap<>();
            for (int p = 0; p < root.getElementCount(); p++) {
                Element para = root.getElement(p);
                int ps = para.getStartOffset();
                int pe = Math.min(para.getEndOffset(), len);
                if (pe < ps) continue;
                int i = ps;
                while (i < pe) {
                    Element el = doc.getCharacterElement(i);
                    int end = Math.min(el.getEndOffset(), pe);
                    if (end <= i) break;
                    int runSize = StyleConstants.getFontSize(el.getAttributes());
                    if (runSize <= 0) runSize = (logicalSize > 0) ? logicalSize : fallback;
                    counts.merge(runSize, end - i, Integer::sum);
                    i = end;
                }
            }
            int bestSize = fallback;
            int bestCount = -1;
            for (java.util.Map.Entry<Integer, Integer> e : counts.entrySet()) {
                if (e.getValue() > bestCount) {
                    bestCount = e.getValue();
                    bestSize = e.getKey();
                }
            }
            return bestSize;
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static String toMarkupBody(StyledDocument doc, int docSize) {
        try {
            StringBuilder sb = new StringBuilder();
            Element root = doc.getDefaultRootElement();
            int len = doc.getLength();

            for (int p = 0; p < root.getElementCount(); p++) {
                Element para = root.getElement(p);
                int ps = para.getStartOffset();
                int pe = Math.min(para.getEndOffset(), len);
                if (pe < ps) continue;

                // فاصل فقرة واحد لا أكثر — ولا شيء قبل الفقرة الأولى.
                // الفقرات الفارغة تُكتب كما هي حتى لا تضيع أسطر الطبيب الفارغة.
                if (p > 0) sb.append('\n');

                int align = StyleConstants.getAlignment(para.getAttributes());
                if (align == StyleConstants.ALIGN_CENTER) {
                    sb.append(MARKER_CENTER);
                } else if (align == StyleConstants.ALIGN_LEFT) {
                    sb.append(MARKER_LEFT);
                }

                int i = ps;
                while (i < pe) {
                    Element el = doc.getCharacterElement(i);
                    int end = Math.min(el.getEndOffset(), pe);
                    if (end <= i) break;

                    String t = stripBreaks(doc.getText(i, end - i));
                    if (t.isEmpty()) {
                        i = end;
                        continue;
                    }

                    int runSize = StyleConstants.getFontSize(el.getAttributes());
                    if (runSize <= 0) runSize = docSize;
                    boolean isBold = StyleConstants.isBold(el.getAttributes());
                    boolean isUnderline = StyleConstants.isUnderline(el.getAttributes());
                    String runFont = StyleConstants.getFontFamily(el.getAttributes());
                    boolean isNonDefaultFont = runFont != null && !runFont.equals("Segoe UI");

                    StringBuilder seg = new StringBuilder();
                    if (isNonDefaultFont) seg.append("<f").append(runFont).append(">");
                    if (runSize != docSize) seg.append("<s").append(runSize).append(">");
                    if (isBold) seg.append("<b>");
                    if (isUnderline) seg.append("<u>");
                    seg.append(escape(t));
                    if (isUnderline) seg.append("</u>");
                    if (isBold) seg.append("</b>");
                    if (runSize != docSize) seg.append("</s>");
                    if (isNonDefaultFont) seg.append("</f>");

                    sb.append(seg);
                    i = end;
                }
            }
            return sb.toString();
        } catch (BadLocationException ex) {
            return "";
        }
    }

    public static int applyTo(JTextPane pane, String markup) {
        if (markup == null) markup = "";
        pane.setComponentOrientation(parseDirection(markup)
            ? ComponentOrientation.LEFT_TO_RIGHT
            : ComponentOrientation.RIGHT_TO_LEFT);
        int fontSize = parseFontSize(markup);
        markup = removeSizeMarker(markup);
        List<Paragraph> paras = parseParagraphs(markup);

        StringBuilder plain = new StringBuilder();
        List<int[]> ranges = new ArrayList<>();
        List<int[]> sizeRanges = new ArrayList<>();
        List<int[]> boldRanges = new ArrayList<>();
        List<Object[]> fontRanges = new ArrayList<>();

        // كل فقرة تُكتب كما هي — بما فيها الفارغة — بفاصل سطر واحد بينها.
        for (int pi = 0; pi < paras.size(); pi++) {
            if (pi > 0) plain.append('\n');
            for (Segment s : paras.get(pi).segments) {
                int start = plain.length();
                String t = stripBreaks(unescape(s.text));
                plain.append(t);
                if (t.isEmpty()) continue;
                if (s.underline) ranges.add(new int[]{start, t.length()});
                if (s.bold) boldRanges.add(new int[]{start, t.length()});
                if (s.size > 0) sizeRanges.add(new int[]{start, t.length(), s.size});
                if (s.fontFamily != null) fontRanges.add(new Object[]{start, t.length(), s.fontFamily});
            }
        }

        pane.setText(plain.toString());
        StyledDocument doc = pane.getStyledDocument();

        if (fontSize > 0) {
            MutableAttributeSet fa = new SimpleAttributeSet();
            StyleConstants.setFontSize(fa, fontSize);
            doc.setCharacterAttributes(0, doc.getLength(), fa, true);
        }
        for (int[] sr : sizeRanges) {
            MutableAttributeSet a = new SimpleAttributeSet();
            StyleConstants.setFontSize(a, sr[2]);
            doc.setCharacterAttributes(sr[0], sr[1], a, false);
        }
        for (int[] r : ranges) {
            MutableAttributeSet a = new SimpleAttributeSet();
            StyleConstants.setUnderline(a, true);
            doc.setCharacterAttributes(r[0], r[1], a, false);
        }
        for (int[] br : boldRanges) {
            MutableAttributeSet a = new SimpleAttributeSet();
            StyleConstants.setBold(a, true);
            doc.setCharacterAttributes(br[0], br[1], a, false);
        }
        for (Object[] fr : fontRanges) {
            MutableAttributeSet a = new SimpleAttributeSet();
            StyleConstants.setFontFamily(a, (String) fr[2]);
            doc.setCharacterAttributes((int) fr[0], (int) fr[1], a, false);
        }

        // المحاذاة: فقرة بفقرة، والطول ينقص 1 حتى لا تتسرّب المحاذاة
        // إلى الفقرة التالية (كانت تنزلق سابقاً فتتوسّط أسطر لم يطلبها المستخدم).
        Element root = doc.getDefaultRootElement();
        int n = Math.min(paras.size(), root.getElementCount());
        for (int pi = 0; pi < n; pi++) {
            Element para = root.getElement(pi);
            int ps = para.getStartOffset();
            int pe = Math.min(para.getEndOffset(), doc.getLength());
            MutableAttributeSet a = new SimpleAttributeSet();
            StyleConstants.setAlignment(a, paras.get(pi).alignment);
            doc.setParagraphAttributes(ps, Math.max(0, pe - ps - 1), a, false);
        }
        return fontSize;
    }

    public static String plainText(String markup) {
        if (markup == null) return "";
        StringBuilder plain = new StringBuilder();
        List<Paragraph> paras = parseParagraphs(markup);
        for (int pi = 0; pi < paras.size(); pi++) {
            if (pi > 0) plain.append('\n');
            for (Segment s : paras.get(pi).segments) {
                plain.append(stripBreaks(unescape(s.text)));
            }
        }
        return plain.toString();
    }

    public static List<Paragraph> parseParagraphs(String markup) {
        List<Paragraph> paras = new ArrayList<>();
        if (markup == null || markup.isEmpty()) return paras;
        String cleaned = normalizeNewlines(removeSizeMarker(removeDirectionMarker(markup)));
        String[] raw = cleaned.split("\n", -1);
        for (String body : raw) {
            int align = StyleConstants.ALIGN_RIGHT;
            if (body.startsWith(MARKER_CENTER)) {
                align = StyleConstants.ALIGN_CENTER;
                body = body.substring(MARKER_CENTER.length());
            } else if (body.startsWith(MARKER_LEFT)) {
                align = StyleConstants.ALIGN_LEFT;
                body = body.substring(MARKER_LEFT.length());
            }
            paras.add(new Paragraph(align, parse(body)));
        }
        return paras;
    }

    public static List<Segment> parse(String markup) {
        List<Segment> segs = new ArrayList<>();
        if (markup == null || markup.isEmpty()) return segs;

        int i = 0;
        int n = markup.length();
        StringBuilder cur = new StringBuilder();

        boolean curUnderline = false;
        boolean curBold = false;
        int curSize = 0;
        String curFont = null;

        while (i < n) {
            char c = markup.charAt(i);
            if (c == '<') {
                int gt = markup.indexOf('>', i);
                if (gt > i) {
                    String tag = markup.substring(i + 1, gt);

                    boolean handled = true;
                    boolean newUnderline = curUnderline;
                    boolean newBold = curBold;
                    int newSize = curSize;
                    String newFont = curFont;

                    if (tag.equals("u")) {
                        newUnderline = true;
                    } else if (tag.equals("/u")) {
                        newUnderline = false;
                    } else if (tag.equals("b")) {
                        newBold = true;
                    } else if (tag.equals("/b")) {
                        newBold = false;
                    } else if (tag.equals("/s")) {
                        newSize = 0;
                    } else if (tag.length() > 1 && tag.charAt(0) == 's' && isAllDigits(tag, 1)) {
                        try {
                            newSize = Integer.parseInt(tag.substring(1));
                        } catch (NumberFormatException ex) {
                            newSize = curSize;
                        }
                    } else if (tag.equals("/f")) {
                        newFont = null;
                    } else if (tag.length() > 1 && tag.charAt(0) == 'f' && tag.charAt(1) != '/') {
                        newFont = tag.substring(1);
                    } else {
                        handled = false;
                    }

                    if (handled) {
                        if (cur.length() > 0) {
                            segs.add(new Segment(cur.toString(), curUnderline, curBold, curSize, curFont));
                            cur.setLength(0);
                        }
                        curUnderline = newUnderline;
                        curBold = newBold;
                        curSize = newSize;
                        curFont = newFont;
                        i = gt + 1;
                        continue;
                    }
                }
                cur.append(c);
                i++;
            } else {
                cur.append(c);
                i++;
            }
        }
        if (cur.length() > 0) segs.add(new Segment(cur.toString(), curUnderline, curBold, curSize, curFont));
        return segs;
    }

    private static boolean isAllDigits(String s, int from) {
        if (from >= s.length()) return false;
        for (int k = from; k < s.length(); k++) {
            if (!Character.isDigit(s.charAt(k))) return false;
        }
        return true;
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;");
    }

    private static String unescape(String s) {
        return s.replace("&lt;", "<").replace("&amp;", "&");
    }
}
