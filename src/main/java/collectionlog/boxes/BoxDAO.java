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
 * <p>The two are separate, so a box removed by an admin keeps its items: one that isn't unlocked but
 * still has items can only be taken from, until it is empty.</p>
 *
 * <p>Every change to an amount is a single statement, and nothing that can fail comes after it. So if
 * a method throws, nothing was changed and the item can safely be given back.</p>
 */
final class BoxDAO {
    /** @param itemData a saved copy of the item, as text */
    record StoredType(String signature, long amount, String itemData) {
    }

    /** @param unlocked false if items can only be taken out */
    record StoredBox(boolean unlocked, List<StoredType> types) {
    }

    record TakeResult(int taken, long left) {
    }

    /** @param removed false if the box wasn't unlocked */
    record RemoveResult(boolean removed, long itemsLeft, int typesLeft) {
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

    /** Removes the unlock but leaves the items, however many there are. */
    static RemoveResult lock(Connection conn, UUID playerId, BoxType box) throws SQLException {
        long items;
        int types;
        try (PreparedStatement stmt = prepare(conn,
                "SELECT COUNT(*) AS types_left, COALESCE(SUM(amount), 0) AS items_left FROM player_box_items"
                        + " WHERE player_uuid = ? AND box = ? AND amount > 0", playerId, box);
             ResultSet rs = stmt.executeQuery()) {
            rs.next();
            items = rs.getLong("items_left");
            types = rs.getInt("types_left");
        }
        try (PreparedStatement stmt = prepare(conn,
                "DELETE FROM player_boxes WHERE player_uuid = ? AND box = ?", playerId, box)) {
            return new RemoveResult(stmt.executeUpdate() > 0, items, types);
        }
    }

    /** @return whether the switch is on now, or empty if the box is locked */
    static Optional<Boolean> toggleAutoStore(Connection conn, UUID playerId, AutoStore autoStore) throws SQLException {
        int value = autoStore.getValue();
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE player_boxes SET auto_store = CASE WHEN (auto_store & ?) = 0 THEN auto_store + ?"
                        + " ELSE auto_store - ? END WHERE player_uuid = ? AND box = ?")) {
            stmt.setInt(1, value);
            stmt.setInt(2, value);
            stmt.setInt(3, value);
            stmt.setString(4, playerId.toString());
            stmt.setString(5, autoStore.getBox().getId());
            if (stmt.executeUpdate() == 0) {
                return Optional.empty();
            }
        }
        return getAutoStoring(conn, playerId, autoStore.getBox()).map(autoStore::isOnIn);
    }

    /** @return the switches the player has on, in all boxes */
    static Set<AutoStore> loadAutoStoring(Connection conn, UUID playerId) throws SQLException {
        Set<AutoStore> switches = EnumSet.noneOf(AutoStore.class);
        for (BoxType box : BoxType.values()) {
            int saved = getAutoStoring(conn, playerId, box).orElse(0);
            AutoStore.of(box).stream().filter(autoStore -> autoStore.isOnIn(saved)).forEach(switches::add);
        }
        return switches;
    }

    /** @return the saved number with all switches of the box, or empty if it is locked */
    private static Optional<Integer> getAutoStoring(Connection conn, UUID playerId, BoxType box) throws SQLException {
        try (PreparedStatement stmt = prepare(conn,
                "SELECT auto_store FROM player_boxes WHERE player_uuid = ? AND box = ?", playerId, box);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? Optional.of(rs.getInt("auto_store")) : Optional.empty();
        }
    }

    /** @return the box, or empty if it is locked and has nothing left to take out */
    static Optional<StoredBox> load(Connection conn, UUID playerId, BoxType box) throws SQLException {
        boolean unlocked = getAutoStoring(conn, playerId, box).isPresent();
        List<StoredType> stored = new ArrayList<>();
        try (PreparedStatement stmt = prepare(conn,
                "SELECT signature, amount, item_data FROM player_box_items"
                        + " WHERE player_uuid = ? AND box = ? AND amount > 0 ORDER BY signature", playerId, box);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                stored.add(new StoredType(rs.getString("signature"), rs.getLong("amount"), rs.getString("item_data")));
            }
        }
        return unlocked || !stored.isEmpty() ? Optional.of(new StoredBox(unlocked, stored)) : Optional.empty();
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

    /**
     * Puts back items that were taken. Their saved copy is still there, also when none were left.
     *
     * @return the type with its new amount
     */
    static StoredType putBack(Connection conn, UUID playerId, BoxType box, String signature, int amount) throws SQLException {
        StoredType before = null;
        try (PreparedStatement stmt = prepare(conn,
                "SELECT amount, item_data FROM player_box_items WHERE player_uuid = ? AND box = ? AND signature = ?", playerId, box)) {
            stmt.setString(3, signature);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    before = new StoredType(signature, rs.getLong("amount"), rs.getString("item_data"));
                }
            }
        }
        if (before == null) {
            throw new SQLException(signature + " was never stored by " + playerId);
        }
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE player_box_items SET amount = amount + ? WHERE player_uuid = ? AND box = ? AND signature = ?")) {
            stmt.setInt(1, amount);
            stmt.setString(2, playerId.toString());
            stmt.setString(3, box.getId());
            stmt.setString(4, signature);
            stmt.executeUpdate();
        }
        return new StoredType(signature, before.amount() + amount, before.itemData());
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
