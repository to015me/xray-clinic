package com.server.xray.clinic.utils;

import com.ibm.icu.text.ArabicShaping;
import com.ibm.icu.text.ArabicShapingException;

import java.text.Bidi;
import java.util.ArrayList;
import java.util.List;

/**
 * تحويل النص المنطقي (كما يكتبه المستخدم) إلى نص بصري جاهز للرسم في PDF.
 *
 * المشاكل التي يعالجها هذا الملف مقارنة بالنسخة السابقة:
 *  1. اتجاه الفقرة كان يُحدَّد من أول حرف قوي (DIRECTION_DEFAULT_LEFT_TO_RIGHT)،
 *     فأي سطر يبدأ بكلمة إنكليزية أو بقوس متبوع بإنكليزي كان ينقلب كاملاً.
 *     الآن الاتجاه صريح: عربي = RTL دائماً ما لم يطلب المستخدم LTR.
 *  2. كان النص يُعاد ترتيبه ككتلة واحدة ثم تُحاول الدالة مطابقة الكلمات لاستعادة
 *     التنسيق (تسطير/حجم)، وهي مطابقة تفشل مع تكرار الكلمات وتفقد التنسيق.
 *     الآن نُرجع مقاطع (Piece) مرقّمة بمعرّف التنسيق، فلا يضيع أي تنسيق.
 *  3. الأقواس داخل نص عربي تُعكس (mirroring) بشكل صحيح، وعلامات التشكيل
 *     تبقى ملتصقة بحرفها عند القلب (KEEP_BASE_COMBINING).
 */
public final class ArabicPdfUtil {

    private ArabicPdfUtil() { }

    /**
     * LAMALEF_NEAR مهم: يحافظ على طول النص بعد التشكيل (يضع فراغاً مكان
     * حرف لام-ألف المدموج) حتى تبقى فهارس التنسيق مطابقة حرفاً بحرف.
     *
     * لكن ذلك الفراغ فراغ حقيقي يُرسم ويأخذ عرضاً، فتخرج «الأول» في الـ PDF
     * على صورة «الأ ول». لذلك نستخرج مواضعه عبر {@link #ligatureSpaces} ونتجاهلها
     * عند الرسم والقياس، مع بقاء الفهارس سليمة كما هي.
     */
    private static final int SHAPING_OPTIONS =
        ArabicShaping.LETTERS_SHAPE | ArabicShaping.LAMALEF_NEAR;

    /** مقطع جاهز للرسم من اليسار إلى اليمين مع معرّف التنسيق الذي جاء منه. */
    public static final class Piece {
        public final String text;
        public final int styleId;

        public Piece(String text, int styleId) {
            this.text = text;
            this.styleId = styleId;
        }
    }

    // ==================== واجهة بسيطة (سطر بلا تنسيق) ====================

    /** يبقى للتوافق مع الاستدعاءات القديمة: يفترض أن الأساس عربي (RTL). */
    public static String convertArabicText(String input) {
        return convertArabicText(input, true);
    }

    /** يحوّل سطراً كاملاً إلى نص بصري. rtlBase=true للتقارير العربية. */
    public static String convertArabicText(String input, boolean rtlBase) {
        if (input == null || input.isEmpty()) return input;
        StringBuilder sb = new StringBuilder(input.length());
        for (Piece p : layout(input, null, rtlBase)) {
            sb.append(p.text);
        }
        return sb.toString();
    }

    // ==================== الواجهة الكاملة (سطر منسّق) ====================

    /**
     * يرتب سطراً منطقياً إلى مقاطع بصرية مرتبة من اليسار إلى اليمين.
     *
     * @param logical  النص المنطقي للسطر (بدون أسطر جديدة)
     * @param styleIds مصفوفة بطول النص: معرّف تنسيق كل حرف (أو null إن لا تنسيق)
     * @param rtlBase  اتجاه الفقرة: true = عربي/RTL، false = إنكليزي/LTR
     */
    public static List<Piece> layout(String logical, int[] styleIds, boolean rtlBase) {
        List<Piece> out = new ArrayList<Piece>();
        if (logical == null || logical.isEmpty()) return out;

        String shaped = shape(logical);
        // احتياط: إن غيّر التشكيل الطول لأي سبب، لا نخاطر بخلط فهارس التنسيق
        if (shaped.length() != logical.length()) {
            shaped = logical;
        }
        boolean[] drop = ligatureSpaces(logical, shaped);

        int flags = rtlBase ? Bidi.DIRECTION_RIGHT_TO_LEFT : Bidi.DIRECTION_LEFT_TO_RIGHT;
        Bidi bidi = new Bidi(logical, flags);

        if (bidi.isLeftToRight()) {
            appendRun(out, shaped, drop, styleIds, 0, shaped.length(), false);
            return out;
        }

        int runCount = bidi.getRunCount();
        byte[] levels = new byte[runCount];
        Integer[] order = new Integer[runCount];
        for (int i = 0; i < runCount; i++) {
            levels[i] = (byte) bidi.getRunLevel(i);
            order[i] = Integer.valueOf(i);
        }
        Bidi.reorderVisually(levels, 0, order, 0, runCount);

        for (int v = 0; v < runCount; v++) {
            int r = order[v].intValue();
            int start = bidi.getRunStart(r);
            int limit = bidi.getRunLimit(r);
            boolean rtlRun = (bidi.getRunLevel(r) & 1) == 1;
            appendRun(out, shaped, drop, styleIds, start, limit, rtlRun);
        }
        return out;
    }

    /**
     * مواضع الفراغ الذي أدخله دمج لام-ألف: فراغ في النص المشكّل لا يقابله فراغ
     * في النص الأصلي. لا ينتج التشكيل فراغاً من تلقاء نفسه إلا في هذه الحالة،
     * فالفراغات التي كتبها المستخدم تبقى سليمة دائماً.
     *
     * @return مصفوفة بطول النص، أو null إن لم يوجد أي فراغ دمج
     */
    public static boolean[] ligatureSpaces(String logical, String shaped) {
        if (logical == null || shaped == null) return null;
        if (shaped.length() != logical.length()) return null;
        boolean[] drop = null;
        for (int i = 0; i < shaped.length(); i++) {
            if (shaped.charAt(i) == ' ' && logical.charAt(i) != ' ') {
                if (drop == null) drop = new boolean[shaped.length()];
                drop[i] = true;
            }
        }
        return drop;
    }

    /** يقسم مقطعاً bidi واحداً إلى مقاطع متجانسة التنسيق ويضيفها بالترتيب البصري. */
    private static void appendRun(List<Piece> out, String shaped, boolean[] drop, int[] styleIds,
                                  int start, int limit, boolean rtlRun) {
        if (start >= limit) return;

        List<int[]> segments = new ArrayList<int[]>(); // {from, to, styleId}
        int i = start;
        while (i < limit) {
            int sid = styleAt(styleIds, i);
            int j = i + 1;
            while (j < limit && styleAt(styleIds, j) == sid) j++;
            segments.add(new int[]{i, j, sid});
            i = j;
        }

        if (rtlRun) {
            for (int k = segments.size() - 1; k >= 0; k--) {
                int[] sg = segments.get(k);
                String piece = slice(shaped, drop, sg[0], sg[1]);
                if (!piece.isEmpty()) out.add(new Piece(reverseAndMirror(piece), sg[2]));
            }
        } else {
            for (int k = 0; k < segments.size(); k++) {
                int[] sg = segments.get(k);
                String piece = slice(shaped, drop, sg[0], sg[1]);
                if (!piece.isEmpty()) out.add(new Piece(piece, sg[2]));
            }
        }
    }

    /** يقتطع [from, to) من النص المشكّل متجاوزاً فراغات دمج لام-ألف. */
    private static String slice(String shaped, boolean[] drop, int from, int to) {
        if (drop == null) return shaped.substring(from, to);
        StringBuilder sb = new StringBuilder(to - from);
        for (int i = from; i < to; i++) {
            if (!drop[i]) sb.append(shaped.charAt(i));
        }
        return sb.toString();
    }

    private static int styleAt(int[] styleIds, int index) {
        if (styleIds == null || index < 0 || index >= styleIds.length) return -1;
        return styleIds[index];
    }

    // ==================== أدوات مساعدة ====================

    /** تشكيل الحروف العربية بترتيبها المنطقي (لا يغيّر الترتيب ولا الطول). */
    public static String shape(String input) {
        if (input == null || input.isEmpty()) return input;
        try {
            return new ArabicShaping(SHAPING_OPTIONS).shape(input);
        } catch (ArabicShapingException e) {
            return input;
        }
    }

    /**
     * يقلب المقطع للعرض البصري مع:
     *  - عكس الأقواس والرموز المتناظرة (mirroring)
     *  - إبقاء علامات التشكيل ملتصقة بحرفها الأساسي
     */
    private static String reverseAndMirror(String s) {
        int n = s.length();
        List<String> clusters = new ArrayList<String>(n);
        int i = 0;
        while (i < n) {
            int startCluster = i;
            i += Character.charCount(s.codePointAt(i));
            while (i < n && isCombining(s.codePointAt(i))) {
                i += Character.charCount(s.codePointAt(i));
            }
            clusters.add(s.substring(startCluster, i));
        }
        StringBuilder sb = new StringBuilder(n);
        for (int k = clusters.size() - 1; k >= 0; k--) {
            String c = clusters.get(k);
            if (c.length() == 1) {
                sb.append(mirror(c.charAt(0)));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean isCombining(int cp) {
        int type = Character.getType(cp);
        return type == Character.NON_SPACING_MARK
            || type == Character.COMBINING_SPACING_MARK
            || type == Character.ENCLOSING_MARK;
    }

    /** الرموز المتناظرة الشائعة في التقارير الطبية. */
    private static char mirror(char c) {
        switch (c) {
            case '(':      return ')';
            case ')':      return '(';
            case '[':      return ']';
            case ']':      return '[';
            case '{':      return '}';
            case '}':      return '{';
            case '<':      return '>';
            case '>':      return '<';
            case '\u00AB': return '\u00BB'; // «  »
            case '\u00BB': return '\u00AB';
            case '\u2039': return '\u203A'; // ‹  ›
            case '\u203A': return '\u2039';
            case '\u2264': return '\u2265'; // ≤  ≥
            case '\u2265': return '\u2264';
            default:       return c;
        }
    }

    /** هل يحتوي النص على حروف عربية (يشمل الأشكال العربية المشكّلة). */
    public static boolean containsArabic(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x0600 && c <= 0x06FF)   // Arabic
             || (c >= 0x0750 && c <= 0x077F)   // Arabic Supplement
             || (c >= 0xFB50 && c <= 0xFDFF)   // Presentation Forms-A
             || (c >= 0xFE70 && c <= 0xFEFF)) {// Presentation Forms-B
                return true;
            }
        }
        return false;
    }
}
