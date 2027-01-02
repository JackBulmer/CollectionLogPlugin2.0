package collectionlog.boxes;

/** The virtual inventories a player can unlock with a ticket. */
public enum BoxType {
    EGG("egg", "Egg Box", "eggbox", "spawn_eggs", "guild_shop:egg_box_ticket",
            "spawn eggs from the collection log", "\uE174\uE112\uE175"),
    HEAD("head", "Head Box", "headbox", "mob_heads", "guild_shop:head_box_ticket",
            "mob heads from the collection log", "\uE176\uE112\uE177"),
    FISH("fish", "Fish Cooler", "fishcooler", "jb_fishing_plus", "guild_shop:fish_cooler_ticket",
            "custom fish and bait", "\uE170\uE112\uE171"),
    TCG("tcg", "TCG Binder", "tcgbinder", "tcg", "guild_shop:tcg_binder_ticket",
            "trading cards and card packs", "\uE172\uE112\uE173");

    private static final String TITLE_START = "\uE116§f";

    private final String id;
    private final String displayName;
    private final String command;
    private final String collectionId;
    private final String ticketId;
    private final String contents;
    private final String background;

    BoxType(String id, String displayName, String command, String collectionId, String ticketId, String contents,
            String background) {
        this.id = id;
        this.displayName = displayName;
        this.command = command;
        this.collectionId = collectionId;
        this.ticketId = ticketId;
        this.contents = contents;
        this.background = background;
    }

    /** Saved in the database, so it must never change. */
    public String getId() {
        return id;
    }

    /** @return the box with this ID, or null */
    public static BoxType find(String id) {
        for (BoxType box : values()) {
            if (box.id.equalsIgnoreCase(id)) {
                return box;
            }
        }
        return null;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCommand() {
        return command;
    }

    /** The collection whose items can be stored in this box. {@link ExtraItem} has the other ones. */
    public String getCollectionId() {
        return collectionId;
    }

    public String getTicketId() {
        return ticketId;
    }

    /** What the box holds, as shown to players. */
    public String getContents() {
        return contents;
    }

    /** The menu's title, which draws its background. */
    public String getTitle() {
        return TITLE_START + background;
    }
}
