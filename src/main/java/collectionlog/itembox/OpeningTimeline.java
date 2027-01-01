package collectionlog.itembox;

/**
 * When everything happens in an opening animation, in ticks since it started.
 *
 * <p>The box pulses once for each tier it climbs through, and the last pulse is the tier that was won.</p>
 */
record OpeningTimeline(int pulses, boolean jackpot) {
    private static final int FIRST_PULSE = 24;
    private static final int BETWEEN_PULSES = 17;
    private static final int JACKPOT_PULSE_DELAY = 7;
    private static final int SHAKE_DELAY = 6;
    private static final int FLY_TICKS = 6;

    /** @param number 0 for the first pulse */
    int pulseAt(int number) {
        boolean jackpotPulse = jackpot && number == pulses - 1;
        return FIRST_PULSE + BETWEEN_PULSES * number + (jackpotPulse ? JACKPOT_PULSE_DELAY : 0);
    }

    /** @return the number of the pulse at exactly this tick, or -1 if there isn't one */
    int pulseNumberAt(int tick) {
        for (int number = 0; number < pulses; number++) {
            if (pulseAt(number) == tick) {
                return number;
            }
        }
        return -1;
    }

    int opensAt() {
        return pulseAt(pulses - 1) + (jackpot ? 22 : 15);
    }

    int endsAt() {
        return opensAt() + (jackpot ? 72 : 38);
    }

    /** How hard the box shakes before it opens, from 0 to 1. */
    double shakeAt(int tick) {
        int start = pulseAt(pulses - 1) + SHAKE_DELAY;
        return progress(tick, start, opensAt());
    }

    /** How far the prize has flown to the player at the end, from 0 to 1. */
    double flightAt(int tick) {
        return progress(tick, endsAt() - FLY_TICKS, endsAt());
    }

    private static double progress(int tick, int start, int end) {
        return Math.clamp((double) (tick - start) / (end - start), 0.0, 1.0);
    }
}
