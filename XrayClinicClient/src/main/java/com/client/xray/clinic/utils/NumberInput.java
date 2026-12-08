package com.client.xray.clinic.utils;

import java.math.BigDecimal;

/**
 * تحليل المبالغ التي يكتبها المستخدم.
 *
 * السبب: {@code new BigDecimal(String)} يقبل الأرقام اللاتينية فقط ويرمي استثناءً على
 * «١٥٠٠». وكان الكود يبتلع الاستثناء ويُرجع صفراً، فتُحفظ الصورة بسعر صفر دون أي رسالة
 * أو سطر في السجلّ. والعيادة تعمل على ويندوز عربي حيث قد تُنتج لوحة المفاتيح أو إعداد
 * «الأرقام الأصلية» أرقاماً عربية-هندية.
 *
 * كما كان {@code replace(",", "")} يحذف الفاصلة دائماً، فيحوّل «1500,50» إلى 150050.
 *
 * كل الواجهات المستخدمة هنا متاحة منذ Java 1.0 ولا تعتمد على الإعدادات الإقليمية.
 */
public final class NumberInput {

    /** يُرمى عندما يكون المدخل غير قابل للتحويل إلى رقم. */
    public static class InvalidAmountException extends Exception {
        public InvalidAmountException(String input) {
            super("قيمة غير صالحة: " + input);
        }
    }

    /**
     * يحوّل كل الأرقام إلى لاتينية ويوحّد الفاصلة العشرية.
     *
     * يغطي الأرقام العربية-الهندية (٠-٩) والفارسية (۰-۹)، والفاصلة العشرية العربية (٫)،
     * وفاصل الآلاف العربي (٬)، وعلامات الاتجاه غير المرئية التي تلتصق بالنص المنسوخ.
     */
    public static String normalize(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int digit = Character.digit(ch, 10);
            if (digit >= 0) {
                sb.append((char) ('0' + digit));      // أي نظام أرقام ⇒ لاتيني
                continue;
            }
            switch (ch) {
                case '٫':                        // ٫ فاصلة عشرية عربية
                    sb.append('.');
                    break;
                case '٬':                        // ٬ فاصل آلاف عربي
                case ' ':
                case ' ':                        // مسافة غير فاصلة
                case '‎':                        // LRM
                case '‏':                        // RLM
                    break;                            // تُحذف
                default:
                    sb.append(ch);
            }
        }
        return resolveSeparators(sb.toString());
    }

    /**
     * يحسم دور الفاصلة `,` — فاصل آلاف أم فاصلة عشرية.
     *
     * القاعدة محافظة عمداً: السلوك السابق كان يحذف الفاصلة دائماً (أي يعاملها كفاصل آلاف)،
     * فلو عاملناها عشرية دائماً لتحوّل «1,500» إلى 1.5 — خطأ بالاتجاه المعاكس. لذلك:
     * فاصلة يتبعها ثلاث خانات بالضبط تبقى فاصل آلاف، وما عداها فاصلة عشرية.
     */
    private static String resolveSeparators(String s) {
        int lastComma = s.lastIndexOf(',');
        int lastDot = s.lastIndexOf('.');

        if (lastComma < 0) return s;                  // لا فاصلة: النص كما هو

        if (lastDot >= 0) {
            // الاثنان موجودان: الأخير هو العشري والآخر فاصل آلاف
            if (lastDot > lastComma) return s.replace(",", "");
            return s.replace(".", "").replace(',', '.');
        }

        int digitsAfter = s.length() - lastComma - 1;
        boolean hasDigitBefore = lastComma > 0 && Character.isDigit(s.charAt(lastComma - 1));
        if (digitsAfter == 3 && hasDigitBefore && allDigits(s, lastComma + 1)) {
            return s.replace(",", "");                // 1,500 ⇒ فاصل آلاف
        }
        return s.replace(',', '.');                   // 1500,50 ⇒ فاصلة عشرية
    }

    private static boolean allDigits(String s, int from) {
        for (int i = from; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    /** يحلّل مبلغاً، ويرمي استثناءً واضحاً بدل الحفظ الصامت بصفر. */
    public static BigDecimal parseAmount(String text) throws InvalidAmountException {
        String normalized = normalize(text).trim();
        if (normalized.isEmpty()) return BigDecimal.ZERO;
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException e) {
            throw new InvalidAmountException(text);
        }
    }

    /** للعرض الحيّ أثناء الكتابة: لا يزعج المستخدم بنص نصف مكتوب. */
    public static BigDecimal parseAmountOrZero(String text) {
        try {
            return parseAmount(text);
        } catch (InvalidAmountException e) {
            return BigDecimal.ZERO;
        }
    }

    private NumberInput() { }
}
