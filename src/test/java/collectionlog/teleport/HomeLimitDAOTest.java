package collectionlog.teleport;

import collectionlog.database.DatabaseType;
import collectionlog.teleport.data.TeleportSettings;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.Assert.assertEquals;

public class HomeLimitDAOTest {
    private static final TeleportSettings DEFAULTS = new TeleportSettings(5, 7, false, 3);

    private final UUID player = UUID.randomUUID();
    private Connection conn;

    @Before
    public void createTable() throws SQLException {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:");
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE player_teleport_settings (player_uuid CHAR(36) PRIMARY KEY,"
                    + " max_homes INT NOT NULL DEFAULT 5, tp_cost INT NOT NULL DEFAULT 5,"
                    + " inter_dimensional INTEGER NOT NULL DEFAULT 1, countdown_seconds INT NOT NULL DEFAULT 5)");
        }
    }

    @After
    public void close() throws SQLException {
        conn.close();
    }

    @Test
    public void newPlayerStartsFromTheDefaults() throws SQLException {
        assertEquals(OptionalInt.of(6), add());
        assertEquals("6,7,0,3", row(player));
    }

    @Test
    public void everyTicketCountsAndOtherSettingsAreKept() throws SQLException {
        insert(player, 8, 2);
        assertEquals(OptionalInt.of(9), add());
        assertEquals(OptionalInt.of(10), add());
        assertEquals("10,2,1,5", row(player));
    }

    @Test
    public void stopsAtTheLimit() throws SQLException {
        insert(player, 17, 5);
        assertEquals(OptionalInt.of(18), add());
        assertEquals(OptionalInt.empty(), add());
        assertEquals("18,5,1,5", row(player));
    }

    @Test
    public void onlyChangesThatPlayer() throws SQLException {
        UUID other = UUID.randomUUID();
        insert(other, 5, 5);
        add();
        assertEquals("5,5,1,5", row(other));
    }

    @Test
    public void removeTakesBackOneHome() throws SQLException {
        add();
        HomeLimitDAO.removeHome(conn, player);
        assertEquals("5,7,0,3", row(player));
    }

    private OptionalInt add() throws SQLException {
        return HomeLimitDAO.addHome(conn, DatabaseType.SQLITE, player, DEFAULTS);
    }

    private void insert(UUID id, int maxHomes, int tpCost) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO player_teleport_settings (player_uuid, max_homes, tp_cost) VALUES ('"
                    + id + "', " + maxHomes + ", " + tpCost + ")");
        }
    }

    private String row(UUID id) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT * FROM player_teleport_settings WHERE player_uuid = '" + id + "'")) {
            rs.next();
            return rs.getInt("max_homes") + "," + rs.getInt("tp_cost") + ","
                    + rs.getInt("inter_dimensional") + "," + rs.getInt("countdown_seconds");
        }
    }
}
