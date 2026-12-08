package com.server.xray.clinic.database.dao;

import com.server.xray.clinic.models.Patient;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class PatientDAO {
    private final Connection connection;
    
    public PatientDAO(Connection connection) {
        this.connection = connection;
    }
    
    // إضافة مريض
    public int insert(Patient patient) throws SQLException {
        String sql = 
        "INSERT INTO patients (patient_name, father_name, mother_name, birth_date, " +
        "blood_type, national_id, phone, address, patient_number) " +
        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        
        try (PreparedStatement pstmt = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, patient.getPatientName());
            pstmt.setString(2, patient.getFatherName());
            pstmt.setString(3, patient.getMotherName());
            pstmt.setString(4, patient.getBirthDate());
            pstmt.setString(5, patient.getBloodType());
            String natId = patient.getNationalId();
            pstmt.setString(6, natId != null && natId.isEmpty() ? null : natId);
            pstmt.setString(7, patient.getPhone());
            pstmt.setString(8, patient.getAddress());
            pstmt.setString(9, blankToNull(patient.getPatientNumber()));
            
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
    
    // تحديث مريض
    public void update(Patient patient) throws SQLException {
        String sql = 
        "UPDATE patients " +
        "SET patient_name=?, father_name=?, mother_name=?, birth_date=?, " +
        "blood_type=?, national_id=?, phone=?, address=?, patient_number=? " +
        "WHERE id=?";
        
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, patient.getPatientName());
            pstmt.setString(2, patient.getFatherName());
            pstmt.setString(3, patient.getMotherName());
            pstmt.setString(4, patient.getBirthDate());
            pstmt.setString(5, patient.getBloodType());
            String natId = patient.getNationalId();
            pstmt.setString(6, natId != null && natId.isEmpty() ? null : natId);
            pstmt.setString(7, patient.getPhone());
            pstmt.setString(8, patient.getAddress());
            pstmt.setString(9, blankToNull(patient.getPatientNumber()));
            pstmt.setInt(10, patient.getId());

            // صفر صفوف = المريض حُذف من جهاز آخر؛ لا نُبلغ بنجاح لم يحدث
            if (pstmt.executeUpdate() == 0) {
                throw new SQLException("المريض لم يعد موجوداً (ربما حذفه جهاز آخر)، فلم يُحفظ التعديل.");
            }
        }
    }
    
    // حذف مريض
    public void delete(int id) throws SQLException {
        String sql = "DELETE FROM patients WHERE id=?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            pstmt.executeUpdate();
        }
    }
    
    // جلب مريض بالـ ID
    public Patient getById(int id) throws SQLException {
        String sql = "SELECT * FROM patients WHERE id=?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return extractPatient(rs);
            }
        }
        return null;
    }
    
    // جلب جميع المرضى
    public List<Patient> getAll() throws SQLException {
        List<Patient> patients = new ArrayList<>();
        String sql = "SELECT * FROM patients ORDER BY id DESC";
        
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                patients.add(extractPatient(rs));
            }
        }
        return patients;
    }
    
    // جلب مرضى اليوم (الذين لديهم زيارة اليوم)
    public List<Patient> getTodayPatients() throws SQLException {
        List<Patient> patients = new ArrayList<>();
        String sql = 
        "SELECT DISTINCT p.* FROM patients p " +
        "INNER JOIN visits v ON p.id = v.patient_id " +
        "WHERE v.created_at >= date('now','localtime') " +
        "  AND v.created_at <  date('now','localtime','+1 day') " +
        "ORDER BY p.id DESC";
        
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                patients.add(extractPatient(rs));
            }
        }
        return patients;
    }
    
    // البحث عن مريض
    public List<Patient> search(String keyword) throws SQLException {
        List<Patient> patients = new ArrayList<>();
        String sql = 
        "SELECT * FROM patients " +
        "WHERE patient_name LIKE ? OR phone LIKE ? OR national_id LIKE ? OR patient_number LIKE ? " +
        "ORDER BY id DESC";
        
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            String searchTerm = "%" + keyword + "%";
            pstmt.setString(1, searchTerm);
            pstmt.setString(2, searchTerm);
            pstmt.setString(3, searchTerm);
            pstmt.setString(4, searchTerm);
            
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                patients.add(extractPatient(rs));
            }
        }
        return patients;
    }
    
    // البحث عن مريض مطابق بالاسم واسم الأب واسم الأم (لكشف التكرار)
    public Patient findDuplicate(String name, String father, String mother) throws SQLException {
        String sql =
            "SELECT * FROM patients WHERE " +
            "TRIM(patient_name) = ? COLLATE NOCASE AND " +
            "IFNULL(TRIM(father_name),'') = ? COLLATE NOCASE AND " +
            "IFNULL(TRIM(mother_name),'') = ? COLLATE NOCASE " +
            "ORDER BY id LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name   == null ? "" : name.trim());
            ps.setString(2, father == null ? "" : father.trim());
            ps.setString(3, mother == null ? "" : mother.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return extractPatient(rs);
            }
        }
        return null;
    }

    /**
     * المريض الذي يحمل رقم المريض المعطى، لمنع إسناد رقم واحد لمريضين.
     *
     * @param excludeId معرّف يُستثنى من البحث — يُمرّر عند تعديل مريض قائم
     *                  لئلا يُعدّ رقمُه نفسُه تكراراً؛ صفر أو أقل يعني لا استثناء
     * @return null إن كان الرقم فارغاً أو غير مستخدَم
     */
    public Patient findByPatientNumber(String number, int excludeId) throws SQLException {
        String value = blankToNull(number);
        if (value == null) return null;
        String sql = "SELECT * FROM patients WHERE patient_number = ? AND id <> ? ORDER BY id LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, value);
            ps.setInt(2, excludeId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return extractPatient(rs);
            }
        }
        return null;
    }

    /**
     * يحوّل النص الفارغ إلى null.
     *
     * ضروري لرقم المريض: الفهرس الفريد يعدّ كل NULL متمايزة، بينما
     * النصوص الفارغة متطابقة — فلو حُفظت "" لمنع الفهرس حفظ مريض
     * ثانٍ بلا رقم، والحقل اختياري.
     */
    private static String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    // استخراج Patient من ResultSet
    private Patient extractPatient(ResultSet rs) throws SQLException {
        Patient patient = new Patient();
        patient.setId(rs.getInt("id"));
        patient.setPatientName(rs.getString("patient_name"));
        patient.setFatherName(rs.getString("father_name"));
        patient.setMotherName(rs.getString("mother_name"));
        patient.setBirthDate(rs.getString("birth_date"));
        patient.setBloodType(rs.getString("blood_type"));
        patient.setNationalId(rs.getString("national_id"));
        patient.setPhone(rs.getString("phone"));
        patient.setAddress(rs.getString("address"));
        try { patient.setPatientNumber(rs.getString("patient_number")); } catch (SQLException e) { patient.setPatientNumber(null); }
        try { patient.setCreatedAt(rs.getTimestamp("created_at")); } catch (Exception e) { patient.setCreatedAt(null); }
        return patient;
    }
}