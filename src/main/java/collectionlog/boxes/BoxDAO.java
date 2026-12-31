package collectionlog.boxes;

import collectionlog.database.DatabaseType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Saves which boxes a player has unlocked and how many of each type are stored in them.
 *
 * <p>Every change to an amount is a single statement, and nothing that can fail comes after it. So if
 * a method throws, nothing was changed and the item can safely be given back.</p>
 */
final class BoxDAO {
    /** @param itemData a saved copy of the item, as text */
    record StoredType(String signature, long amount, String itemData) {
    }

    record TakeResult(int taken, long left) {
    }

    private BoxDAO() {
    }

    /** @return false if it was already unlocked */
    static boolean unlock(Connection conn, DatabaseType type, UUID playerId, BoxType box) throws SQLException {
        String insertIgnore = type == DatabaseType.SQLITE ? "INSERT OR IGNORE" : "INSERT IGNORE";
        try (PreparedStatement stmt = prepare(conn,
                insertIgnore + " INTO player_boxes (player_uuid, box, auto_store) VALUES (?, ?, 0)", playerId, box)) {
            return stmt.executeUpdate() > 0;
        }
    }

    static void lock(Connection conn, UUID playerId, BoxType box) throws SQLException {
        try (PreparedStatement stmt = prepare(conn,
                "DELETE FROM player_boxes WHERE player_uuid = ? AND box = ?", playerId, box)) {
            stmt.executeUpdate();
        }
    }

    /** @return whether automatic storing is on now, or empty if the box is locked */
    static Optional<Boolean> toggleAutoStore(Connection conn, UUID playerId, BoxType box) throws SQLException {
        try (PreparedStatement stmt = prepare(conn,
                "UPDATE player_boxes SET auto_store = 1 - auto_store WHERE player_uuid = ? AND box = ?", playerId, box)) {
            if (stmt.executeUpdate() == 0) {
                return Optional.empty();
            }
        }
        return isAutoStoring(conn, playerId, box);
    }

    /** @return the player's boxes with automatic storing on */
    static Set<BoxType> loadAutoStoring(Connection conn, UUID playerId) throws SQLException {
        Set<BoxType> boxes = EnumSet.noneOf(BoxType.class);
        for (BoxType box : BoxType.values()) {
            if (isAutoStoring(conn, playerId, box).orElse(false)) {
                boxes.add(box);
            }
        }
        return boxes;
    }

    private static Optional<Boolean> isAutoStoring(Connection conn, UUID playerId, BoxType box) throws SQLException {
        try (PreparedStatement stmt = prepare(conn,
                "SELECT auto_store FROM player_boxes WHERE player_uuid = ? AND box = ?", playerId, box);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? Optional.of(rs.getInt("auto_store") == 1) : Optional.empty();
        }
    }

    /** @return everything stored, or empty if the box is locked */
    static Optional<List<StoredType>> load(Connection conn, UUID playerId, BoxType box) throws SQLException {
        if (isAutoStoring(conn, playerId, box).isEmpty()) {
            return Optional.empty();
        }
        List<StoredType> stored = new ArrayList<>();
        try (PreparedStatement stmt = prepare(conn,
                "SELECT signature, amount, item_data FROM player_box_items"
                        + " WHERE player_uuid = ? AND box = ? AND amount > 0 ORDER BY signature", playerId, box);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                stored.add(new StoredType(rs.getString("signature"), rs.getLong("amount"), rs.getString("item_data")));
            }
        }
        return Optional.of(stored);
    }

    /**
     * The saved copy of the item is only replaced when none are left, so what comes out is what went in.
     *
     * @return the new amount
     */
    static long add(Connection conn, DatabaseType type, UUID playerId, BoxType box,
                    String signature, String itemData, int amount) throws SQLException {
        long before = getAmount(conn, playerId, box, signature);
        // item_data has to be set first: MySQL uses the new amount in anything after it
        String onExisting = type == DatabaseType.SQLITE
                ? " ON CONFLICT(player_uuid, box, signature) DO UPDATE SET"
                + " item_data = CASE WHEN amount = 0 THEN excluded.item_data ELSE item_data END,"
                + " amount = amount + excluded.amount"
                : " ON DUPLICATE KEY UPDATE"
                + " item_data = CASE WHEN amount = 0 THEN VALUES(item_data) ELSE item_data END,"
                + " amount = amount + VALUES(amount)";
        try (PreparedStatement stmt = prepare(conn,
                "INSERT INTO player_box_items (player_uuid, box, signature, amount, item_data) VALUES (?, ?, ?, ?, ?)"
                        + onExisting, playerId, box)) {
            stmt.setString(3, signature);
            stmt.setLong(4, amount);
            stmt.setString(5, itemData);
            stmt.executeUpdate();
        }
        return before + amount;
    }

    /** Takes up to the wanted amount. Only what the result says was taken may be given to the player. */
    static TakeResult take(Connection conn, UUID playerId, BoxType box, String signature, int wanted)
            throws SQLException {
        long before = getAmount(conn, playerId, box, signature);
        int taken = (int) Math.min(wanted, before);
        if (taken <= 0) {
            return new TakeResult(0, before);
        }
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE player_box_items SET amount = amount - ?"
                        + " WHERE player_uuid = ? AND box = ? AND signature = ? AND amount >= ?")) {
            stmt.setInt(1, taken);
            stmt.setString(2, playerId.toString());
            stmt.setString(3, box.getId());
            stmt.setString(4, signature);
            stmt.setInt(5, taken);
            return stmt.executeUpdate() == 1
                    ? new TakeResult(taken, before - taken)
                    : new TakeResult(0, before);
        }
    }

    private static long getAmount(Connection conn, UUID playerId, BoxType box, String signature) throws SQLException {
        try (PreparedStatement stmt = prepare(conn,
                "SELECT amount FROM player_box_items WHERE player_uuid = ? AND box = ? AND signature = ?", playerId, box)) {
            stmt.setString(3, signature);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getLong("amount") : 0;
            }
        }
    }

    /** Prepares a statement whose first two values are the player and the box. */
    private static PreparedStatement prepare(Connection conn, String sql, UUID playerId, BoxType box) throws SQLException {
        PreparedStatement stmt = conn.prepareStatement(sql);
        stmt.setString(1, playerId.toString());
        stmt.setString(2, box.getId());
        return stmt;
    }
}
