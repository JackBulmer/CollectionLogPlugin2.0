package collectionlog.teleport.data;

/** How many homes a player has set, out of how many they may have. */
public record HomeSlots(int used, int max) {

    public int left() {
        return Math.max(0, max - used);
    }

    /** For example "2 homes left". */
    public String leftText() {
        return left() + (left() == 1 ? " home left" : " homes left");
    }

    /** For example "3 of 5 used". */
    public String usedText() {
        return used + " of " + max + " used";
    }
}
