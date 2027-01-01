package collectionlog.cardtrader;

import java.util.Locale;

/** How rare a card is. Each one has its own tab and prices. */
enum CardRarity {
    COMMON("Common"),
    RARE("Rare"),
    ULTRA_RARE("Ultra-Rare");

    private final String displayName;

    CardRarity(String displayName) {
        this.displayName = displayName;
    }

    String getDisplayName() {
        return displayName;
    }

    /** As written in the files and the tab pictures, such as ultra_rare. */
    String getKey() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return the rarity, or null if there is none with this name */
    static CardRarity find(String text) {
        for (CardRarity rarity : values()) {
            if (rarity.getKey().equals(text.trim().toLowerCase(Locale.ROOT).replace('-', '_'))) {
                return rarity;
            }
        }
        return null;
    }
}
