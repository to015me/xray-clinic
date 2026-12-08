package com.server.xray.clinic.database.dao;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class LookupDAO {
    private final Connection connection;
    private final String table;

    public LookupDAO(Connection connection, String table) {
        if (table == null || !table.matches("[a-z_]{2,40}")) {
            throw new IllegalArgumentException("Invalid table name: " + table);
        }
        this.connection = connection;
        this.table = table;
        ensureTable();
    }

    private void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS " + table + " (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "name TEXT NOT NULL UNIQUE, " +
            "created_at TEXT DEFAULT (datetime('now','localtime')))";
        try (Statement st = connection.createStatement()) {
            st.execute(sql);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to init table " + table, e);
        }
    }

    public List<String> getAll() throws SQLException {
        List<String> names = new ArrayList<>();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT name FROM " + table + " ORDER BY id")) {
            while (rs.next()) names.add(rs.getString("name"));
        }
        return names;
    }

    public boolean insert(String name) throws SQLException {
        if (name == null || name.trim().isEmpty()) return false;
        String sql = "INSERT INTO " + table + " (name) VALUES (?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) return false;
            throw e;
        }
    }

    public boolean delete(String name) throws SQLException {
        if (name == null) return false;
        String sql = "DELETE FROM " + table + " WHERE name = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean rename(String oldName, String newName) throws SQLException {
        if (oldName == null || newName == null || newName.trim().isEmpty()) return false;
        if (oldName.trim().equals(newName.trim())) return true;
        String sql = "UPDATE " + table + " SET name = ? WHERE name = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, newName.trim());
            ps.setString(2, oldName.trim());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) return false;
            throw e;
        }
    }

    public int count() throws SQLException {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public void seedIfEmpty(List<String> names) throws SQLException {
        if (count() > 0) return;
        String sql = "INSERT OR IGNORE INTO " + table + " (name) VALUES (?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (String n : names) {
                if (n == null || n.trim().isEmpty()) continue;
                ps.setString(1, n.trim());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
