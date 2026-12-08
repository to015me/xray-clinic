package com.client.xray.clinic.utils;

import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.PlainDocument;

/**
 * مستند يمنع إدخال ما ليس رقماً في حقل رقمي، ويحوّل الأرقام العربية-الهندية
 * إلى لاتينية أثناء الكتابة.
 *
 * السبب: الحقول الرقمية (العمر، الهاتف، السعر، المدفوع) كانت تقبل أي نص. الحروف
 * لم تكن تُسقط التطبيق — لأن التحليل محاط بـ try/catch — لكنها كانت تُبتلع بصمت:
 * لا رسالة ولا أثر، والموظفة لا تفهم لماذا لم يُحتسب ما كتبته.
 *
 * والمنع هنا أفضل من التحقق عند الحفظ: النص الخطأ لا يدخل الحقل أصلاً.
 *
 * ويقبل الأرقام العربية-الهندية (٠-٩) والفارسية (۰-۹) ويعرضها لاتينية — فالعيادة
 * تعمل على ويندوز عربي وقد تُنتج لوحة المفاتيح تلك الأرقام.
 */
public class NumericDocument extends PlainDocument {

    private final int maxLength;
    private final boolean allowDecimal;

    private NumericDocument(int maxLength, boolean allowDecimal) {
        this.maxLength = maxLength;
        this.allowDecimal = allowDecimal;
    }

    /** أرقام صحيحة فقط — للعمر والهاتف. */
    public static NumericDocument integers(int maxLength) {
        return new NumericDocument(maxLength, false);
    }

    /** أرقام مع فاصلة عشرية واحدة — للأسعار والمبالغ. */
    public static NumericDocument decimals(int maxLength) {
        return new NumericDocument(maxLength, true);
    }

    @Override
    public void insertString(int offs, String str, AttributeSet a) throws BadLocationException {
        if (str == null || str.isEmpty()) return;

        StringBuilder accepted = new StringBuilder(str.length());
        String current = getText(0, getLength());
        boolean hasDot = allowDecimal && current.indexOf('.') >= 0;

        for (int i = 0; i < str.length(); i++) {
            char ch = str.charAt(i);
            int digit = Character.digit(ch, 10);
            if (digit >= 0) {
                accepted.append((char) ('0' + digit));    // أي نظام أرقام ⇒ لاتيني
                continue;
            }
            // فاصلة عشرية واحدة على الأكثر، بأي من الأشكال الثلاثة
            if (allowDecimal && !hasDot && (ch == '.' || ch == ',' || ch == '٫')) {
                accepted.append('.');
                hasDot = true;
            }
            // ما عدا ذلك يُتجاهل — الحرف لا يظهر في الحقل
        }

        if (accepted.length() == 0) return;
        if (maxLength > 0 && getLength() + accepted.length() > maxLength) return;

        super.insertString(offs, accepted.toString(), a);
    }
}
