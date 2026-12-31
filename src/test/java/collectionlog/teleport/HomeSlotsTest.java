package collectionlog.teleport;

import collectionlog.teleport.data.HomeSlots;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class HomeSlotsTest {
    @Test
    public void showsHomesLeftAndUsed() {
        HomeSlots slots = new HomeSlots(3, 5);
        assertEquals("2 homes left", slots.leftText());
        assertEquals("3 of 5 used", slots.usedText());
    }

    @Test
    public void oneHomeIsSingular() {
        assertEquals("1 home left", new HomeSlots(4, 5).leftText());
    }

    @Test
    public void neverGoesBelowZeroIfTheLimitWasLowered() {
        assertEquals("0 homes left", new HomeSlots(6, 5).leftText());
    }
}
