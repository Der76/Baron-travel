package dao;

import model.Trip;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class TripDao {

    private final ActivityLogDao logDao = new ActivityLogDao();

    // Adds a trip (admin) and logs TRIP_CREATED. Returns the new trip id, or -1 on error.
    public int addTrip(int adminId, String origin, String destination, String departure, double fare, int totalSeats) {
        String sql = "INSERT INTO trips (origin, destination, departure, fare, total_seats) VALUES (?, ?, ?, ?, ?)";
        String idSql = "SELECT last_insert_rowid()";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, origin);
            ps.setString(2, destination);
            ps.setString(3, departure);
            ps.setDouble(4, fare);
            ps.setInt(5, totalSeats);
            ps.executeUpdate();
            int tripId;
            try (PreparedStatement idPs = conn.prepareStatement(idSql);
                 ResultSet rs = idPs.executeQuery()) {
                tripId = rs.next() ? rs.getInt(1) : -1;
            }
            logDao.logAction(adminId, "TRIP_CREATED", "Admin [" + adminId + "] created Trip #" + tripId
                    + ": " + origin + " -> " + destination + " (" + totalSeats + " seats)");
            return tripId;
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return -1;
        }
    }

    // All trips with the number of seats that are still free
    public List<Trip> getAllTrips() {
        List<Trip> trips = new ArrayList<>();
        String sql = "SELECT t.id, t.origin, t.destination, t.departure, t.fare, t.total_seats, t.status, "
                + "t.total_seats - (SELECT COUNT(*) FROM reservations r WHERE r.trip_id = t.id AND r.status = 'BOOKED') AS available "
                + "FROM trips t ORDER BY t.departure, t.id";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                trips.add(new Trip(rs.getInt("id"), rs.getString("origin"), rs.getString("destination"),
                        rs.getString("departure"), rs.getDouble("fare"), rs.getInt("total_seats"),
                        rs.getInt("available"), rs.getString("status")));
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return trips;
    }

    // Seat numbers that are currently BOOKED on a trip
    public List<Integer> getBookedSeats(int tripId) {
        List<Integer> seats = new ArrayList<>();
        String sql = "SELECT seat_number FROM reservations WHERE trip_id = ? AND status = 'BOOKED' ORDER BY seat_number";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tripId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    seats.add(rs.getInt(1));
                }
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return seats;
    }
}
