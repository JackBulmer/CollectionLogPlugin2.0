package collectionlog.collections;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;

public class MissingEntriesTest {
    @Test
    public void findsOnlyWhatTheServerDoesNotHave() {
        assertEquals(List.of("WITHER_SPAWN_EGG"), MissingEntries.find(
                List.of("COW_SPAWN_EGG", "MY_OWN_ENTRY"),
                List.of("COW_SPAWN_EGG", "WITHER_SPAWN_EGG")));
    }

    @Test
    public void keepsTheServersOwnHeadForAMob() {
        assertEquals(List.of(), MissingEntries.find(List.of("SPIDER:999"), List.of("SPIDER:32706")));
    }

    @Test
    public void keepsTheServersOwnNameForACustomHead() {
        assertEquals(List.of(), MissingEntries.find(List.of("Big Bison:127453"), List.of("Bison Head:127453")));
    }

    @Test
    public void namesAndIdsAreNotMixedUp() {
        assertEquals(List.of("WITHER:6829"), MissingEntries.find(List.of("6829", "ZOMBIE"), List.of("ZOMBIE", "WITHER:6829")));
    }

    @Test
    public void addsNothingToAnUpToDateFile() {
        List<String> entries = List.of("ZOMBIE", "WITHER:6829", "Bison Head:127453");
        assertEquals(List.of(), MissingEntries.find(entries, entries));
    }
}
