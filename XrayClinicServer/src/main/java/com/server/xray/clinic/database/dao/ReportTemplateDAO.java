package com.server.xray.clinic.database.dao;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ReportTemplateDAO {
    private final Connection connection;

    public ReportTemplateDAO(Connection connection) {
        this.connection = connection;
    }

    public List<String[]> getAll() throws SQLException {
        List<String[]> templates = new ArrayList<>();
        String sql = "SELECT id, name, category, content FROM report_templates ORDER BY category, id";
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                templates.add(new String[]{
                    String.valueOf(rs.getInt("id")),
                    rs.getString("name"),
                    rs.getString("category"),
                    rs.getString("content")
                });
            }
        }
        return templates;
    }

    public boolean insert(String name, String category, String content) throws SQLException {
        if (name == null || name.trim().isEmpty() || content == null) return false;
        String sql = "INSERT INTO report_templates (name, category, content) VALUES (?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            ps.setString(2, category.trim());
            ps.setString(3, content);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) return false;
            throw e;
        }
    }

    public boolean update(int id, String name, String category, String content) throws SQLException {
        if (name == null || name.trim().isEmpty() || content == null) return false;
        String sql = "UPDATE report_templates SET name=?, category=?, content=? WHERE id=?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            ps.setString(2, category.trim());
            ps.setString(3, content);
            ps.setInt(4, id);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM report_templates WHERE id=?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public int count() throws SQLException {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM report_templates")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public void seedIfEmpty() throws SQLException {
        if (count() > 0) return;
        String sql = "INSERT OR IGNORE INTO report_templates (name, category, content) VALUES (?, ?, ?)";
        String[][] defaults = {
            {"صدر طبيعي", "طبيعية", "الرئتان متماثلتان طبيعيتا الشكل والكثافة.\nالمساران الهوائيان مفتوحان.\nلا توجد آفات أو تظليلات مرئية.\nالقلب والمحيطين طبيعيان الحجم والشكل.\nالجيبون الأنفية مفتوحة."},
            {"مغناطيس طبيعي", "طبيعية", "لا توجد آفات بنيوية.\nالتركيب التشريحي طبيعي.\nالإشعة مطابقة للمعيار الذهبي.\nلا توجد علامات التهاب أو ورم."},
            {"أشعة سينية طبيعية", "طبيعية", "التصوير بالأشعة السينية.\nالرئتان طبيعيتان الكثافة والحجم.\nلا توجد علامات مرضية.\nالهيكل العظمي سليم.\nالأنسجة الرخوة طبيعية."},
            {"صدر مرضي", "مرضية", "يوجد تظليل في القطب السفلي الأيمن.\nالتشخيص التفريقي:\n1- التهاب رئوي\n2- انصباب جنبي\n3- كتلة ورمية\n\nيُنصح بمتابعة سريرية وتصوير متابعة بعد أسبوعين."},
            {"مغناطيس مرضي", "مرضية", "يوجد إشارة غير طبيعية في المنطقة المدروسة.\nالحجم: ___ ملم.\nالشكل: ___\nالحدود: ___\nالتشخيص التفريقي:\n1- ___\n2- ___\n\nيُنصح بمتابعة وإكمال الفحوصات المطلوبة."},
            {"أشعة سينية مرضية", "مرضية", "يوجد تشخيص غير طبيعي.\nالوصف: ___\nالموقع: ___\nالشدة: ___\n\nالتشخيص التفريقي:\n1- ___\n2- ___\n\nالتوصية: ___"}
        };
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (String[] d : defaults) {
                ps.setString(1, d[0]);
                ps.setString(2, d[1]);
                ps.setString(3, d[2]);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
