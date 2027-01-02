package collectionlog.boxes;

import java.util.Arrays;
import java.util.List;

/** The tabs of each box, from top to bottom. The Egg Box and Head Box have one, which isn't shown. */
enum BoxTab {
    EGGS(BoxType.EGG, AutoStore.EGGS, null, "", ""),
    HEADS(BoxType.HEAD, AutoStore.HEADS, null, "", ""),

    FISH_COMMON(BoxType.FISH, AutoStore.FISH, "COMMON", "fish_common", "Common Fish"),
    FISH_UNCOMMON(BoxType.FISH, AutoStore.FISH, "UNCOMMON", "fish_uncommon", "Uncommon Fish"),
    FISH_RARE(BoxType.FISH, AutoStore.FISH, "RARE", "fish_rare", "Rare Fish"),
    FISH_LEGENDARY(BoxType.FISH, AutoStore.FISH, "LEGENDARY", "fish_legendary", "Legendary Fish"),
    FISH_MYTHICAL(BoxType.FISH, AutoStore.FISH, "MYTHICAL", "fish_mythical", "Mythical Fish"),
    BAIT(BoxType.FISH, AutoStore.BAIT, null, "bait", "Bait"),

    CARDS_COMMON(BoxType.TCG, AutoStore.CARDS, "COMMON", "cards_common", "Common Cards"),
    CARDS_RARE(BoxType.TCG, AutoStore.CARDS, "RARE", "cards_rare", "Rare Cards"),
    CARDS_ULTRA_RARE(BoxType.TCG, AutoStore.CARDS, "ULTRA_RARE", "cards_ultra_rare", "Ultra-Rare Cards"),
    PACKS(BoxType.TCG, AutoStore.PACKS, null, "packs", "Card Packs");

    private final BoxType box;
    private final AutoStore autoStore;
    private final String rarity;
    private final String picture;
    private final String displayName;

    /** @param rarity the rarity of everything in it, or null for extra items or a box without tabs */
    BoxTab(BoxType box, AutoStore autoStore, String rarity, String picture, String displayName) {
        this.box = box;
        this.autoStore = autoStore;
        this.rarity = rarity;
        this.picture = picture;
        this.displayName = displayName;
    }

    static List<BoxTab> of(BoxType box) {
        return Arrays.stream(values()).filter(tab -> tab.box == box).toList();
    }

    /**
     * The tab a stored type belongs on. Anything with an unknown rarity goes on the first one, so players can
     * always get it out.
     *
     * @param rarity its rarity in the collection file, or null if unknown
     */
    static BoxTab find(BoxType box, String key, String rarity) {
        List<BoxTab> tabs = of(box);
        if (ExtraItem.find(box, StoredKey.getType(key)) != null) {
            return tabs.getLast();
        }
        return tabs.stream().filter(tab -> tab.rarity != null && tab.rarity.equalsIgnoreCase(rarity))
                .findFirst().orElse(tabs.getFirst());
    }

    /** The switch that is shown while this tab is open. */
    AutoStore getAutoStore() {
        return autoStore;
    }

    String getPicture() {
        return picture;
    }

    String getDisplayName() {
        return displayName;
    }
}
