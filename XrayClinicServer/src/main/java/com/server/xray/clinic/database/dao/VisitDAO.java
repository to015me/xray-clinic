package com.server.xray.clinic.database.dao;

import com.server.xray.clinic.models.DoctorReportRecord;
import com.server.xray.clinic.models.Visit;
import com.server.xray.clinic.utils.DateFmt;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class VisitDAO {
    private final Connection connection;
    
    public VisitDAO(Connection connection) {
        this.connection = connection;
    }
    
    // إضافة زيارة
    public int insert(Visit visit) throws SQLException {
        return insert(visit, null);
    }

    /**
     * إضافة زيارة بتاريخ محدّد.
     *
     * @param createdAt تاريخ الزيارة، أو null لتأخذ التاريخ الحالي من SQLite.
     *                 الزيارة المنفصلة عن زيارة قائمة يجب أن ترث تاريخ الأصل، وإلا
     *                 انتقلت إلى يوم آخر وانقسم إيصال المريض بين يومين — وهو ما يحدث
     *                 عند إضافة نوع صورة إلى زيارة قديمة، أو عند تجاوز منتصف الليل.
     */
    public int insert(Visit visit, Timestamp createdAt) throws SQLException {
        String sql = createdAt == null
            ? "INSERT INTO visits (patient_id) VALUES (?)"
            : "INSERT INTO visits (patient_id, created_at) VALUES (?, ?)";

        try (PreparedStatement pstmt = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setInt(1, visit.getPatientId());
            if (createdAt != null) {
                // نفس صيغة datetime('now','localtime') التي تكتبها SQLite، وبأرقام لاتينية
                pstmt.setString(2, DateFmt.of("yyyy-MM-dd HH:mm:ss").format(createdAt));
            }
            pstmt.executeUpdate();

            // يجب إغلاقه صراحةً: sqlite-jdbc يبقي استعلام المفتاح معلّقاً، فيرفض
            // VACUUM INTO (النسخ الاحتياطي) لاحقاً بـ "SQL statements in progress"
            try (ResultSet rs = pstmt.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return -1;
    }
    
    /**
     * يعيد رقم الزيارة التي يجب أن تُسجَّل فيها صورة من هذا النوع.
     *
     * قاعدة العيادة: كل نوع صورة (منطقة تشريحية) هو فحص مستقل بتقريره الخاص.
     * وجدول visits يحمل report_type و report_content مفردين، أي تقريراً واحداً
     * لكل زيارة — فوضع بلعوم أنفي وركبتين في زيارة واحدة يجعل أحد التقريرين
     * يدهس الآخر. لذلك: نفس النوع ⇒ نفس الزيارة، نوع مختلف ⇒ زيارة جديدة.
     *
     * @return رقم الزيارة المطلوبة (قد تكون زيارة جديدة أُنشئت للتوّ)
     */
    public int resolveVisitForImageType(int visitId, String imageName) throws SQLException {
        return resolveVisitForImageType(visitId, imageName, 0);
    }

    /**
     * نفس القاعدة عند <b>تعديل</b> صورة قائمة.
     *
     * @param excludeImageId رقم الصورة قيد التعديل — تُستثنى من تحديد نوع الزيارة،
     *                       وإلا قورنت الصورة بنفسها فبقيت دائماً في مكانها ولو كانت
     *                       الصورة الوحيدة التي غُيّر نوعها.
     */
    public int resolveVisitForImageType(int visitId, String imageName, int excludeImageId)
            throws SQLException {
        String existingType = firstImageTypeOf(visitId, excludeImageId);
        // زيارة فارغة: أول صورة فيها تحدّد نوعها
        if (existingType == null) return visitId;
        if (sameType(existingType, imageName)) return visitId;

        Visit current = getById(visitId);
        if (current == null) return visitId;   // زيارة محذوفة: لا نخترع بيانات

        Visit split = new Visit();
        split.setPatientId(current.getPatientId());
        // ترث تاريخ الأصل: لولا ذلك لأخذت تاريخ اليوم، فتنتقل صورة أُضيفت إلى زيارة
        // قديمة إلى يوم آخر، وينقسم إيصال المريض بين يومين عند تجاوز منتصف الليل.
        int newId = insert(split, current.getCreatedAt());
        return newId > 0 ? newId : visitId;
    }

    /** نوع أول صورة في الزيارة (مع استثناء صورة إن لزم)، أو null إن لم تبقَ صور. */
    private String firstImageTypeOf(int visitId, int excludeImageId) throws SQLException {
        String sql = "SELECT image_name FROM xray_images WHERE visit_id=? AND id<>? ORDER BY id LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, visitId);
            ps.setInt(2, excludeImageId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("image_name") : null;
            }
        }
    }

    /** مقارنة متسامحة مع المسافات وحالة الأحرف — أسماء الأنواع تُكتب يدوياً. */
    private static boolean sameType(String a, String b) {
        String x = a == null ? "" : a.trim();
        String y = b == null ? "" : b.trim();
        return x.equalsIgnoreCase(y);
    }

    // حذف زيارة
    public void delete(int id) throws SQLException {
        String sql = "DELETE FROM visits WHERE id=?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            pstmt.executeUpdate();
        }
    }
    
    // جلب زيارة بالـ ID
    public Visit getById(int id) throws SQLException {
        String sql = "SELECT * FROM visits WHERE id=?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return extractVisit(rs);
            }
        }
        return null;
    }
    
    // جلب زيارات مريض
    public List<Visit> getByPatientId(int patientId) throws SQLException {
        List<Visit> visits = new ArrayList<>();
        String sql = "SELECT * FROM visits WHERE patient_id=? ORDER BY id DESC";
        
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, patientId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                visits.add(extractVisit(rs));
            }
        }
        return visits;
    }
    
    // ============ ملخص الزيارات (استعلام واحد بدلاً من N+1) ============
    /** صف ملخص جاهز لجدول "الزيارات": اسم المريض وعدد الصور محسوبان في SQL. */
    public static class VisitSummary {
        public int visitId;
        public int patientId;
        public String patientName;
        public Timestamp createdAt;
        public String reportType;
        public int imageCount;
        public String imageTypes;
    }

    /**
     * يجلب كل الزيارات مع اسم المريض وعدد الصور في استعلام واحد.
     * يستبدل النمط القديم: getAll() ثم استعلام لكل زيارة (N+1) الذي كان يجمّد الواجهة.
     */
    public List<VisitSummary> getAllSummaries() throws SQLException {
        List<VisitSummary> out = new ArrayList<>();
        String sql =
            "SELECT v.id, v.patient_id, v.created_at, v.report_type, " +
            "       p.patient_name, COUNT(x.id) AS image_count, " +
            "       GROUP_CONCAT(DISTINCT x.image_name) AS image_types " +
            "FROM visits v " +
            "LEFT JOIN patients p ON p.id = v.patient_id " +
            "LEFT JOIN xray_images x ON x.visit_id = v.id " +
            "GROUP BY v.id " +
            "ORDER BY v.id DESC";
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                VisitSummary s = new VisitSummary();
                s.visitId = rs.getInt("id");
                s.patientId = rs.getInt("patient_id");
                s.createdAt = rs.getTimestamp("created_at");
                s.reportType = rs.getString("report_type");
                s.patientName = rs.getString("patient_name");
                s.imageCount = rs.getInt("image_count");
                s.imageTypes = rs.getString("image_types");
                out.add(s);
            }
        }
        return out;
    }

    // ============ تقارير الأطباء ============
    /**
     * يجلب زيارات طبيب معيّن ضمن فترة زمنية مع بيانات المريض والتقرير في استعلام واحد.
     * منDate وإلىDate بصيغة "yyyy-MM-dd" — يُضاف زمن بداية/نهاية اليوم للمقارنة مع created_at.
     */
    public List<DoctorReportRecord> getReportsByDoctorAndRange(String doctorName,
                                                               String fromDate, String toDate) throws SQLException {
        List<DoctorReportRecord> out = new ArrayList<>();
        String sql =
            "SELECT DISTINCT v.id, v.patient_id, v.created_at, v.report_type, v.report_content, " +
            "       p.patient_name, p.father_name, p.mother_name, p.birth_date, " +
            "       x.doctor_name " +
            "FROM visits v " +
            "JOIN patients p ON p.id = v.patient_id " +
            "JOIN xray_images x ON x.visit_id = v.id " +
            // TRIM على الطرفين: قائمة الأطباء المعروضة تأتي من TRIM(doctor_name)،
            // فمقارنة تامة على العمود الخام تُسقط أي صف فيه مسافة زائدة وتعيد صفر نتائج.
            "WHERE TRIM(x.doctor_name) = TRIM(?) COLLATE NOCASE " +
            "  AND v.created_at >= ? AND v.created_at <= ? " +
            "ORDER BY v.id DESC";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, doctorName);
            pstmt.setString(2, fromDate + " 00:00:00");
            pstmt.setString(3, toDate + " 23:59:59");
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                out.add(extractDoctorReportRecord(rs));
            }
        }
        return out;
    }

    /** أسماء الأطباء المميزة وغير الفارغة الموجودة فعلاً في صور الأشعة. */
    public List<String> getDistinctDoctorNames() throws SQLException {
        List<String> out = new ArrayList<>();
        String sql = "SELECT DISTINCT TRIM(doctor_name) AS dn FROM xray_images " +
                     "WHERE doctor_name IS NOT NULL AND TRIM(doctor_name) <> '' " +
                     "ORDER BY dn COLLATE NOCASE";
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                out.add(rs.getString("dn"));
            }
        }
        return out;
    }

    private DoctorReportRecord extractDoctorReportRecord(ResultSet rs) throws SQLException {
        DoctorReportRecord rec = new DoctorReportRecord();
        rec.setVisitId(rs.getInt("id"));
        rec.setPatientId(rs.getInt("patient_id"));
        rec.setPatientName(rs.getString("patient_name"));
        rec.setFatherName(rs.getString("father_name"));
        rec.setMotherName(rs.getString("mother_name"));
        rec.setBirthDate(rs.getString("birth_date"));
        Timestamp created = rs.getTimestamp("created_at");
        rec.setVisitDate(created != null ? new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(created) : "");
        rec.setReportType(rs.getString("report_type"));
        rec.setReportContent(rs.getString("report_content"));
        rec.setDoctorName(rs.getString("doctor_name"));
        return rec;
    }

    public void saveReport(int visitId, String reportType, String reportContent) throws SQLException {
        String sql = "UPDATE visits SET report_type=?, report_content=? WHERE id=?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, reportType);
            pstmt.setString(2, reportContent);
            pstmt.setInt(3, visitId);
            // صفر صفوف = الزيارة حُذفت (غالباً من جهاز آخر أثناء كتابة التقرير).
            // كان يُعاد «تم الحفظ» فيضيع التقرير بصمت؛ الآن يبقى النص في النافذة مع الخطأ.
            if (pstmt.executeUpdate() == 0) {
                throw new SQLException("الزيارة لم تعد موجودة (ربما حذفها جهاز آخر)، فلم يُحفظ التقرير."
                    + "\nانسخ نص التقرير قبل إغلاق النافذة.");
            }
        }
    }

    // استخراج Visit من ResultSet
    private Visit extractVisit(ResultSet rs) throws SQLException {
        Visit visit = new Visit();
        visit.setId(rs.getInt("id"));
        visit.setPatientId(rs.getInt("patient_id"));
        visit.setCreatedAt(rs.getTimestamp("created_at"));
        try { visit.setReportType(rs.getString("report_type")); } catch (SQLException ignored) { }
        try { visit.setReportContent(rs.getString("report_content")); } catch (SQLException ignored) { }
        return visit;
    }
}