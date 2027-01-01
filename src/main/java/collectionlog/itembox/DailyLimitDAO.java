package collectionlog.itembox;

import collectionlog.database.DatabaseType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Counts how many Random Item Boxes each player has opened in their current 24 hours. */
final class DailyLimitDAO {
    static final long PERIOD_MILLIS = TimeUnit.HOURS.toMillis(24);

    /**
     * @param allowed     false if the limit was already reached
     * @param left        how many more can be opened before the period ends
     * @param millisToEnd how long until the period ends
     */
    record Result(boolean allowed, int left, long millisToEnd) {
    }

    private DailyLimitDAO() {
    }

    /**
     * Counts one opened box if the player is under the limit. The check and the count are a single
     * statement, so boxes opened at the same moment can't go past the limit.
     */
    static Result tryOpen(Connection conn, DatabaseType type, UUID playerId, int limit, long now) throws SQLException {
        String insertIgnore = type == DatabaseType.SQLITE ? "INSERT OR IGNORE" : "INSERT IGNORE";
        try (PreparedStatement stmt = conn.prepareStatement(
                insertIgnore + " INTO player_item_boxes (player_uuid, period_start, opened) VALUES (?, ?, 0)")) {
            stmt.setString(1, playerId.toString());
            stmt.setLong(2, now);
            stmt.executeUpdate();
        }

        // Start a new period if the last one is over, or if nothing was opened in it
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE player_item_boxes SET period_start = ?, opened = 0"
                        + " WHERE player_uuid = ? AND (period_start <= ? OR opened = 0)")) {
            stmt.setLong(1, now);
            stmt.setString(2, playerId.toString());
            stmt.setLong(3, now - PERIOD_MILLIS);
            stmt.executeUpdate();
        }

        boolean allowed;
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE player_item_boxes SET opened = opened + 1 WHERE player_uuid = ? AND opened < ?")) {
            stmt.setString(1, playerId.toString());
            stmt.setInt(2, limit);
            allowed = stmt.executeUpdate() > 0;
        }

        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT period_start, opened FROM player_item_boxes WHERE player_uuid = ?")) {
            stmt.setString(1, playerId.toString());
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Item box count disappeared for " + playerId);
                }
                return new Result(allowed, Math.max(0, limit - rs.getInt("opened")),
                        rs.getLong("period_start") + PERIOD_MILLIS - now);
            }
        }
    }

    /** Forgets what the player has opened, so their next box starts a new period. */
    static void reset(Connection conn, UUID playerId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM player_item_boxes WHERE player_uuid = ?")) {
            stmt.setString(1, playerId.toString());
            stmt.executeUpdate();
        }
    }

    /** Takes back one opened box counted by {@link #tryOpen}. */
    static void undoOpen(Connection conn, UUID playerId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE player_item_boxes SET opened = opened - 1 WHERE player_uuid = ? AND opened > 0")) {
            stmt.setString(1, playerId.toString());
            stmt.executeUpdate();
        }
    }
}
