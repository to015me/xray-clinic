package com.client.xray.clinic.utils;

import java.text.SimpleDateFormat;
import java.util.Locale;

/**
 * منسّقات تواريخ مضبوطة اللغة.
 *
 * السبب: {@code new SimpleDateFormat("yyyy-MM-dd")} بلا Locale يتبع الإعدادات الإقليمية
 * لويندوز. على ويندوز عربي (ar_SY) يُنتج أرقاماً عربية-هندية «٢٠٢٦-٠٩-١٨»، فتفشل كل
 * مقارنة نصية مع التواريخ التي تكتبها SQLite بأرقام لاتينية ويعود البحث فارغاً دائماً.
 *
 * {@code MainFrame.main} يضبط {@code Locale.Category.FORMAT} إلى ROOT فيغطي كل المواضع،
 * لكن {@code JXDatePicker.setFormats(String...)} يبني منسّقه من locale المكوّن لا من فئة
 * FORMAT، فيحتاج منسّقاً جاهزاً تُمرَّر له لغته صراحةً.
 */
public final class DateFmt {

    /**
     * منسّق جديد مضبوط اللغة (أرقام لاتينية دائماً) وغير متسامح.
     *
     * {@code setLenient(false)} ضروري: المنسّق المتسامح — وهو الافتراضي — يقبل
     * «2026-13-45» ويحوّله صامتاً إلى «2027-02-14»، فيتحوّل خطأ طباعي في تاريخ
     * الميلاد إلى تاريخ صحيح المظهر وخاطئ تماماً. مع المنع يُرفض المدخل ويظهر
     * للمستخدم أنه غير صالح.
     */
    public static SimpleDateFormat of(String pattern) {
        SimpleDateFormat fmt = new SimpleDateFormat(pattern, Locale.ROOT);
        fmt.setLenient(false);
        return fmt;
    }

    /** طابع زمني صالح كاسم ملف — يُستخدم لتسمية النسخ الاحتياطية. */
    public static String fileStamp(java.util.Date when) {
        return of("yyyyMMdd-HHmmss").format(when);
    }

    private DateFmt() { }
}
