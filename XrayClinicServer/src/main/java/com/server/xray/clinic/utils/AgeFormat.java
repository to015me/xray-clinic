package com.server.xray.clinic.utils;

import java.time.LocalDate;
import java.time.Period;

/**
 * صياغة عمر المريض بالسنوات والأشهر والأيام.
 *
 * السبب: كان العرض بالسنوات وحدها، فرضيع عمره ثلاثة أشهر يظهر «0 سنة» — أو لا
 * يظهر شيء إطلاقاً في لوحة تقارير الأطباء التي كانت تُرجع نصاً فارغاً عند السنة
 * صفر. وفي عيادة أشعة يفرق عمر الرضيع بالأيام.
 *
 * الأرقام لاتينية دائماً (String.valueOf) اتساقاً مع بقية التطبيق بعد تثبيت اللغة.
 */
public final class AgeFormat {

    /**
     * يصف العمر انطلاقاً من تاريخ ميلاد بصيغة yyyy-MM-dd.
     *
     * @return مثل «35 سنة و4 أشهر و12 يوماً»، أو نص فارغ إن تعذّر التحليل
     */
    public static String describe(String birthDateIso) {
        return describe(birthDateIso, LocalDate.now());
    }

    /** الصيغة نفسها مع تحديد «اليوم» — لتسهيل الاختبار. */
    public static String describe(String birthDateIso, LocalDate today) {
        if (birthDateIso == null || birthDateIso.trim().isEmpty()) return "";
        try {
            LocalDate birth = LocalDate.parse(latinDigits(birthDateIso.trim()));
            if (birth.isAfter(today)) return "";          // تاريخ ميلاد مستقبلي: لا معنى له
            return describe(Period.between(birth, today));
        } catch (Exception e) {
            return "";
        }
    }

    private static String describe(Period p) {
        StringBuilder sb = new StringBuilder();
        append(sb, p.getYears(), "سنة", "سنتان",
               "سنوات", "سنة");
        append(sb, p.getMonths(), "شهر", "شهران",
               "أشهر", "شهراً");
        append(sb, p.getDays(), "يوم", "يومان",
               "أيام", "يوماً");
        // مولود اليوم: كل المكوّنات صفر
        if (sb.length() == 0) return "أقل من يوم";
        return sb.toString();
    }

    /**
     * يضيف مكوّناً بصيغة العدد العربية الصحيحة.
     *
     * العربية تميّز المفرد والمثنّى وجمع القلّة (3-10) وتمييز العدد الكبير (11+)،
     * فـ «2 سنة» و«3 سنة» و«11 سنوات» كلها خطأ.
     */
    private static void append(StringBuilder sb, int value,
                               String one, String two, String few, String many) {
        if (value <= 0) return;
        if (sb.length() > 0) sb.append(" و");        // واو العطف

        if (value == 1) {
            sb.append(one);
        } else if (value == 2) {
            sb.append(two);
        } else if (value <= 10) {
            sb.append(value).append(' ').append(few);
        } else {
            sb.append(value).append(' ').append(many);
        }
    }

    /** يحوّل الأرقام العربية-الهندية إلى لاتينية — حماية من أي صف قديم لم يُرحَّل. */
    private static String latinDigits(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int d = Character.digit(ch, 10);
            sb.append(d >= 0 ? (char) ('0' + d) : ch);
        }
        return sb.toString();
    }

    private AgeFormat() { }
}
