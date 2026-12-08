package com.server.xray.clinic.database;

import com.server.xray.clinic.utils.DateFmt;
import com.server.xray.clinic.utils.Logger;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * نسخ احتياطي يومي تلقائي لقاعدة البيانات.
 *
 * كل بيانات العيادة ملف واحد على جهاز السيرفر؛ بدون هذا يعني عطلُ قرص أو فيروس
 * فدية أو حذفُ ملف تعريف المستخدم ضياعَ كل السجلات الطبية والمالية.
 *
 * السياسة:
 *  - نسخة واحدة لكل يوم: backups/daily/clinic-yyyyMMdd.db
 *    تُنشأ عند الإقلاع إن لم توجد، ويُفحص كل ساعة (للسيرفر الذي يبقى مفتوحاً أياماً)،
 *    وتُحدَّث عند الإغلاق لتحمل حالة نهاية اليوم.
 *  - يُحتفظ بآخر {@link #KEEP_DAYS} يوماً محلياً وفي المجلد الخارجي.
 *  - مجلد خارجي اختياري (فلاشة، قرص آخر، مجلد شبكة) تُنسخ إليه كل نسخة — النسخة
 *    المحلية وحدها لا تحمي من عطل القرص نفسه.
 *
 * كل نسخة تُكتب أولاً باسم مؤقت، وتُفحص (quick_check + مطابقة عدد المرضى) قبل أن
 * تحلّ محل نسخة اليوم. نسخة تالفة لا تدهس نسخة سليمة أبداً.
 */
public class BackupManager {

    public static final int KEEP_DAYS = 14;
    private static final String PREFIX = "clinic-";
    private static final String SUFFIX = ".db";
    private static final String SETTINGS_FILE = "backup.properties";
    private static final String KEY_EXTERNAL = "externalDir";
    private static final String EXTERNAL_SUBDIR = "XrayClinic-backups";

    /** نتيجة آخر محاولة نسخ — تعرضها واجهة السيرفر. */
    public static final class Status {
        public final boolean ok;
        public final java.util.Date when;
        public final File localFile;
        /** null إن لم يُضبط مجلد خارجي. */
        public final Boolean externalOk;
        public final String message;

        Status(boolean ok, java.util.Date when, File localFile, Boolean externalOk, String message) {
            this.ok = ok;
            this.when = when;
            this.localFile = localFile;
            this.externalOk = externalOk;
            this.message = message;
        }
    }

    private final Connection connection;
    private final Object dbLock;
    private final File dataDir;
    private final File dailyDir;
    private final Logger logger = Logger.getInstance();
    private final List<Consumer<Status>> listeners = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService scheduler;
    /** يمنع نسختين متزامنتين (المؤقّت + زر «نسخ الآن» + الإغلاق). */
    private final Object backupRunLock = new Object();
    private volatile Status lastStatus;

    public BackupManager(Connection connection, Object dbLock, File dataDir) {
        this.connection = connection;
        this.dbLock = dbLock;
        this.dataDir = dataDir;
        this.dailyDir = new File(new File(dataDir, "backups"), "daily");
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "xrayclinic-backup");
            t.setDaemon(true);
            return t;
        });
        this.lastStatus = readExistingStatus();
    }

    /** يبدأ الجدولة: فحص فوري ثم كل ساعة. */
    public void start() {
        scheduler.scheduleWithFixedDelay(() -> {
            try {
                backupIfDue();
            } catch (Exception e) {
                // استثناء يفلت من مهمة مجدولة يُلغي كل تنفيذاتها اللاحقة بصمت
                logger.error("خطأ غير متوقع في جدولة النسخ الاحتياطي", e);
            }
        }, 0, 1, TimeUnit.HOURS);
    }

    /** يوقف الجدولة ثم يحدّث نسخة اليوم بحالة الإغلاق. */
    public void shutdown() {
        scheduler.shutdownNow();
        backupNow("إغلاق البرنامج");
    }

    public void addListener(Consumer<Status> listener) {
        listeners.add(listener);
        Status s = lastStatus;
        if (s != null) listener.accept(s);
    }

    public Status getLastStatus() { return lastStatus; }
    public File getLocalDir() { return dailyDir; }

    // ==================== الإعدادات ====================

    /** المجلد الخارجي المضبوط، أو null. */
    public File getExternalDir() {
        String v = loadSettings().getProperty(KEY_EXTERNAL, "").trim();
        return v.isEmpty() ? null : new File(v);
    }

    /** يضبط المجلد الخارجي (null لإلغائه). */
    public void setExternalDir(File dir) throws IOException {
        Properties p = loadSettings();
        if (dir == null) p.remove(KEY_EXTERNAL);
        else p.setProperty(KEY_EXTERNAL, dir.getAbsolutePath());
        File f = new File(dataDir, SETTINGS_FILE);
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            p.store(w, "XrayClinic backup settings");
        }
        logger.info(dir == null ? "أُلغي مجلد النسخ الخارجي"
                                : "مجلد النسخ الخارجي: " + dir.getAbsolutePath());
    }

    private Properties loadSettings() {
        Properties p = new Properties();
        File f = new File(dataDir, SETTINGS_FILE);
        if (f.exists()) {
            try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                logger.warning("تعذّرت قراءة إعدادات النسخ الاحتياطي: " + e.getMessage());
            }
        }
        return p;
    }

    // ==================== النسخ ====================

    /** ينشئ نسخة اليوم إن لم تكن موجودة. */
    public void backupIfDue() {
        if (!todayFile(dailyDir).exists()) {
            backupNow("النسخة اليومية");
        }
    }

    /**
     * ينشئ نسخة اليوم أو يحدّثها الآن. آمن للاستدعاء من أي خيط.
     *
     * @return حالة المحاولة
     */
    public Status backupNow(String reason) {
        synchronized (backupRunLock) {
            Status s = doBackup(reason);
            lastStatus = s;
            for (Consumer<Status> l : listeners) {
                try { l.accept(s); } catch (Exception ignored) { }
            }
            return s;
        }
    }

    private Status doBackup(String reason) {
        java.util.Date now = new java.util.Date();
        if (!dailyDir.exists() && !dailyDir.mkdirs()) {
            return fail(now, "تعذّر إنشاء مجلد النسخ: " + dailyDir.getAbsolutePath(), null);
        }
        File target = todayFile(dailyDir);
        File tmp = new File(dailyDir, target.getName() + ".tmp");
        if (tmp.exists() && !tmp.delete()) {
            return fail(now, "تعذّر حذف ملف مؤقت قديم: " + tmp.getAbsolutePath(), null);
        }

        // 1) لقطة متّسقة تحت قفل قاعدة البيانات: لا كتابة ولا معاملة مفتوحة أثناءها
        int livePatients;
        try {
            synchronized (dbLock) {
                try (PreparedStatement ps = connection.prepareStatement("VACUUM INTO ?")) {
                    ps.setString(1, tmp.getAbsolutePath());
                    ps.execute();
                }
                livePatients = countPatients(connection);
            }
        } catch (SQLException e) {
            tmp.delete();
            return fail(now, "فشل إنشاء النسخة: " + e.getMessage(), e);
        }

        // 2) فحص النسخة قبل اعتمادها
        String verifyError = verify(tmp, livePatients);
        if (verifyError != null) {
            tmp.delete();
            return fail(now, "النسخة الجديدة لم تجتز الفحص ولم تُعتمد: " + verifyError, null);
        }

        // 3) اعتمادها بدل نسخة اليوم
        try {
            moveReplacing(tmp, target);
        } catch (IOException e) {
            tmp.delete();
            return fail(now, "تعذّر حفظ النسخة: " + e.getMessage(), e);
        }
        prune(dailyDir);
        logger.info("نسخة احتياطية (" + reason + "): " + target.getAbsolutePath()
            + " — " + livePatients + " مريض");

        // 4) النسخة الخارجية — فشلها لا يُلغي النسخة المحلية، لكنه يُعرض بوضوح
        Boolean externalOk = null;
        String msg = "تمت النسخة الاحتياطية (" + livePatients + " مريض)";
        File ext = getExternalDir();
        if (ext != null) {
            try {
                File extDir = new File(ext, EXTERNAL_SUBDIR);
                if (!extDir.exists() && !extDir.mkdirs()) {
                    throw new IOException("المجلد غير متاح: " + ext.getAbsolutePath());
                }
                File extTarget = new File(extDir, target.getName());
                File extTmp = new File(extDir, target.getName() + ".tmp");
                Files.copy(target.toPath(), extTmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                String extErr = verify(extTmp, livePatients);
                if (extErr != null) {
                    extTmp.delete();
                    throw new IOException("النسخة المنقولة لم تجتز الفحص: " + extErr);
                }
                moveReplacing(extTmp, extTarget);
                prune(extDir);
                externalOk = Boolean.TRUE;
                logger.info("نسخة خارجية: " + extTarget.getAbsolutePath());
            } catch (IOException e) {
                externalOk = Boolean.FALSE;
                msg = "النسخة المحلية تمت، لكن النسخة الخارجية فشلت: " + e.getMessage();
                logger.warning(msg);
            }
        }
        return new Status(true, now, target, externalOk, msg);
    }

    private Status fail(java.util.Date when, String message, Exception cause) {
        if (cause != null) logger.error(message, cause);
        else logger.error(message);
        return new Status(false, when, null, null, message);
    }

    /** @return null إن كانت النسخة سليمة، وإلا سبب الرفض. */
    private String verify(File file, int expectedPatients) {
        org.sqlite.SQLiteConfig cfg = new org.sqlite.SQLiteConfig();
        cfg.setReadOnly(true);
        try (Connection c = cfg.createConnection("jdbc:sqlite:" + file.getAbsolutePath())) {
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("PRAGMA quick_check")) {
                String r = rs.next() ? rs.getString(1) : "no result";
                if (!"ok".equalsIgnoreCase(r)) return "quick_check=" + r;
            }
            int n = countPatients(c);
            if (n != expectedPatients) {
                return "عدد المرضى في النسخة " + n + " بينما في القاعدة " + expectedPatients;
            }
            return null;
        } catch (SQLException e) {
            return e.getMessage();
        }
    }

    private static int countPatients(Connection c) throws SQLException {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM patients")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static void moveReplacing(File from, File to) throws IOException {
        try {
            Files.move(from.toPath(), to.toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** يحذف النسخ الأقدم من آخر KEEP_DAYS يوماً، وأي ملفات مؤقتة يتيمة. */
    private void prune(File dir) {
        File[] files = dir.listFiles((d, name) -> name.matches(PREFIX + "\\d{8}" + SUFFIX));
        if (files == null) return;
        Arrays.sort(files, (a, b) -> b.getName().compareTo(a.getName()));   // الأحدث أولاً
        for (int i = KEEP_DAYS; i < files.length; i++) {
            if (!files[i].delete()) {
                logger.warning("تعذّر حذف نسخة قديمة: " + files[i].getAbsolutePath());
            }
        }
    }

    private static File todayFile(File dir) {
        return new File(dir, PREFIX + DateFmt.of("yyyyMMdd").format(new java.util.Date()) + SUFFIX);
    }

    /** عند الإقلاع: نعرض آخر نسخة موجودة على القرص قبل أن تجري أي نسخة جديدة. */
    private Status readExistingStatus() {
        File[] files = dailyDir.listFiles((d, name) -> name.matches(PREFIX + "\\d{8}" + SUFFIX));
        if (files == null || files.length == 0) return null;
        File newest = Collections.max(Arrays.asList(files),
            (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        return new Status(true, new java.util.Date(newest.lastModified()), newest, null,
            "آخر نسخة موجودة");
    }
}
