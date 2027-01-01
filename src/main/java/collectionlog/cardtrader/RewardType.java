package collectionlog.cardtrader;

/** What the trader gives for cards. */
enum RewardType {
    HEAD("head", "Head"),
    EGG("egg", "Spawn Egg");

    private final String key;
    private final String displayName;

    RewardType(String key, String displayName) {
        this.key = key;
        this.displayName = displayName;
    }

    /** As written in the config. */
    String getKey() {
        return key;
    }

    String getDisplayName() {
        return displayName;
    }
}
