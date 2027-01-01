package collectionlog.cardtrader;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Where the cards go. They fill columns 1 to 8 of the first five rows, or only 1 to 4 when a card is open.
 * The numbers must match ServerManager's "card_trader" pictures.
 */
final class AlbumLayout {
    static final int ROWS = 5;
    private static final int INVENTORY_COLUMNS = 9;
    private static final int WIDE = 8;
    private static final int NARROW = 4;

    private AlbumLayout() {
    }

    private static int columns(boolean cardOpen) {
        return cardOpen ? NARROW : WIDE;
    }

    static int perPage(boolean cardOpen) {
        return columns(cardOpen) * ROWS;
    }

    /** At least 1, so an empty album still has a page. */
    static int pages(int cards, boolean cardOpen) {
        return Math.max(1, Math.ceilDiv(cards, perPage(cardOpen)));
    }

    /** @param place the card's place on the page, from 0 */
    static int slot(int place, boolean cardOpen) {
        return place / columns(cardOpen) * INVENTORY_COLUMNS + place % columns(cardOpen) + 1;
    }

    /** The slot of the tab in this row, from 0. */
    static int tabSlot(int row) {
        return row * INVENTORY_COLUMNS;
    }

    /** The number that puts the ring around this place. Only used when a card is open. */
    static float ring(int place) {
        return place;
    }

    /** The flags that turn pockets green: row x 8 + column, also when a card is open. */
    static List<Boolean> greenPockets(List<Integer> places, boolean cardOpen) {
        Boolean[] flags = new Boolean[WIDE * ROWS];
        Arrays.fill(flags, false);
        for (int place : places) {
            flags[place / columns(cardOpen) * WIDE + place % columns(cardOpen)] = true;
        }
        return List.of(flags);
    }

    /** How many digits, then each digit: 12 is [2, 1, 2]. */
    static List<Float> digits(int number) {
        String text = String.valueOf(number);
        List<Float> digits = new ArrayList<>();
        digits.add((float) text.length());
        for (char digit : text.toCharArray()) {
            digits.add((float) (digit - '0'));
        }
        return digits;
    }
}
