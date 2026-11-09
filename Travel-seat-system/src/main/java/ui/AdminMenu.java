package ui;

import dao.ActivityLogDao;
import dao.ReservationDao;
import dao.TripDao;
import dao.UserDao;
import model.ActivityLog;
import model.User;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class AdminMenu {

    private static final List<String> VALID_ROLES = List.of("STUDENT", "TEACHER", "ADMIN");
    private static final List<String> VALID_STATUSES = List.of("APPROVED", "PENDING");

    private final User currentAdmin;
    private final Scanner scanner;
    private final UserDao userDao;
    private final ActivityLogDao logDao;
    private final TripDao tripDao;
    private final ReservationDao reservationDao;

    public AdminMenu(User currentAdmin, Scanner scanner, UserDao userDao, ActivityLogDao logDao,
                     TripDao tripDao, ReservationDao reservationDao) {
        this.currentAdmin = currentAdmin;
        this.scanner = scanner;
        this.userDao = userDao;
        this.logDao = logDao;
        this.tripDao = tripDao;
        this.reservationDao = reservationDao;
    }

    public void show() {
        System.out.println("\nWelcome, " + currentAdmin.username() + "!");
        System.out.println("Role: " + currentAdmin.roles() + " | Status: " + currentAdmin.status());

        boolean loggedIn = true;
        while (loggedIn) {
            System.out.println("\n--- ADMIN MENU ---");
            System.out.println("1. View All Users");
            System.out.println("2. Update User Role and Status");
            System.out.println("3. Approve Pending Accounts");
            System.out.println("4. Manage Trips");
            System.out.println("5. Manage Reservations");
            System.out.println("6. View System Audit Logs");
            System.out.println("7. Logout");

            int choice = ConsoleInput.readInt(scanner, "Choose: ");
            switch (choice) {
                case 1 -> displayUsersTable(userDao.getAllUsers());
                case 2 -> updateUser();
                case 3 -> approvePendingAccounts();
                case 4 -> manageTrips();
                case 5 -> manageReservations();
                case 6 -> auditLogMenu();
                case 7 -> {
                    System.out.println("You have been logged out.");
                    loggedIn = false;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    // ---------------- Users ----------------

    private void updateUser() {
        System.out.println("\n--- Update User Role and Status ---");
        displayUsersTable(userDao.getAllUsers());

        User target = null;
        while (target == null) {
            int targetUserId = ConsoleInput.readInt(scanner, "Enter User ID to update (0 to cancel): ");
            if (targetUserId == 0) {
                System.out.println("Update cancelled.");
                return;
            }
            if (targetUserId == currentAdmin.id()) {
                System.out.println("WARNING: Modifying the currently active admin account is restricted.");
                continue;
            }
            target = findUserById(targetUserId);
            if (target == null) {
                System.out.println("No user found with ID " + targetUserId + ". Try again.");
            }
        }

        String newRole = readValidRole();
        if (newRole == null) {
            System.out.println("Update cancelled.");
            return;
        }
        String newStatus = readValidStatus();
        if (newStatus == null) {
            System.out.println("Update cancelled.");
            return;
        }

        // UserDao writes the USER_APPROVED / USER_UPDATED audit logs
        if (userDao.updateUserRoleAndStatus(currentAdmin.id(), target.id(), newRole, newStatus)) {
            System.out.println("SUCCESS: User '" + target.username() + "' (ID " + target.id()
                    + ") updated -> Role: " + newRole + " | Status: " + newStatus);
        } else {
            System.out.println("Update failed. No changes were made.");
        }
    }

    private void approvePendingAccounts() {
        System.out.println("\n--- Approve Pending Accounts ---");
        List<User> pending = userDao.getPendingUsers();
        displayUsersTable(pending);
        if (pending.isEmpty()) {
            return;
        }
        int id = ConsoleInput.readInt(scanner, "Enter User ID to approve (0 to cancel): ");
        if (id == 0) {
            System.out.println("Approval cancelled.");
            return;
        }
        boolean isPending = pending.stream().anyMatch(u -> u.id() == id);
        if (!isPending) {
            System.out.println("That ID is not in the pending list.");
            return;
        }
        if (userDao.approveUser(currentAdmin.id(), id)) {
            System.out.println("SUCCESS: User ID " + id + " approved.");
        } else {
            System.out.println("Approval failed.");
        }
    }

    private User findUserById(int id) {
        for (User u : userDao.getAllUsers()) {
            if (u.id() == id) {
                return u;
            }
        }
        return null;
    }

    private void displayUsersTable(List<User> users) {
        String line = "+-------+----------------------+------------+------------+";
        System.out.println();
        System.out.println(line);
        System.out.printf("| %-5s | %-20s | %-10s | %-10s |%n", "ID", "USERNAME", "ROLE", "STATUS");
        System.out.println(line);
        if (users.isEmpty()) {
            System.out.printf("| %-53s |%n", "No users found.");
        }
        for (User u : users) {
            System.out.printf("| %-5d | %-20s | %-10s | %-10s |%n",
                    u.id(), u.username(), u.roles(), u.status());
        }
        System.out.println(line);
    }

    // ---------------- Trips & reservations (domain) ----------------

    private void manageTrips() {
        System.out.println("\n--- MANAGE TRIPS ---");
        System.out.println("1. View Trips");
        System.out.println("2. Add Trip");
        System.out.println("3. Back");
        switch (ConsoleInput.readInt(scanner, "Choose: ")) {
            case 1 -> ConsoleTables.printTrips(tripDao.getAllTrips());
            case 2 -> addTrip();
            case 3 -> { }
            default -> System.out.println("Invalid choice.");
        }
    }

    private void addTrip() {
        String origin = ConsoleInput.readNonEmpty(scanner, "Origin: ");
        String destination = ConsoleInput.readNonEmpty(scanner, "Destination: ");
        String departure = readDeparture();
        double fare = ConsoleInput.readDouble(scanner, "Fare (P): ");
        int seats = ConsoleInput.readInt(scanner, "Total seats: ");
        if (fare < 0 || seats < 1 || seats > 100) {
            System.out.println("Fare must be 0 or more and seats must be between 1 and 100.");
            return;
        }
        int id = tripDao.addTrip(currentAdmin.id(), origin, destination, departure, fare, seats);
        if (id > 0) {
            System.out.println("SUCCESS: Trip #" + id + " created.");
        } else {
            System.out.println("Trip was not created.");
        }
    }

    private String readDeparture() {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        while (true) {
            System.out.print("Departure (yyyy-MM-dd HH:mm, e.g. 2026-12-25 08:30): ");
            String text = scanner.nextLine().trim();
            try {
                LocalDateTime.parse(text, fmt);
                return text;
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date/time format.");
            }
        }
    }

    private void manageReservations() {
        System.out.println("\n--- MANAGE RESERVATIONS ---");
        System.out.println("1. View All Reservations");
        System.out.println("2. Update Reservation Status");
        System.out.println("3. Back");
        switch (ConsoleInput.readInt(scanner, "Choose: ")) {
            case 1 -> ConsoleTables.printReservations(reservationDao.getAllReservations());
            case 2 -> updateReservationStatus();
            case 3 -> { }
            default -> System.out.println("Invalid choice.");
        }
    }

    private void updateReservationStatus() {
        ConsoleTables.printReservations(reservationDao.getAllReservations());
        int id = ConsoleInput.readInt(scanner, "Reservation ID (0 to cancel): ");
        if (id == 0) {
            return;
        }
        System.out.println("1. CANCELLED");
        System.out.println("2. COMPLETED");
        String newStatus;
        switch (ConsoleInput.readInt(scanner, "New status: ")) {
            case 1 -> newStatus = "CANCELLED";
            case 2 -> newStatus = "COMPLETED";
            default -> {
                System.out.println("Invalid choice.");
                return;
            }
        }
        if (reservationDao.updateStatus(currentAdmin.id(), id, newStatus, true)) {
            System.out.println("SUCCESS: Reservation #" + id + " is now " + newStatus + ".");
        }
    }

    // ---------------- Audit log interface (Deliverable 8) ----------------

    private void auditLogMenu() {
        boolean inMenu = true;
        while (inMenu) {
            System.out.println("\n--- SYSTEM AUDIT LOGS ---");
            System.out.println("1. View All System Logs");
            System.out.println("2. Filter Logs by User ID");
            System.out.println("3. Clear Historical Logs");
            System.out.println("4. Back");

            switch (ConsoleInput.readInt(scanner, "Choose: ")) {
                case 1 -> displayLogsTable(logDao.getAllLogs());
                case 2 -> {
                    int userId = ConsoleInput.readInt(scanner, "Enter User ID to filter by: ");
                    displayLogsTable(logDao.getLogsByUserId(userId));
                }
                case 3 -> clearLogs();
                case 4 -> inMenu = false;
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    // Asks for confirmation first, then deletes everything and leaves a record of who cleared the logs
    private void clearLogs() {
        int total = logDao.getAllLogs().size();
        if (total == 0) {
            System.out.println("There are no logs to clear.");
            return;
        }
        System.out.println("WARNING: This will permanently delete " + total + " log entries.");
        System.out.print("Type YES to confirm (anything else cancels): ");
        if (!scanner.nextLine().trim().equals("YES")) {
            System.out.println("Clear cancelled. No logs were deleted.");
            return;
        }
        int deleted = logDao.clearAllLogs();
        if (deleted < 0) {
            System.out.println("Clearing logs failed. Nothing was deleted.");
            return;
        }
        System.out.println("SUCCESS: " + deleted + " log entries cleared.");
        logDao.logAction(currentAdmin.id(), "LOGS_CLEARED",
                "Admin [" + currentAdmin.id() + "] cleared " + deleted + " log entries");
    }

    // Aligned table: %-5s | %-8s | %-18s | %-35s | %-20s  (long descriptions wrap onto extra lines)
    private void displayLogsTable(List<ActivityLog> logs) {
        String format = "%-5s | %-8s | %-18s | %-35s | %-20s%n";
        String line = "-".repeat(5 + 3 + 8 + 3 + 18 + 3 + 35 + 3 + 20);
        System.out.println();
        System.out.println(line);
        System.out.printf(format, "ID", "USER ID", "ACTION TYPE", "DESCRIPTION", "TIMESTAMP");
        System.out.println(line);
        if (logs.isEmpty()) {
            System.out.println("No logs found.");
        }
        for (ActivityLog log : logs) {
            List<String> descLines = wrapText(log.description(), 35);
            System.out.printf(format, log.logId(), log.userId(), log.actionType(), descLines.get(0), log.timestamp());
            for (int i = 1; i < descLines.size(); i++) {
                System.out.printf(format, "", "", "", descLines.get(i), "");
            }
        }
        System.out.println(line);
        System.out.println("Total: " + logs.size() + " log entries");
    }

    // Splits text into pieces of at most 'width' characters, preferring to break at spaces
    private List<String> wrapText(String text, int width) {
        List<String> result = new ArrayList<>();
        String rest = text == null ? "" : text.trim();
        while (rest.length() > width) {
            int cut = rest.lastIndexOf(' ', width);
            if (cut <= 0) {
                cut = width;
            }
            result.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        result.add(rest);
        return result;
    }

    // ---------------- Input helpers ----------------

    // Returns STUDENT / TEACHER / ADMIN, or null if the user typed 0 to cancel
    private String readValidRole() {
        while (true) {
            System.out.print("Enter new role (STUDENT, TEACHER, ADMIN) or 0 to cancel: ");
            String input = scanner.nextLine().trim().toUpperCase();
            if (input.equals("0")) {
                return null;
            }
            if (VALID_ROLES.contains(input)) {
                return input;
            }
            System.out.println("Invalid role. Please enter STUDENT, TEACHER, or ADMIN.");
        }
    }

    // Returns APPROVED / PENDING, or null if the user typed 0 to cancel
    private String readValidStatus() {
        while (true) {
            System.out.print("Enter new status (APPROVED, PENDING) or 0 to cancel: ");
            String input = scanner.nextLine().trim().toUpperCase();
            if (input.equals("0")) {
                return null;
            }
            if (VALID_STATUSES.contains(input)) {
                return input;
            }
            System.out.println("Invalid status. Please enter APPROVED or PENDING.");
        }
    }
}
