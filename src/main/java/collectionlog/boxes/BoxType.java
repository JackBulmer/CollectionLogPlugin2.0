package collectionlog.boxes;

/** The virtual inventories a player can unlock with a ticket. */
public enum BoxType {
    EGG("egg", "Egg Box", "eggbox", "spawn_eggs", "guild_shop:egg_box_ticket", "spawn eggs"),
    HEAD("head", "Head Box", "headbox", "mob_heads", "guild_shop:head_box_ticket", "mob heads");

    private final String id;
    private final String displayName;
    private final String command;
    private final String collectionId;
    private final String ticketId;
    private final String contents;

    BoxType(String id, String displayName, String command, String collectionId, String ticketId, String contents) {
        this.id = id;
        this.displayName = displayName;
        this.command = command;
        this.collectionId = collectionId;
        this.ticketId = ticketId;
        this.contents = contents;
    }

    /** Saved in the database, so it must never change. */
    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCommand() {
        return command;
    }

    /** The collection whose items can be stored in this box. */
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
}
