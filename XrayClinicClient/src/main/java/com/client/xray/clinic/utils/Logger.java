package com.client.xray.clinic.utils;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;

public class Logger {
    private static Logger instance;

    /** أقصى حجم لملف السجل قبل تدويره (5 ميغابايت). */
    private static final long MAX_LOG_BYTES = 5L * 1024 * 1024;

    private final File logFile;
    private ThreadLocal<SimpleDateFormat> dateFormat;
    private boolean debugMode;
    private PrintWriter logWriter;
    private boolean writerError;

    public enum Level {
        INFO, WARNING, ERROR, DEBUG
    }

    private Logger() {
        dateFormat = ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT));
        // التشخيص المفصّل مُطفأ افتراضياً: كان يسجّل JSON الكامل لكل رسالة شبكة
        // فينمو الملف بلا حدّ ويبطئ التطبيق. يُفعَّل عند الحاجة بـ -Dxrayclinic.debug=true
        debugMode = Boolean.getBoolean("xrayclinic.debug");
        logFile = resolveLogFile();
        openWriter();
    }

    /**
     * السجل بجانب قاعدة البيانات في %APPDATA%\XrayClinic وليس في مجلد العمل،
     * لأن التطبيق يُثبَّت في Program Files حيث الكتابة ممنوعة لغير المسؤول.
     */
    private static File resolveLogFile() {
        String dir = System.getenv("APPDATA");
        if (dir == null || dir.trim().isEmpty()) {
            dir = System.getProperty("user.home");
        }
        File folder = new File(dir, "XrayClinic");
        if (!folder.exists() && !folder.mkdirs()) {
            return new File("clinic.log");   // ملاذ أخير: مجلد العمل
        }
        return new File(folder, "clinic.log");
    }

    private void openWriter() {
        try {
            rotateIfTooLarge();
            logWriter = new PrintWriter(new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(logFile, true), StandardCharsets.UTF_8)));
            writerError = false;
        } catch (IOException e) {
            System.err.println("فشل فتح ملف السجل: " + e.getMessage());
        }
    }

    private void rotateIfTooLarge() {
        if (!logFile.exists() || logFile.length() < MAX_LOG_BYTES) return;
        File old = new File(logFile.getParentFile(), logFile.getName() + ".1");
        if (old.exists() && !old.delete()) return;
        if (!logFile.renameTo(old)) {
            System.err.println("تعذّر تدوير ملف السجل");
        }
    }

    public static synchronized Logger getInstance() {
        if (instance == null) {
            instance = new Logger();
        }
        return instance;
    }

    /** مسار ملف السجل — يُعرض للمستخدم عند طلب الدعم الفني. */
    public String getLogPath() {
        return logFile.getAbsolutePath();
    }

    public boolean isDebugEnabled() {
        return debugMode;
    }

    public void info(String message) {
        log(Level.INFO, message);
    }

    public void warning(String message) {
        log(Level.WARNING, message);
    }

    public void error(String message) {
        log(Level.ERROR, message);
    }

    public void error(String message, Exception e) {
        log(Level.ERROR, message + " - " + e.getMessage());
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        log(Level.ERROR, sw.toString());
    }

    public void debug(String message) {
        if (debugMode) {
            log(Level.DEBUG, message);
        }
    }

    private synchronized void log(Level level, String message) {
        String timestamp = dateFormat.get().format(new Date());
        String logMessage = String.format(java.util.Locale.ROOT, "[%s] [%s] %s", timestamp, level, message);

        System.out.println(logMessage);
        writeToFile(logMessage);
    }

    private void writeToFile(String message) {
        if (logWriter != null && !writerError) {
            logWriter.println(message);
            logWriter.flush();
            if (logWriter.checkError()) {
                // PrintWriter يبتلع أخطاء الكتابة؛ نكتشفها هنا وننتقل للمسار الاحتياطي
                writerError = true;
                System.err.println("فشل الكتابة إلى ملف السجل، سيتم استخدام المسار الاحتياطي");
            }
            return;
        }
        try (PrintWriter out = new PrintWriter(new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(logFile, true), StandardCharsets.UTF_8)))) {
            out.println(message);
        } catch (IOException e) {
            System.err.println("فشل كتابة السجل: " + e.getMessage());
        }
    }
}
