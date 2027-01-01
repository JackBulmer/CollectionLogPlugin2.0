package collectionlog.itembox;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * A prize that has been won, in a form that can be saved.
 *
 * @param announce  whether everyone on the server is told
 * @param boxesLeft how many more boxes the player could open that day
 */
record WonPrize(String item, int amount, String tierName, boolean announce, int boxesLeft) {
    private static final String SEPARATOR = "|";
    private static final int PARTS = 5;

    String toText() {
        // The tier name comes last, as it is the only part that could contain the separator
        return String.join(SEPARATOR, item, String.valueOf(amount), String.valueOf(announce),
                String.valueOf(boxesLeft), tierName);
    }

    /** @throws IllegalArgumentException if the text didn't come from {@link #toText} */
    static WonPrize fromText(String text) {
        String[] parts = text.split("\\|", PARTS);
        if (parts.length != PARTS) {
            throw new IllegalArgumentException("Not a saved prize: " + text);
        }
        return new WonPrize(parts[0], Integer.parseInt(parts[1]), parts[4],
                Boolean.parseBoolean(parts[2]), Integer.parseInt(parts[3]));
    }

    /** For example "3 Oak Planks". */
    String describe() {
        return amount + " " + formatName(item);
    }

    /** For example "OAK_PLANKS" becomes "Oak Planks". */
    static String formatName(String item) {
        return Arrays.stream(item.toLowerCase(Locale.ROOT).split("_"))
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));
    }
}
