package com.server.xray.clinic.database;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.*;
import javax.swing.JOptionPane;
import com.server.xray.clinic.utils.DateFmt;
import com.server.xray.clinic.utils.Logger;

public class DatabaseManager {
    private static final String DB_FILE = "clinic.db";
    private Connection connection;
    private Logger logger = Logger.getInstance();

    private static String resolveDbPath() {
        String dir = System.getenv("APPDATA");
        if (dir == null || dir.trim().isEmpty()) {
            dir = System.getProperty("user.home");
        }
        File folder = new File(dir, "XrayClinic");
        if (!folder.exists()) folder.mkdirs();
        return new File(folder, DB_FILE).getAbsolutePath();
    }

    /**
     * يوجّه sqlite-jdbc لاستخراج مكتبته الأصلية بجانب قاعدة البيانات بدل %TEMP%.
     *
     * الافتراضي هو java.io.tmpdir، وهو مسار هشّ في العيادة: مضاد فيروسات يمنع كتابة
     * DLL فيه، أو تنظيف تلقائي يحذفه أثناء التشغيل، أو اسم مستخدم بأحرف عربية.
     * أي من ذلك يُفشل تحميل المكتبة ويُنهي التطبيق برسالة «تعذر فتح قاعدة البيانات».
     */
    private static void configureNativeLibDir(String dbPath) {
        if (System.getProperty("org.sqlite.tmpdir") != null) return;   // لا نتجاوز اختيار المشغّل
        File tmp = new File(new File(dbPath).getParentFile(), "tmp");
        if (tmp.exists() || tmp.mkdirs()) {
            System.setProperty("org.sqlite.tmpdir", tmp.getAbsolutePath());
        }
    }

    private static void migrateIfFirstRun(String targetPath) {
        File target = new File(targetPath);
        if (target.exists()) return;
        File legacy = new File(DB_FILE);
        if (legacy.exists()) {
            try {
                Files.copy(legacy.toPath(), target.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
                Logger.getInstance().info("تم نقل قاعدة البيانات من: " + legacy.getAbsolutePath());
            } catch (Exception e) {
                Logger.getInstance().error("فشل نقل قاعدة البيانات القديمة", e);
            }
            for (String suffix : new String[]{"-wal", "-shm"}) {
                File src = new File(DB_FILE + suffix);
                File dst = new File(targetPath + suffix);
                if (src.exists()) {
                    try {
                        Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                    } catch (Exception e) {
                        Logger.getInstance().error("فشل نقل ملف " + suffix, e);
                    }
                }
            }
        }
    }

    public DatabaseManager() {
        try {
            String dbPath = resolveDbPath();
            migrateIfFirstRun(dbPath);
            configureNativeLibDir(dbPath);
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
            
            // إعدادات SQLite للتعامل مع التزامن
            try (Statement stmt = connection.createStatement()) {
                stmt.execute("PRAGMA journal_mode=WAL");
                stmt.execute("PRAGMA busy_timeout=5000");
                stmt.execute("PRAGMA foreign_keys=ON");
            }
            
            createTables();
            runMigrations(dbPath);
            logger.info("تم الاتصال بقاعدة البيانات");
        } catch (Exception e) {
            logger.error("فشل الاتصال بقاعدة البيانات", e);
            e.printStackTrace();
            // فشل حرج: بدون قاعدة بيانات لا معنى لتشغيل التطبيق.
            // الاستمرار كان يترك connection = null ويسبب انهيارات NPE غامضة لاحقاً.
            JOptionPane.showMessageDialog(null,
                "تعذر فتح قاعدة البيانات:\n" + e.getMessage() +
                "\n\nالمسار: " + resolveDbPath() +
                "\n\nتأكد أن الملف غير مفتوح في برنامج آخر وأن المجلد قابل للكتابة،" +
                "\nثم أعد تشغيل التطبيق.",
                "خطأ حرج في قاعدة البيانات",
                JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }
    
    private void createTables() {
        String patientsTable = 
        "CREATE TABLE IF NOT EXISTS patients (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "patient_name TEXT NOT NULL, " +
            "father_name TEXT, " +
            "mother_name TEXT, " +
            "birth_date TEXT, " +
            "blood_type TEXT, " +
            "national_id TEXT UNIQUE, " +
            "phone TEXT, " +
            "address TEXT, " +
            "created_at TEXT DEFAULT (datetime('now','localtime'))" +
        ")";
    
        String visitsTable = 
        "CREATE TABLE IF NOT EXISTS visits (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "patient_id INTEGER NOT NULL, " +
            "created_at TEXT DEFAULT (datetime('now','localtime')), " +
            "FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE" +
        ")";
    
        String xrayImagesTable = 
        "CREATE TABLE IF NOT EXISTS xray_images (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "visit_id INTEGER NOT NULL, " +
            "image_name TEXT, " +
            "device TEXT, " +
            "doctor_name TEXT, " +
            "supervisor TEXT, " +
            "price REAL DEFAULT 0, " +
            "paid REAL DEFAULT 0, " +
            "center TEXT, " +
            "notes TEXT, " +
            "created_at TEXT DEFAULT (datetime('now','localtime')), " +
            "FOREIGN KEY (visit_id) REFERENCES visits(id) ON DELETE CASCADE" +
        ")";
        
        String imageTypesTable = 
        "CREATE TABLE IF NOT EXISTS image_types (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "name TEXT NOT NULL UNIQUE, " +
            "created_at TEXT DEFAULT (datetime('now','localtime'))" +
        ")";
        
        String doctorsCentersTable = 
        "CREATE TABLE IF NOT EXISTS doctors_centers (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "name TEXT NOT NULL UNIQUE, " +
            "created_at TEXT DEFAULT (datetime('now','localtime'))" +
        ")";
        
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(patientsTable);
            stmt.execute(visitsTable);
            stmt.execute(xrayImagesTable);
            stmt.execute(imageTypesTable);
            stmt.execute(doctorsCentersTable);
            // ترحيل الأعمدة الجديدة (إذا كانت غير موجودة)
            try { stmt.execute("ALTER TABLE xray_images ADD COLUMN device TEXT"); } catch (SQLException ignored) { }
            try { stmt.execute("ALTER TABLE xray_images ADD COLUMN image_date TEXT"); } catch (SQLException ignored) { }
            try { stmt.execute("ALTER TABLE visits ADD COLUMN report_type TEXT"); } catch (SQLException ignored) { }
            try { stmt.execute("ALTER TABLE visits ADD COLUMN report_content TEXT"); } catch (SQLException ignored) { }
            try { stmt.execute("ALTER TABLE patients ADD COLUMN patient_number TEXT"); } catch (SQLException ignored) { }
            // فهارس لتسريع الفتح والبحث المتكرر — مكسب كبير مع نمو البيانات
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_visits_patient ON visits(patient_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_images_visit   ON xray_images(visit_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_visits_created ON visits(created_at)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_patients_name  ON patients(patient_name)");
            // رقم المريض اليدوي: فهرس فريد هو الضمانة الأخيرة ضد ازدواجية الأرقام.
            // الفحص في الواجهة يعطي رسالة مفهومة، لكنه لا يمنع سباق جهازين يحفظان
            // نفس الرقم في اللحظة نفسها — وهذا ممكن فعلاً مع جهازي العيادة.
            // القيم الفارغة تُحفظ NULL، والـ NULL متمايزة في SQLite فلا تتعارض.
            try {
                stmt.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_patients_number ON patients(patient_number)");
            } catch (SQLException e) {
                logger.error("تعذّر إنشاء الفهرس الفريد لرقم المريض — قد توجد أرقام مكررة", e);
            }
            // أعمدة البحث في لوحة تقارير الأطباء ولوحة الزيارات: كانت بلا فهارس إطلاقاً
            // فكل بحث بالطبيب أو بنوع الصورة يمسح جدول xray_images كاملاً.
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_images_doctor ON xray_images(doctor_name)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_images_name   ON xray_images(image_name)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_images_date   ON xray_images(image_date)");
            String reportTemplatesTable =
            "CREATE TABLE IF NOT EXISTS report_templates (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "name TEXT NOT NULL, " +
                "category TEXT NOT NULL DEFAULT '\u0637\u0628\u064a\u0639\u064a\u0629', " +
                "content TEXT NOT NULL, " +
                "created_at TEXT DEFAULT (datetime('now','localtime'))" +
            ")";
            stmt.execute(reportTemplatesTable);
            logger.info("تم إنشاء الجداول");
        } catch (SQLException e) {
            logger.error("فشل إنشاء الجداول", e);
            e.printStackTrace();
        }
    }
    
    // ==================== الترحيل التلقائي ====================

    /** إصدار المخطّط الحالي. كل زيادة تعني ترحيلاً جديداً يُنفَّذ مرة واحدة. */
    private static final int SCHEMA_VERSION = 1;

    private static final String[] ARABIC_DIGITS =
        {"٠", "١", "٢", "٣", "٤",
         "٥", "٦", "٧", "٨", "٩"};

    /**
     * يبني تعبير SQL يحوّل الأرقام العربية-الهندية إلى لاتينية داخل عمود نصّي.
     * النتيجة: replace(replace(...col, '٠','0')..., '٩','9')
     */
    private static String latinizeDigits(String column) {
        String expr = column;
        for (int i = 0; i < ARABIC_DIGITS.length; i++) {
            expr = "replace(" + expr + ", '" + ARABIC_DIGITS[i] + "', '" + i + "')";
        }
        return expr;
    }

    /**
     * ترحيل يُنفَّذ مرة واحدة، محكوم بـ PRAGMA user_version.
     *
     * الخلفية: كانت كل منسّقات التواريخ تُنشأ بلا Locale، فعلى ويندوز عربي كتبت جافا
     * التواريخ بأرقام عربية-هندية في image_date و birth_date. تلك القيم لا تطابق أي
     * استعلام ولا تفهمها دوال التاريخ في SQLite. هذا الترحيل يعيدها إلى أرقام لاتينية.
     *
     * الأعمدة created_at لا تحتاج ترحيلاً لأن SQLite هي من تكتبها.
     */
    private void runMigrations(String dbPath) {
        int version = readUserVersion();
        if (version >= SCHEMA_VERSION) return;

        logger.info("بدء ترحيل قاعدة البيانات من الإصدار " + version + " إلى " + SCHEMA_VERSION);

        File backup = backupDatabase(dbPath);
        if (backup == null) {
            logger.error("أُلغي الترحيل: تعذّر إنشاء نسخة احتياطية");
            return;
        }

        boolean autoCommit = true;
        try {
            autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            int fixed = 0;
            try (Statement stmt = connection.createStatement()) {
                fixed += latinizeColumn(stmt, "xray_images", "image_date");
                fixed += latinizeColumn(stmt, "patients", "birth_date");
                // مسافات زائدة في اسم الطبيب تجعله يظهر في القائمة ولا يطابق أي صف
                int trimmed = stmt.executeUpdate(
                    "UPDATE xray_images SET doctor_name = TRIM(doctor_name) " +
                    "WHERE doctor_name IS NOT NULL AND doctor_name <> TRIM(doctor_name)");
                if (trimmed > 0) {
                    logger.info("تم تشذيب المسافات في doctor_name: " + trimmed + " صف");
                }
                stmt.execute("PRAGMA user_version = " + SCHEMA_VERSION);
            }
            connection.commit();
            logger.info("اكتمل الترحيل. صفوف التواريخ المُصلَحة: " + fixed);
        } catch (SQLException e) {
            logger.error("فشل الترحيل، تم التراجع عن كل التعديلات", e);
            try {
                connection.rollback();
            } catch (SQLException rb) {
                logger.error("فشل التراجع", rb);
            }
            // user_version تبقى 0 فيُعاد الترحيل عند كل إقلاع. بدون حذف النسخة
            // الفاشلة تتراكم نسخة كاملة من قاعدة البيانات في كل مرة حتى يمتلئ القرص.
            if (backup.exists() && !backup.delete()) {
                logger.warning("تعذّر حذف النسخة الاحتياطية للترحيل الفاشل: "
                    + backup.getAbsolutePath());
            }
        } finally {
            try {
                connection.setAutoCommit(autoCommit);
            } catch (SQLException e) {
                logger.error("فشل استعادة وضع autoCommit", e);
            }
        }
    }

    private int latinizeColumn(Statement stmt, String table, String column) throws SQLException {
        String expr = latinizeDigits(column);
        int n = stmt.executeUpdate(
            "UPDATE " + table + " SET " + column + " = " + expr +
            " WHERE " + column + " IS NOT NULL AND " + column + " <> " + expr);
        if (n > 0) {
            logger.info("تم إصلاح الأرقام العربية في " + table + "." + column + ": " + n + " صف");
        }
        return n;
    }

    private int readUserVersion() {
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            logger.error("تعذّرت قراءة user_version", e);
            return SCHEMA_VERSION;   // لا نُرحّل على أساس مجهول
        }
    }

    /**
     * نسخة احتياطية متّسقة عبر VACUUM INTO — آمنة على قاعدة مفتوحة، بخلاف نسخ الملف
     * مباشرةً الذي قد يلتقط حالة نصف مكتوبة عندما يكون WAL مفعّلاً.
     */
    private File backupDatabase(String dbPath) {
        File backupDir = new File(new File(dbPath).getParentFile(), "backups");
        if (!backupDir.exists() && !backupDir.mkdirs()) {
            logger.error("تعذّر إنشاء مجلد النسخ الاحتياطية: " + backupDir.getAbsolutePath());
            return null;
        }
        File target = new File(backupDir,
            "clinic-" + DateFmt.fileStamp(new java.util.Date()) + ".db");
        // VACUUM INTO يفشل إن كان الملف موجوداً، وطابع الوقت بدقّة الثانية
        if (target.exists() && !target.delete()) {
            logger.error("نسخة احتياطية بنفس الاسم موجودة وتعذّر حذفها: " + target.getAbsolutePath());
            return null;
        }
        try (PreparedStatement ps = connection.prepareStatement("VACUUM INTO ?")) {
            ps.setString(1, target.getAbsolutePath());
            ps.execute();
            logger.info("نسخة احتياطية قبل الترحيل: " + target.getAbsolutePath());
            return target;
        } catch (SQLException e) {
            logger.error("فشل إنشاء النسخة الاحتياطية", e);
            return null;
        }
    }

    public Connection getConnection() {
        return connection;
    }

    /** مجلد بيانات التطبيق (حيث clinic.db والنسخ الاحتياطية). */
    public File getDataDir() {
        return new File(resolveDbPath()).getParentFile();
    }
    
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                // ختم WAL قبل الإغلاق: بدونه يبقى clinic.db-wal ينمو عبر كل تشغيل
                try (Statement stmt = connection.createStatement()) {
                    stmt.execute("PRAGMA wal_checkpoint(TRUNCATE)");
                } catch (SQLException e) {
                    logger.warning("تعذّر ختم WAL: " + e.getMessage());
                }
                connection.close();
                logger.info("تم إغلاق قاعدة البيانات");
            }
        } catch (SQLException e) {
            logger.error("فشل إغلاق الاتصال بقاعدة البيانات", e);
            e.printStackTrace();
        }
    }
}