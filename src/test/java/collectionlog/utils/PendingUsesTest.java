package collectionlog.utils;

import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PendingUsesTest {
    private final PendingUses uses = new PendingUses();
    private final UUID player = UUID.randomUUID();

    @Test
    public void oneItemCannotBeUsedTwiceAtOnce() {
        assertTrue(uses.tryStart(player, 1));
        assertFalse(uses.tryStart(player, 1));
        uses.finish(player);
        assertTrue(uses.tryStart(player, 1));
    }

    @Test
    public void twoItemsCanBeUsedQuickly() {
        assertTrue(uses.tryStart(player, 2));
        assertTrue(uses.tryStart(player, 2));
        assertFalse(uses.tryStart(player, 2));
    }

    @Test
    public void playersDoNotAffectEachOther() {
        assertTrue(uses.tryStart(player, 1));
        assertTrue(uses.tryStart(UUID.randomUUID(), 1));
    }
}
