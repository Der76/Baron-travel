package dao;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Creates / upgrades all tables when the application starts. */
public class DatabaseInitializer {

    private static final String CREATE_USERS_SQL = """
            CREATE TABLE IF NOT EXISTS users (
                id       INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT NOT NULL UNIQUE,
                password TEXT NOT NULL,
                roles    TEXT NOT NULL CHECK (roles IN ('ADMIN', 'TEACHER', 'STUDENT')),
                status   TEXT NOT NULL DEFAULT 'PENDING'
            )
            """;

    // Deliverable 8: audit trail table. user_id references users(id) with ON DELETE CASCADE.
    private static final String CREATE_ACTIVITY_LOGS_SQL = """
            CREATE TABLE IF NOT EXISTS activity_logs (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id     INTEGER NOT NULL,
                action_type TEXT NOT NULL,
                description TEXT,
                timestamp   DATETIME DEFAULT (datetime('now', 'localtime')),
                FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
            )
            """;

    // Domain tables: seat reservation
    private static final String CREATE_TRIPS_SQL = """
            CREATE TABLE IF NOT EXISTS trips (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                origin      TEXT NOT NULL,
                destination TEXT NOT NULL,
                departure   TEXT NOT NULL,
                fare        REAL NOT NULL CHECK (fare >= 0),
                total_seats INTEGER NOT NULL CHECK (total_seats > 0),
                status      TEXT NOT NULL DEFAULT 'OPEN'
            )
            """;

    private static final String CREATE_RESERVATIONS_SQL = """
            CREATE TABLE IF NOT EXISTS reservations (
                id             INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id        INTEGER NOT NULL,
                trip_id        INTEGER NOT NULL,
                seat_number    INTEGER NOT NULL,
                passenger_name TEXT NOT NULL,
                amount         REAL NOT NULL,
                status         TEXT NOT NULL DEFAULT 'BOOKED'
                               CHECK (status IN ('BOOKED', 'CANCELLED', 'COMPLETED')),
                created_at     DATETIME DEFAULT (datetime('now', 'localtime')),
                FOREIGN KEY (user_id) REFERENCES users(id),
                FOREIGN KEY (trip_id) REFERENCES trips(id)
            )
            """;

    // A seat can only be BOOKED once per trip (cancelled seats can be booked again)
    private static final String CREATE_SEAT_INDEX_SQL =
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_active_seat ON reservations (trip_id, seat_number) WHERE status = 'BOOKED'";

    public static void initialize() {
        try (Connection conn = DatabaseConnection.getConnection()) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("PRAGMA foreign_keys = OFF"); // off while tables are rebuilt
            }
            migrateOldUsersTableIfNeeded(conn);
            try (Statement stmt = conn.createStatement()) {
                stmt.execute(CREATE_USERS_SQL);
            }
            seedDefaultAdmin(conn);
            migrateActivityLogsIfNeeded(conn);
            try (Statement stmt = conn.createStatement()) {
                stmt.execute(CREATE_ACTIVITY_LOGS_SQL);
                stmt.execute(CREATE_TRIPS_SQL);
                stmt.execute(CREATE_RESERVATIONS_SQL);
                stmt.execute(CREATE_SEAT_INDEX_SQL);
                stmt.execute("PRAGMA foreign_keys = ON");
            }
            seedSampleTrips(conn);
        } catch (SQLException e) {
            System.out.println("Database setup failed: " + e.getMessage());
        }
    }

    private static String getTableSql(Connection conn, String table) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = '" + table + "'")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    // Old databases only allowed TEACHER/STUDENT in the CHECK constraint.
    // SQLite cannot alter a CHECK, so we rebuild the table and copy the rows over.
    private static void migrateOldUsersTableIfNeeded(Connection conn) throws SQLException {
        String tableSql = getTableSql(conn, "users");
        if (tableSql == null || tableSql.contains("'ADMIN'")) {
            return; // no table yet, or already up to date
        }
        conn.setAutoCommit(false);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE users RENAME TO users_old");
            stmt.execute(CREATE_USERS_SQL);
            stmt.execute("INSERT INTO users (id, username, password, roles, status) "
                    + "SELECT id, username, password, roles, status FROM users_old");
            stmt.execute("DROP TABLE users_old");
            conn.commit();
            System.out.println("Database upgraded: ADMIN role is now supported.");
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    // An earlier version of activity_logs had no ON DELETE CASCADE: rebuild it and keep the old rows.
    private static void migrateActivityLogsIfNeeded(Connection conn) throws SQLException {
        String tableSql = getTableSql(conn, "activity_logs");
        if (tableSql == null || tableSql.contains("ON DELETE CASCADE")) {
            return;
        }
        conn.setAutoCommit(false);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE activity_logs RENAME TO activity_logs_old");
            stmt.execute(CREATE_ACTIVITY_LOGS_SQL);
            String oldId = tableSql.contains("log_id") ? "log_id" : "id";
            stmt.execute("INSERT INTO activity_logs (id, user_id, action_type, description, timestamp) "
                    + "SELECT " + oldId + ", user_id, action_type, description, timestamp FROM activity_logs_old "
                    + "WHERE user_id IN (SELECT id FROM users)");
            stmt.execute("DROP TABLE activity_logs_old");
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    // Creates a default admin (admin / admin123) only if no ADMIN exists yet
    private static void seedDefaultAdmin(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT 1 FROM users WHERE roles = 'ADMIN' LIMIT 1")) {
            if (rs.next()) {
                return;
            }
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("INSERT OR IGNORE INTO users (username, password, roles, status) "
                    + "VALUES ('admin', 'admin123', 'ADMIN', 'APPROVED')");
            System.out.println("Default admin created -> username: admin | password: admin123");
        }
    }

    // A few sample trips so the booking feature can be tried right away
    private static void seedSampleTrips(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT 1 FROM trips LIMIT 1")) {
            if (rs.next()) {
                return;
            }
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO trips (origin, destination, departure, fare, total_seats) VALUES "
                    + "('Cebu City', 'Manila', '2026-12-20 08:00', 1500.00, 20), "
                    + "('Cebu City', 'Davao', '2026-12-21 09:30', 1200.00, 15), "
                    + "('Manila', 'Baguio', '2026-12-22 06:00', 650.00, 12)");
        }
    }
}
