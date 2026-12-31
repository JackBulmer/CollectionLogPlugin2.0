package collectionlog.teleport;

import collectionlog.database.DatabaseType;
import collectionlog.teleport.data.TeleportSettings;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.OptionalInt;
import java.util.UUID;

/** Raises and lowers one player's maximum number of homes. */
final class HomeLimitDAO {
    private HomeLimitDAO() {
    }

    /**
     * Adds one home. The limit check and the increase are a single statement, so tickets used at the
     * same moment all count and can never go past the limit.
     *
     * @param defaults used to create the player's row if they don't have one yet
     * @return the new maximum, or empty if the player is already at the limit
     */
    static OptionalInt addHome(Connection conn, DatabaseType type, UUID playerId, TeleportSettings defaults)
            throws SQLException {
        String insertIgnore = type == DatabaseType.SQLITE ? "INSERT OR IGNORE" : "INSERT IGNORE";
        try (PreparedStatement stmt = conn.prepareStatement(insertIgnore
                + " INTO player_teleport_settings (player_uuid, max_homes, tp_cost, inter_dimensional, countdown_seconds)"
                + " VALUES (?, ?, ?, ?, ?)")) {
            stmt.setString(1, playerId.toString());
            stmt.setInt(2, defaults.getMaxHomes());
            stmt.setInt(3, defaults.getTpCost());
            stmt.setBoolean(4, defaults.isInterDimensional());
            stmt.setInt(5, defaults.getCountdownSeconds());
            stmt.executeUpdate();
        }

        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE player_teleport_settings SET max_homes = max_homes + 1 WHERE player_uuid = ? AND max_homes < ?")) {
            stmt.setString(1, playerId.toString());
            stmt.setInt(2, TeleportSettings.MAX_HOMES_LIMIT);
            if (stmt.executeUpdate() == 0) {
                return OptionalInt.empty();
            }
        }

        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT max_homes FROM player_teleport_settings WHERE player_uuid = ?")) {
            stmt.setString(1, playerId.toString());
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Teleport settings disappeared for " + playerId);
                }
                return OptionalInt.of(rs.getInt("max_homes"));
            }
        }
    }

    /** Takes back one home given by {@link #addHome}. */
    static void removeHome(Connection conn, UUID playerId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE player_teleport_settings SET max_homes = max_homes - 1 WHERE player_uuid = ? AND max_homes > 0")) {
            stmt.setString(1, playerId.toString());
            stmt.executeUpdate();
        }
    }
}
