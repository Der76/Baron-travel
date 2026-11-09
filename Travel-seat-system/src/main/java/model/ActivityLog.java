package model;

/** One row of the activity_logs table (an audit-trail entry). */
public record ActivityLog(int logId, int userId, String actionType, String description, String timestamp) {
}
