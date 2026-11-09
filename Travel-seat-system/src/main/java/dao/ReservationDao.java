package dao;

import model.Reservation;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Core business process of the Travel Seat and Reservation System. */
public class ReservationDao {

    // Result codes of processBooking (a positive number is the new reservation id)
    public static final int TRIP_UNAVAILABLE = -1;
    public static final int INVALID_SEAT = -2;
    public static final int SEAT_TAKEN = -3;
    public static final int DB_ERROR = -4;

    private final ActivityLogDao logDao = new ActivityLogDao();

    // Core business process: books a seat and logs SEAT_BOOKED.
    public int processBooking(int userId, int tripId, int seatNumber, String passengerName) {
        String tripSql = "SELECT origin, destination, fare, total_seats, status FROM trips WHERE id = ?";
        String insertSql = "INSERT INTO reservations (user_id, trip_id, seat_number, passenger_name, amount) VALUES (?, ?, ?, ?, ?)";
        String idSql = "SELECT last_insert_rowid()";
        try (Connection conn = DatabaseConnection.getConnection()) {
            String origin;
            String destination;
            double fare;
            int totalSeats;
            try (PreparedStatement ps = conn.prepareStatement(tripSql)) {
                ps.setInt(1, tripId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next() || !"OPEN".equals(rs.getString("status"))) {
                        return TRIP_UNAVAILABLE;
                    }
                    origin = rs.getString("origin");
                    destination = rs.getString("destination");
                    fare = rs.getDouble("fare");
                    totalSeats = rs.getInt("total_seats");
                }
            }
            if (seatNumber < 1 || seatNumber > totalSeats) {
                return INVALID_SEAT;
            }

            int reservationId;
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setInt(1, userId);
                ps.setInt(2, tripId);
                ps.setInt(3, seatNumber);
                ps.setString(4, passengerName);
                ps.setDouble(5, fare);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(idSql);
                 ResultSet rs = ps.executeQuery()) {
                reservationId = rs.next() ? rs.getInt(1) : -1;
            }

            logDao.logAction(userId, "SEAT_BOOKED", String.format(Locale.US,
                    "Processed booking #%d: Seat %d on Trip #%d (%s -> %s) for %s - Total: P%.2f",
                    reservationId, seatNumber, tripId, origin, destination, passengerName, fare));
            return reservationId;
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
                return SEAT_TAKEN; // the unique index blocks double booking
            }
            System.out.println("Error: " + e.getMessage());
            return DB_ERROR;
        }
    }

    // Lifecycle update: BOOKED -> CANCELLED / COMPLETED, logged as BOOKING_STATUS.
    // isAdmin = true lets an admin change anyone's reservation; users may only change their own.
    public boolean updateStatus(int actorId, int reservationId, String newStatus, boolean isAdmin) {
        String selectSql = "SELECT user_id, status FROM reservations WHERE id = ?";
        String updateSql = "UPDATE reservations SET status = ? WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection()) {
            int ownerId;
            String oldStatus;
            try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                ps.setInt(1, reservationId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("Reservation not found.");
                        return false;
                    }
                    ownerId = rs.getInt("user_id");
                    oldStatus = rs.getString("status");
                }
            }
            if (!isAdmin && ownerId != actorId) {
                System.out.println("You can only change your own reservations.");
                return false;
            }
            if (!"BOOKED".equals(oldStatus)) {
                System.out.println("Only BOOKED reservations can be changed (this one is " + oldStatus + ").");
                return false;
            }
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, newStatus);
                ps.setInt(2, reservationId);
                if (ps.executeUpdate() == 0) {
                    return false;
                }
            }
            logDao.logAction(actorId, "BOOKING_STATUS",
                    "Updated Reservation #" + reservationId + " status from " + oldStatus + " to " + newStatus);
            return true;
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return false;
        }
    }

    public List<Reservation> getReservationsByUser(int userId) {
        return query("WHERE r.user_id = ? ", userId);
    }

    public List<Reservation> getAllReservations() {
        return query("", null);
    }

    private List<Reservation> query(String whereClause, Integer userId) {
        List<Reservation> list = new ArrayList<>();
        String sql = "SELECT r.id, r.user_id, r.trip_id, t.origin || ' -> ' || t.destination AS route, r.seat_number, "
                + "r.passenger_name, r.amount, r.status, r.created_at "
                + "FROM reservations r JOIN trips t ON t.id = r.trip_id " + whereClause + "ORDER BY r.id DESC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (userId != null) {
                ps.setInt(1, userId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Reservation(rs.getInt("id"), rs.getInt("user_id"), rs.getInt("trip_id"),
                            rs.getString("route"), rs.getInt("seat_number"), rs.getString("passenger_name"),
                            rs.getDouble("amount"), rs.getString("status"), rs.getString("created_at")));
                }
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return list;
    }
}
