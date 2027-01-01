package collectionlog.itembox;

import collectionlog.database.DatabaseType;
import collectionlog.itembox.DailyLimitDAO.Result;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DailyLimitDAOTest {
    private static final long DAY = DailyLimitDAO.PERIOD_MILLIS;
    private static final long START = 1_000_000_000_000L;

    private final UUID player = UUID.randomUUID();
    private Connection conn;

    @Before
    public void createTable() throws Exception {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:");
        String schema;
        try (InputStream in = getClass().getResourceAsStream("/schema.sql")) {
            schema = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        int start = schema.indexOf("CREATE TABLE IF NOT EXISTS player_item_boxes");
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(schema.substring(start, schema.indexOf(';', start)));
        }
    }

    @After
    public void close() throws SQLException {
        conn.close();
    }

    @Test
    public void refusesTheFourthBox() throws SQLException {
        assertEquals(new Result(true, 2, DAY), open(START));
        assertEquals(new Result(true, 1, DAY - 1_000), open(START + 1_000));
        assertEquals(new Result(true, 0, DAY - 2_000), open(START + 2_000));
        assertEquals(new Result(false, 0, DAY - 3_000), open(START + 3_000));
    }

    @Test
    public void newPeriodStartsExactlyADayAfterTheFirstBox() throws SQLException {
        open(START);
        open(START + DAY / 2);
        open(START + DAY / 2);
        assertEquals(new Result(false, 0, 1), open(START + DAY - 1));
        assertEquals(new Result(true, 2, DAY), open(START + DAY));
    }

    @Test
    public void refusedTriesDoNotCount() throws SQLException {
        for (int i = 0; i < 10; i++) {
            open(START);
        }
        assertEquals(new Result(true, 2, DAY), open(START + DAY));
    }

    @Test
    public void undoGivesOneBack() throws SQLException {
        open(START);
        open(START);
        open(START);
        DailyLimitDAO.undoOpen(conn, player);
        assertEquals(new Result(true, 0, DAY), open(START));
    }

    @Test
    public void periodDoesNotStartWithAnUndoneBox() throws SQLException {
        open(START);
        DailyLimitDAO.undoOpen(conn, player);
        assertEquals(new Result(true, 2, DAY), open(START + 5_000));
    }

    @Test
    public void resetStartsANewPeriodForOnlyThatPlayer() throws SQLException {
        UUID other = UUID.randomUUID();
        DailyLimitDAO.tryOpen(conn, DatabaseType.SQLITE, other, 3, START);
        open(START);
        open(START);
        open(START);
        DailyLimitDAO.reset(conn, player);
        assertEquals(new Result(true, 2, DAY), open(START + 5_000));
        assertEquals(new Result(true, 1, DAY), DailyLimitDAO.tryOpen(conn, DatabaseType.SQLITE, other, 3, START));
    }

    @Test
    public void aRaisedLimitAppliesStraightAway() throws SQLException {
        open(START);
        open(START);
        open(START);
        assertEquals(new Result(true, 1, DAY), DailyLimitDAO.tryOpen(conn, DatabaseType.SQLITE, player, 5, START));
    }

    @Test
    public void playersAreSeparate() throws SQLException {
        open(START);
        open(START);
        open(START);
        assertTrue(DailyLimitDAO.tryOpen(conn, DatabaseType.SQLITE, UUID.randomUUID(), 3, START).allowed());
    }

    private Result open(long now) throws SQLException {
        return DailyLimitDAO.tryOpen(conn, DatabaseType.SQLITE, player, 3, now);
    }
}
