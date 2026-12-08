package com.server.xray.clinic.database.dao;

import com.server.xray.clinic.models.XrayImage;
import java.math.BigDecimal;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class XrayImageDAO {
    private final Connection connection;
    private static final ThreadLocal<SimpleDateFormat> TS_FMT =
        ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT));
    
    public XrayImageDAO(Connection connection) {
        this.connection = connection;
    }
    
    /**
     * يرفض المبالغ المستحيلة قبل أن تصل القاعدة.
     *
     * الواجهة تمنع السالب، لكنها لم تكن تمنع مدفوعاً أكبر من السعر: خطأ طباعي
     * (15000 بدل 1500) كان يُحفظ بصمت ويضخّم «المدفوع» في الإيصالات والتقارير.
     * الفحص هنا يحمي من كل الأجهزة، بما فيها العملاء القدامى.
     */
    public static void validateAmounts(XrayImage image) throws SQLException {
        BigDecimal price = image.getPrice() != null ? image.getPrice() : BigDecimal.ZERO;
        BigDecimal paid = image.getPaid() != null ? image.getPaid() : BigDecimal.ZERO;
        if (price.signum() < 0 || paid.signum() < 0) {
            throw new SQLException("السعر والمدفوع لا يمكن أن يكونا سالبين.");
        }
        if (paid.compareTo(price) > 0) {
            throw new SQLException("المدفوع (" + paid.stripTrailingZeros().toPlainString()
                + ") أكبر من السعر (" + price.stripTrailingZeros().toPlainString()
                + "). تحقق من المبلغ.");
        }
    }

    // إضافة صورة أشعة
    public int insert(XrayImage image) throws SQLException {
        validateAmounts(image);
        String sql =
        "INSERT INTO xray_images (visit_id, image_name, device, doctor_name, supervisor, " +
        "price, paid, center, notes, image_date) " +
        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        
        try (PreparedStatement pstmt = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setInt(1, image.getVisitId());
            pstmt.setString(2, image.getImageName());
            pstmt.setString(3, image.getDevice());
            pstmt.setString(4, image.getDoctorName());
            pstmt.setString(5, image.getSupervisor());
            setBigDecimal(pstmt, 6, image.getPrice());
            setBigDecimal(pstmt, 7, image.getPaid());
            pstmt.setString(8, image.getCenter());
            pstmt.setString(9, image.getNotes());
            Timestamp ts = image.getImageDate() != null
                    ? image.getImageDate() : new Timestamp(System.currentTimeMillis());
            pstmt.setString(10, TS_FMT.get().format(ts));
            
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
    
    // تحديث صورة أشعة
    public void update(XrayImage image) throws SQLException {
        validateAmounts(image);
        String sql =
        "UPDATE xray_images " +
        "SET image_name=?, device=?, doctor_name=?, supervisor=?, price=?, paid=?, center=?, notes=?, image_date=? " +
        "WHERE id=?";
        
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, image.getImageName());
            pstmt.setString(2, image.getDevice());
            pstmt.setString(3, image.getDoctorName());
            pstmt.setString(4, image.getSupervisor());
            setBigDecimal(pstmt, 5, image.getPrice());
            setBigDecimal(pstmt, 6, image.getPaid());
            pstmt.setString(7, image.getCenter());
            pstmt.setString(8, image.getNotes());
            Timestamp ts = image.getImageDate() != null
                    ? image.getImageDate() : new Timestamp(System.currentTimeMillis());
            pstmt.setString(9, TS_FMT.get().format(ts));
            pstmt.setInt(10, image.getId());

            // صفر صفوف = الصورة حُذفت من جهاز آخر؛ الإبلاغ بالنجاح كان يُضيّع تعديل الدفعة
            if (pstmt.executeUpdate() == 0) {
                throw new SQLException("الصورة لم تعد موجودة (ربما حذفها جهاز آخر)، فلم يُحفظ التعديل.");
            }
        }
    }
    
    // حذف صورة أشعة
    /**
     * ينقل صورة إلى زيارة أخرى.
     *
     * يُستخدم عند تعديل نوع الصورة: النوع الجديد قد يستلزم زيارة أخرى ليبقى لكل فحص
     * تقريره المستقل. مفصول عن {@link #update} عمداً حتى لا ينقل تحديثٌ عاديّ الصورةَ
     * بسبب رقم زيارة قديم وصل من العميل.
     */
    public void moveToVisit(int imageId, int visitId) throws SQLException {
        String sql = "UPDATE xray_images SET visit_id=? WHERE id=?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, visitId);
            pstmt.setInt(2, imageId);
            pstmt.executeUpdate();
        }
    }

    /** رقم الزيارة الحالية لصورة، أو -1 إن لم تعد موجودة. */
    public int getVisitIdOf(int imageId) throws SQLException {
        String sql = "SELECT visit_id FROM xray_images WHERE id=?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, imageId);
            try (ResultSet rs = pstmt.executeQuery()) {
                return rs.next() ? rs.getInt("visit_id") : -1;
            }
        }
    }

    public void delete(int id) throws SQLException {
        String sql = "DELETE FROM xray_images WHERE id=?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            pstmt.executeUpdate();
        }
    }
    
    // جلب صور زيارة
    /**
     * كل صور المريض في نفس يوم الزيارة المعطاة، عبر كل زياراته في ذلك اليوم.
     *
     * المريض يدفع مرة واحدة عند المغادرة، بينما صوره صارت موزّعة على عدة زيارات
     * (زيارة لكل نوع فحص ليكون لكل فحص تقريره). فالإيصال يجمعها كلها.
     */
    public List<XrayImage> getByPatientDayOfVisit(int visitId) throws SQLException {
        List<XrayImage> images = new ArrayList<>();
        String sql =
            "SELECT x.* FROM xray_images x " +
            "JOIN visits v ON v.id = x.visit_id " +
            "WHERE v.patient_id = (SELECT patient_id FROM visits WHERE id = ?) " +
            "  AND date(v.created_at) = (SELECT date(created_at) FROM visits WHERE id = ?) " +
            "ORDER BY x.id";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, visitId);
            pstmt.setInt(2, visitId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    images.add(extractXrayImage(rs));
                }
            }
        }
        return images;
    }

    public List<XrayImage> getByVisitId(int visitId) throws SQLException {
        List<XrayImage> images = new ArrayList<>();
        String sql = "SELECT * FROM xray_images WHERE visit_id=? ORDER BY id DESC";
        
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, visitId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                images.add(extractXrayImage(rs));
            }
        }
        return images;
    }
    
    // استخراج XrayImage من ResultSet
    private XrayImage extractXrayImage(ResultSet rs) throws SQLException {
        XrayImage image = new XrayImage();
        image.setId(rs.getInt("id"));
        image.setVisitId(rs.getInt("visit_id"));
        image.setImageName(rs.getString("image_name"));
        image.setDevice(rs.getString("device"));
        image.setDoctorName(rs.getString("doctor_name"));
        image.setSupervisor(rs.getString("supervisor"));
        image.setPrice(getBigDecimal(rs, "price"));
        image.setPaid(getBigDecimal(rs, "paid"));
        image.setCenter(rs.getString("center"));
        image.setNotes(rs.getString("notes"));
        image.setImageDate(parseImageDate(rs));
        return image;
    }
    
    private Timestamp parseImageDate(ResultSet rs) throws SQLException {
        String raw = rs.getString("image_date");
        if (raw == null || raw.trim().isEmpty()) {
            return rs.getTimestamp("created_at");
        }
        raw = raw.trim();
        try {
            // الصيغة الطبيعية: "yyyy-MM-dd HH:mm:ss"
            Date parsed = TS_FMT.get().parse(raw);
            return new Timestamp(parsed.getTime());
        } catch (java.text.ParseException e1) {
            try {
                // صفوف مكسورة سابقاً: ميلي-ثانية كنص
                long millis = Long.parseLong(raw);
                return new Timestamp(millis);
            } catch (NumberFormatException e2) {
                // سقوط احتياطي: اقرأ created_at
                return rs.getTimestamp("created_at");
            }
        }
    }
    
    private BigDecimal getBigDecimal(ResultSet rs, String column) throws SQLException {
        BigDecimal val = rs.getBigDecimal(column);
        return val != null ? val : BigDecimal.ZERO;
    }
    
    private void setBigDecimal(PreparedStatement pstmt, int index, BigDecimal value) throws SQLException {
        if (value != null) {
            pstmt.setBigDecimal(index, value);
        } else {
            pstmt.setBigDecimal(index, BigDecimal.ZERO);
        }
    }
}