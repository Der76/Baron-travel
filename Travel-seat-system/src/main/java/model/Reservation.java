package model;

public record Reservation(int id, int userId, int tripId, String route, int seatNumber,
                          String passengerName, double amount, String status, String createdAt) {
}
