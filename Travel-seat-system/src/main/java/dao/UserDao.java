package dao;

import model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserDao {

    private final ActivityLogDao logDao = new ActivityLogDao();

    public boolean usernameExists(String username) {
        String sql = "SELECT 1 FROM users WHERE username = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return false;
        }
    }

    // Returns the id of a username, or -1 if it does not exist
    public int getUserIdByUsername(String username) {
        String sql = "SELECT id FROM users WHERE username = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return -1;
    }

    // New accounts always start as PENDING
    public boolean register(String username, String password, String role) {
        String sql = "INSERT INTO users (username, password, roles, status) VALUES (?, ?, ?, 'PENDING')";
        boolean inserted;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, password);
            ps.setString(3, role);
            inserted = ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return false;
        }
        if (inserted) {
            int newId = getUserIdByUsername(username);
            if (newId > 0) {
                logDao.logAction(newId, "USER_REGISTERED",
                        "User " + username + " (ID: " + newId + ") registered as " + role + " (PENDING).");
            }
        }
        return inserted;
    }

    public Optional<User> login(String username, String password) {
        String sql = "SELECT id, username, password, roles, status FROM users WHERE username = ? AND password = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, password);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapUser(rs));
                }
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return Optional.empty();
    }

    // Returns every user, ordered by id (used for the admin table)
    public List<User> getAllUsers() {
        return queryUsers("SELECT id, username, password, roles, status FROM users ORDER BY id", null);
    }

    // Accounts waiting for admin approval
    public List<User> getPendingUsers() {
        return queryUsers("SELECT id, username, password, roles, status FROM users WHERE status = ? ORDER BY id", "PENDING");
    }

    private List<User> queryUsers(String sql, String statusParam) {
        List<User> users = new ArrayList<>();
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (statusParam != null) {
                ps.setString(1, statusParam);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    users.add(mapUser(rs));
                }
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return users;
    }

    // Approves a PENDING account and writes a USER_APPROVED audit log. Returns true if a row was changed.
    public boolean approveUser(int adminId, int userId) {
        String sql = "UPDATE users SET status = 'APPROVED' WHERE id = ? AND status <> 'APPROVED'";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            if (ps.executeUpdate() > 0) {
                logDao.logAction(adminId, "USER_APPROVED",
                        "Admin [" + adminId + "] approved account for User ID " + userId);
                return true;
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
        }
        return false;
    }

    // Updates a user's role and status, then logs exactly what changed (USER_APPROVED / USER_UPDATED).
    public boolean updateUserRoleAndStatus(int adminId, int userId, String newRole, String newStatus) {
        String selectSql = "SELECT roles, status FROM users WHERE id = ?";
        String updateSql = "UPDATE users SET roles = ?, status = ? WHERE id = ?";
        String oldRole;
        String oldStatus;
        try (Connection conn = DatabaseConnection.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return false;
                    }
                    oldRole = rs.getString("roles");
                    oldStatus = rs.getString("status");
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setString(1, newRole.toUpperCase());
                ps.setString(2, newStatus.toUpperCase());
                ps.setInt(3, userId);
                if (ps.executeUpdate() == 0) {
                    return false;
                }
            }
        } catch (SQLException e) {
            System.out.println("Error: " + e.getMessage());
            return false;
        }

        if (!oldStatus.equalsIgnoreCase(newStatus)) {
            if (newStatus.equalsIgnoreCase("APPROVED")) {
                logDao.logAction(adminId, "USER_APPROVED",
                        "Admin [" + adminId + "] approved account for User ID " + userId);
            } else {
                logDao.logAction(adminId, "USER_UPDATED",
                        "Admin [" + adminId + "] changed status of User " + userId + " to " + newStatus.toUpperCase());
            }
        }
        if (!oldRole.equalsIgnoreCase(newRole)) {
            logDao.logAction(adminId, "USER_UPDATED",
                    "Admin [" + adminId + "] changed role of User " + userId + " to " + newRole.toUpperCase());
        }
        return true;
    }

    private User mapUser(ResultSet rs) throws SQLException {
        return new User(
                rs.getInt("id"),
                rs.getString("username"),
                rs.getString("password"),
                rs.getString("roles"),
                rs.getString("status"));
    }
}
