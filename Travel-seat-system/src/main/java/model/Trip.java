package model;

public record Trip(int id, String origin, String destination, String departure,
                   double fare, int totalSeats, int availableSeats, String status) {
}
