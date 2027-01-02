package collectionlog.boxes;

import java.util.Arrays;
import java.util.List;

/** Items a box accepts although they are not in its collection. Their ServerManager ID is what they are saved as. */
enum ExtraItem {
    COMMON_BAIT(BoxType.FISH, "guild_shop:common_bait", 770908, "Common Bait"),
    UNCOMMON_BAIT(BoxType.FISH, "guild_shop:uncommon_bait", 770909, "Uncommon Bait"),
    RARE_BAIT(BoxType.FISH, "guild_shop:rare_bait", 770910, "Rare Bait"),
    LEGENDARY_BAIT(BoxType.FISH, "guild_shop:legendary_bait", 770911, "Legendary Bait"),
    MYTHICAL_BAIT(BoxType.FISH, "guild_shop:mythical_bait", 770912, "Mythical Bait"),
    CARD_PACK(BoxType.TCG, "mctcg:card_pack", 630001, "Trading Card Pack");

    private final BoxType box;
    private final String id;
    private final int modelData;
    private final String displayName;

    ExtraItem(BoxType box, String id, int modelData, String displayName) {
        this.box = box;
        this.id = id;
        this.modelData = modelData;
        this.displayName = displayName;
    }

    static List<ExtraItem> of(BoxType box) {
        return Arrays.stream(values()).filter(extra -> extra.box == box).toList();
    }

    /** @return the extra item with this ID, or null */
    static ExtraItem find(BoxType box, String id) {
        return of(box).stream().filter(extra -> extra.id.equals(id)).findFirst().orElse(null);
    }

    /** Whether a collection entry such as "Common Bait:770908" is this item, in case it is added to one later. */
    boolean isEntry(String collectionEntry) {
        return collectionEntry.endsWith(":" + modelData);
    }

    /** Saved in the database, so it must never change. */
    String getId() {
        return id;
    }

    int getModelData() {
        return modelData;
    }

    String getDisplayName() {
        return displayName;
    }
}
