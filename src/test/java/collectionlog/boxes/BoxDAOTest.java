package collectionlog.boxes;

import collectionlog.boxes.BoxDAO.RemoveResult;
import collectionlog.boxes.BoxDAO.StoredType;
import collectionlog.boxes.BoxDAO.TakeResult;
import collectionlog.database.DatabaseType;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class BoxDAOTest {
    private static final String COW = "COW_SPAWN_EGG";

    private final UUID player = UUID.randomUUID();
    private Connection conn;

    @Before
    public void createTables() throws Exception {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:");
        String schema;
        try (InputStream in = getClass().getResourceAsStream("/schema.sql")) {
            schema = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String statement : schema.split(";")) {
            int start = statement.indexOf("CREATE TABLE IF NOT EXISTS player_box");
            if (start >= 0) {
                try (Statement stmt = conn.createStatement()) {
                    stmt.execute(statement.substring(start));
                }
            }
        }
    }

    @After
    public void close() throws SQLException {
        conn.close();
    }

    @Test
    public void unlocksOncePerBox() throws SQLException {
        assertTrue(unlock(BoxType.EGG));
        assertFalse(unlock(BoxType.EGG));
        assertTrue(unlock(BoxType.HEAD));
        BoxDAO.lock(conn, player, BoxType.EGG);
        assertTrue(unlock(BoxType.EGG));
    }

    @Test
    public void lockedBoxCannotBeOpenedOrSwitchedToAuto() throws SQLException {
        assertEquals(Optional.empty(), BoxDAO.load(conn, player, BoxType.EGG));
        assertEquals(Optional.empty(), BoxDAO.toggleAutoStore(conn, player, AutoStore.EGGS));
    }

    @Test
    public void automaticStoringStartsOffAndIsSavedPerBox() throws SQLException {
        unlock(BoxType.EGG);
        unlock(BoxType.HEAD);
        assertEquals(EnumSet.noneOf(AutoStore.class), BoxDAO.loadAutoStoring(conn, player));
        assertEquals(Optional.of(true), BoxDAO.toggleAutoStore(conn, player, AutoStore.HEADS));
        assertEquals(EnumSet.of(AutoStore.HEADS), BoxDAO.loadAutoStoring(conn, player));
        assertEquals(Optional.of(false), BoxDAO.toggleAutoStore(conn, player, AutoStore.HEADS));
    }

    @Test
    public void theTwoSwitchesOfABoxDontChangeEachOther() throws SQLException {
        unlock(BoxType.FISH);
        assertEquals(Optional.of(true), BoxDAO.toggleAutoStore(conn, player, AutoStore.BAIT));
        assertEquals(EnumSet.of(AutoStore.BAIT), BoxDAO.loadAutoStoring(conn, player));
        assertEquals(Optional.of(true), BoxDAO.toggleAutoStore(conn, player, AutoStore.FISH));
        assertEquals(EnumSet.of(AutoStore.FISH, AutoStore.BAIT), BoxDAO.loadAutoStoring(conn, player));
        assertEquals(Optional.of(false), BoxDAO.toggleAutoStore(conn, player, AutoStore.BAIT));
        assertEquals(EnumSet.of(AutoStore.FISH), BoxDAO.loadAutoStoring(conn, player));
    }

    @Test
    public void automaticStoringFromBeforeThereWereTwoSwitchesStaysOn() throws SQLException {
        unlock(BoxType.EGG);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("UPDATE player_boxes SET auto_store = 1");
        }
        assertEquals(EnumSet.of(AutoStore.EGGS), BoxDAO.loadAutoStoring(conn, player));
        assertEquals(Optional.of(false), BoxDAO.toggleAutoStore(conn, player, AutoStore.EGGS));
    }

    @Test
    public void takenItemsCanBePutBackWithTheirSavedCopy() throws SQLException {
        unlock(BoxType.EGG);
        add("copy", 5);
        take(5);
        assertEquals(new StoredType(COW, 3, "copy"), BoxDAO.putBack(conn, player, BoxType.EGG, COW, 3));
        assertEquals(List.of(new StoredType(COW, 3, "copy")), contents());
    }

    @Test
    public void itemsThatWereNeverStoredCannotBePutBack() {
        assertThrows(SQLException.class, () -> BoxDAO.putBack(conn, player, BoxType.EGG, COW, 3));
    }

    @Test
    public void removedBoxKeepsItsItemsUntilTheyAreTakenOut() throws SQLException {
        unlock(BoxType.EGG);
        add("copy", 70);
        assertEquals(new RemoveResult(true, 70, 1), BoxDAO.lock(conn, player, BoxType.EGG));
        assertEquals(new RemoveResult(false, 70, 1), BoxDAO.lock(conn, player, BoxType.EGG));

        assertFalse(BoxDAO.load(conn, player, BoxType.EGG).orElseThrow().unlocked());
        assertEquals(List.of(new StoredType(COW, 70, "copy")), contents());
        take(70);
        assertEquals(Optional.empty(), BoxDAO.load(conn, player, BoxType.EGG));
    }

    @Test
    public void givingARemovedBoxBackRestoresItWithAutomaticStoringOff() throws SQLException {
        unlock(BoxType.EGG);
        BoxDAO.toggleAutoStore(conn, player, AutoStore.EGGS);
        add("copy", 5);
        BoxDAO.lock(conn, player, BoxType.EGG);
        assertTrue(unlock(BoxType.EGG));
        assertTrue(BoxDAO.load(conn, player, BoxType.EGG).orElseThrow().unlocked());
        assertEquals(List.of(new StoredType(COW, 5, "copy")), contents());
        assertEquals(EnumSet.noneOf(AutoStore.class), BoxDAO.loadAutoStoring(conn, player));
    }

    @Test
    public void amountsAddUpPastAStack() throws SQLException {
        unlock(BoxType.EGG);
        assertEquals(64, add("copy", 64));
        assertEquals(128, add("copy", 64));
        assertEquals(List.of(new StoredType(COW, 128, "copy")), contents());
    }

    @Test
    public void neverTakesMoreThanIsStored() throws SQLException {
        add("copy", 70);
        assertEquals(new TakeResult(64, 6), take(64));
        assertEquals(new TakeResult(6, 0), take(64));
        assertEquals(new TakeResult(0, 0), take(1));
    }

    @Test
    public void takingSomethingNeverStoredGivesNothing() throws SQLException {
        assertEquals(new TakeResult(0, 0), take(1));
    }

    @Test
    public void keepsTheFirstCopyUntilTheTypeIsEmptied() throws SQLException {
        unlock(BoxType.EGG);
        add("first", 1);
        add("second", 1);
        assertEquals(List.of(new StoredType(COW, 2, "first")), contents());
        take(2);
        assertEquals(List.of(), contents());
        add("third", 5);
        assertEquals(List.of(new StoredType(COW, 5, "third")), contents());
    }

    @Test
    public void playersAndBoxesAreSeparate() throws SQLException {
        add("copy", 3);
        assertEquals(new TakeResult(0, 0), BoxDAO.take(conn, UUID.randomUUID(), BoxType.EGG, COW, 1));
        assertEquals(new TakeResult(0, 0), BoxDAO.take(conn, player, BoxType.HEAD, COW, 1));
        assertEquals(new TakeResult(1, 2), take(1));
    }

    private boolean unlock(BoxType box) throws SQLException {
        return BoxDAO.unlock(conn, DatabaseType.SQLITE, player, box);
    }

    private long add(String copy, int amount) throws SQLException {
        return BoxDAO.add(conn, DatabaseType.SQLITE, player, BoxType.EGG, COW, copy, amount);
    }

    private TakeResult take(int amount) throws SQLException {
        return BoxDAO.take(conn, player, BoxType.EGG, COW, amount);
    }

    private List<StoredType> contents() throws SQLException {
        return BoxDAO.load(conn, player, BoxType.EGG).orElseThrow().types();
    }
}
