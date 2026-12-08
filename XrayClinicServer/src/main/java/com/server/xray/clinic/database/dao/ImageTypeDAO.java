package com.server.xray.clinic.database.dao;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ImageTypeDAO {
    private final Connection connection;

    public ImageTypeDAO(Connection connection) {
        this.connection = connection;
    }

    public List<String> getAll() throws SQLException {
        List<String> names = new ArrayList<>();
        String sql = "SELECT name FROM image_types ORDER BY id";
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                names.add(rs.getString("name"));
            }
        }
        return names;
    }

    public boolean insert(String name) throws SQLException {
        String sql = "INSERT INTO image_types (name) VALUES (?)";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, name.trim());
            pstmt.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (e.getMessage().contains("UNIQUE constraint")) return false;
            throw e;
        }
    }

    public int count() throws SQLException {
        String sql = "SELECT COUNT(*) FROM image_types";
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
