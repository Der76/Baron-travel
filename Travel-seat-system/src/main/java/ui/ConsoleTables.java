package ui;

import model.Reservation;
import model.Trip;

import java.util.List;

/** Aligned console tables shared by the admin and user menus. */
final class ConsoleTables {

    private ConsoleTables() {
    }

    static void printTrips(List<Trip> trips) {
        String line = "+------+----------------+----------------+------------------+-----------+---------+-----------+";
        System.out.println();
        System.out.println(line);
        System.out.printf("| %-4s | %-14s | %-14s | %-16s | %-9s | %-7s | %-9s |%n",
                "ID", "ORIGIN", "DESTINATION", "DEPARTURE", "FARE", "FREE", "STATUS");
        System.out.println(line);
        if (trips.isEmpty()) {
            System.out.printf("| %-97s |%n", "No trips found.");
        }
        for (Trip t : trips) {
            System.out.printf("| %-4d | %-14s | %-14s | %-16s | P%-8.2f | %-3d/%-3d | %-9s |%n",
                    t.id(), cut(t.origin(), 14), cut(t.destination(), 14), t.departure(), t.fare(),
                    t.availableSeats(), t.totalSeats(), t.status());
        }
        System.out.println(line);
    }

    static void printReservations(List<Reservation> list) {
        String line = "+------+---------+-------------------------+------+----------------+-----------+------------+";
        System.out.println();
        System.out.println(line);
        System.out.printf("| %-4s | %-7s | %-23s | %-4s | %-14s | %-9s | %-10s |%n",
                "ID", "USER ID", "ROUTE", "SEAT", "PASSENGER", "AMOUNT", "STATUS");
        System.out.println(line);
        if (list.isEmpty()) {
            System.out.printf("| %-96s |%n", "No reservations found.");
        }
        for (Reservation r : list) {
            System.out.printf("| %-4d | %-7d | %-23s | %-4d | %-14s | P%-8.2f | %-10s |%n",
                    r.id(), r.userId(), cut(r.route(), 23), r.seatNumber(), cut(r.passengerName(), 14),
                    r.amount(), r.status());
        }
        System.out.println(line);
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "~";
    }
}
