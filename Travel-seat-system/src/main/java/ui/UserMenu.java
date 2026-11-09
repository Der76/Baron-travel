package ui;

import dao.ReservationDao;
import dao.TripDao;
import model.Trip;
import model.User;

import java.util.List;
import java.util.Scanner;

public class UserMenu {

    private final User user;
    private final Scanner scanner;
    private final TripDao tripDao;
    private final ReservationDao reservationDao;

    public UserMenu(User user, Scanner scanner, TripDao tripDao, ReservationDao reservationDao) {
        this.user = user;
        this.scanner = scanner;
        this.tripDao = tripDao;
        this.reservationDao = reservationDao;
    }

    public void show() {
        System.out.println("\nWelcome, " + user.username() + "!");
        System.out.println("Role: " + user.roles() + " | Status: " + user.status());
        if (!user.status().equalsIgnoreCase("APPROVED")) {
            System.out.println("NOTE: Your account is still " + user.status()
                    + ". You can view trips, but booking needs admin approval.");
        }

        boolean loggedIn = true;
        while (loggedIn) {
            System.out.println("\n--- USER MENU ---");
            System.out.println("1. View Trips");
            System.out.println("2. Book a Seat");
            System.out.println("3. My Reservations");
            System.out.println("4. Cancel a Reservation");
            System.out.println("5. Logout");

            switch (ConsoleInput.readInt(scanner, "Choose: ")) {
                case 1 -> ConsoleTables.printTrips(tripDao.getAllTrips());
                case 2 -> bookSeat();
                case 3 -> ConsoleTables.printReservations(reservationDao.getReservationsByUser(user.id()));
                case 4 -> cancelReservation();
                case 5 -> {
                    System.out.println("You have been logged out.");
                    loggedIn = false;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    private void bookSeat() {
        if (!user.status().equalsIgnoreCase("APPROVED")) {
            System.out.println("Your account must be APPROVED by an admin before you can book.");
            return;
        }
        List<Trip> trips = tripDao.getAllTrips();
        ConsoleTables.printTrips(trips);

        int tripId = ConsoleInput.readInt(scanner, "Trip ID to book (0 to cancel): ");
        if (tripId == 0) {
            return;
        }
        List<Integer> taken = tripDao.getBookedSeats(tripId);
        System.out.println("Seats already taken: " + (taken.isEmpty() ? "none" : taken));
        int seat = ConsoleInput.readInt(scanner, "Seat number: ");

        System.out.print("Passenger name (ENTER = " + user.username() + "): ");
        String passenger = scanner.nextLine().trim();
        if (passenger.isEmpty()) {
            passenger = user.username();
        }

        int result = reservationDao.processBooking(user.id(), tripId, seat, passenger);
        switch (result) {
            case ReservationDao.TRIP_UNAVAILABLE -> System.out.println("That trip does not exist or is not open.");
            case ReservationDao.INVALID_SEAT -> System.out.println("Invalid seat number for this trip.");
            case ReservationDao.SEAT_TAKEN -> System.out.println("Sorry, that seat is already taken.");
            case ReservationDao.DB_ERROR -> System.out.println("Booking failed. Please try again.");
            default -> System.out.println("SUCCESS: Seat " + seat + " booked. Reservation #" + result + ".");
        }
    }

    private void cancelReservation() {
        ConsoleTables.printReservations(reservationDao.getReservationsByUser(user.id()));
        int id = ConsoleInput.readInt(scanner, "Reservation ID to cancel (0 to go back): ");
        if (id == 0) {
            return;
        }
        if (reservationDao.updateStatus(user.id(), id, "CANCELLED", false)) {
            System.out.println("SUCCESS: Reservation #" + id + " cancelled. The seat is free again.");
        }
    }
}
