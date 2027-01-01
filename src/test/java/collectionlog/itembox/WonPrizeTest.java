package collectionlog.itembox;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class WonPrizeTest {
    @Test
    public void isTheSameAfterSaving() {
        WonPrize prize = new WonPrize("GOLDEN_APPLE", 3, "Very rare", true, 2);
        assertEquals(prize, WonPrize.fromText(prize.toText()));
    }

    @Test
    public void tierNamesCanContainAnything() {
        WonPrize prize = new WonPrize("STONE", 1, "A|B|C", false, 0);
        assertEquals(prize, WonPrize.fromText(prize.toText()));
    }

    @Test
    public void refusesOtherText() {
        assertThrows(IllegalArgumentException.class, () -> WonPrize.fromText("STONE"));
    }

    @Test
    public void describesTheItem() {
        assertEquals("1 Golden Apple", new WonPrize("GOLDEN_APPLE", 1, "Rare", false, 0).describe());
        assertEquals("1 Music Disc 5", new WonPrize("MUSIC_DISC_5", 1, "Very rare", false, 0).describe());
    }
}
