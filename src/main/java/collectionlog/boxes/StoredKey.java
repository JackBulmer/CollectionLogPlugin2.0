package collectionlog.boxes;

/**
 * What a type is saved as in the database: a collection entry or an {@link ExtraItem} ID.
 *
 * <p>The same fish, card or pack can be made by two plugins, which then don't stack. The less usual one is
 * saved apart, with its maker behind a #, so players always get back exactly what they put in.</p>
 */
public final class StoredKey {
    private static final char SEPARATOR = '#';

    private StoredKey() {
    }

    static String withMaker(String type, String maker) {
        return type + SEPARATOR + maker;
    }

    /** Removes the maker, if there is one. */
    public static String getType(String key) {
        int separator = key.lastIndexOf(SEPARATOR);
        return separator < 0 ? key : key.substring(0, separator);
    }

    /** @return the number behind the name in an entry such as "Eel:1029", or -1 */
    static int getModelData(String key) {
        String type = getType(key);
        try {
            return Integer.parseInt(type.substring(type.lastIndexOf(':') + 1).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
