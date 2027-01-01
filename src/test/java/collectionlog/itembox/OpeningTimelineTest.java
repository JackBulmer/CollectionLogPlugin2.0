package collectionlog.itembox;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class OpeningTimelineTest {
    private final OpeningTimeline common = new OpeningTimeline(1, false);
    private final OpeningTimeline rare = new OpeningTimeline(3, false);
    private final OpeningTimeline jackpot = new OpeningTimeline(5, true);

    @Test
    public void commonTakesAboutFourSeconds() {
        assertEquals(24, common.pulseAt(0));
        assertEquals(39, common.opensAt());
        assertEquals(77, common.endsAt());
    }

    @Test
    public void pulsesOnceForEachTier() {
        assertEquals(24, rare.pulseAt(0));
        assertEquals(41, rare.pulseAt(1));
        assertEquals(58, rare.pulseAt(2));
        assertEquals(73, rare.opensAt());
        assertEquals(111, rare.endsAt());
    }

    @Test
    public void onlyTheJackpotPulseIsLate() {
        assertEquals(75, jackpot.pulseAt(3));
        assertEquals(99, jackpot.pulseAt(4));
        assertEquals(121, jackpot.opensAt());
        assertEquals(193, jackpot.endsAt());
    }

    @Test
    public void jackpotOnItsOwnStillWorks() {
        OpeningTimeline only = new OpeningTimeline(1, true);
        assertEquals(31, only.pulseAt(0));
        assertEquals(53, only.opensAt());
    }

    @Test
    public void findsThePulseAtATick() {
        assertEquals(-1, rare.pulseNumberAt(23));
        assertEquals(0, rare.pulseNumberAt(24));
        assertEquals(2, rare.pulseNumberAt(58));
        assertEquals(-1, rare.pulseNumberAt(75));
    }

    @Test
    public void shakesHarderUntilItOpens() {
        assertEquals(0, common.shakeAt(0), 0);
        assertEquals(0, common.shakeAt(30), 0);
        assertEquals(0.5, common.shakeAt(34), 0.06);
        assertEquals(1, common.shakeAt(39), 0);
    }

    @Test
    public void fliesInTheLastSixTicks() {
        assertEquals(0, common.flightAt(71), 0);
        assertEquals(0.5, common.flightAt(74), 0);
        assertEquals(1, common.flightAt(77), 0);
    }
}
