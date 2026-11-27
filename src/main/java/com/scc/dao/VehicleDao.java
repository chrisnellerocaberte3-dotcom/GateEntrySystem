package com.scc.dao;

import com.scc.model.Vehicle;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class VehicleDao {

    public List<Vehicle> getAllVehicles() throws SQLException {
        String sql = """
            SELECT v.vehicle_id, v.resident_id, r.resident_name, v.plate_number, v.vehicle_type, v.vehicle_color
            FROM Vehicle v
            JOIN Resident r ON r.resident_id = v.resident_id
            ORDER BY v.vehicle_id""";
        List<Vehicle> vehicles = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                vehicles.add(new Vehicle(
                        rs.getInt("vehicle_id"),
                        rs.getInt("resident_id"),
                        rs.getString("resident_name"),
                        rs.getString("plate_number"),
                        rs.getString("vehicle_type"),
                        rs.getString("vehicle_color")));
            }
        }
        return vehicles;
    }

    public boolean plateExists(String plateNumber) throws SQLException {
        String sql = "SELECT 1 FROM Vehicle WHERE UPPER(plate_number) = UPPER(?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, plateNumber);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Returns the new vehicle ID, or -1 on failure. */
    public int addVehicle(int residentId, String plateNumber, String vehicleType, String vehicleColor) throws SQLException {
        String sql = "INSERT INTO Vehicle (resident_id, plate_number, vehicle_type, vehicle_color) VALUES (?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, residentId);
            ps.setString(2, plateNumber);
            ps.setString(3, vehicleType);
            ps.setString(4, vehicleColor);
            if (ps.executeUpdate() == 0) {
                return -1;
            }
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getInt(1) : -1;
            }
        }
    }

    public boolean deleteVehicle(int vehicleId) throws SQLException {
        String sql = "DELETE FROM Vehicle WHERE vehicle_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, vehicleId);
            return ps.executeUpdate() > 0;
        }
    }
}