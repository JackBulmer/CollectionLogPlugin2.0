package collectionlog.boxes;

import java.util.Arrays;
import java.util.List;

/**
 * The switches for automatic storing. A box can have more than one.
 *
 * <p>All switches of a box are saved in one number, so the value of each must never change.</p>
 */
enum AutoStore {
    EGGS(BoxType.EGG, 1, "eggs", "spawn eggs", "Spawn eggs you pick up go"),
    HEADS(BoxType.HEAD, 1, "heads", "mob heads", "Mob heads you pick up go"),
    FISH(BoxType.FISH, 1, "fish", "fish", "Fish you catch go"),
    BAIT(BoxType.FISH, 2, "bait", "bait", "Bait you pick up goes"),
    CARDS(BoxType.TCG, 1, "cards", "cards", "Cards you pick up go"),
    PACKS(BoxType.TCG, 2, "packs", "card packs", "Card packs you pick up go");

    private final BoxType box;
    private final int value;
    private final String commandWord;
    private final String displayName;
    private final String sentenceStart;

    AutoStore(BoxType box, int value, String commandWord, String displayName, String sentenceStart) {
        this.box = box;
        this.value = value;
        this.commandWord = commandWord;
        this.displayName = displayName;
        this.sentenceStart = sentenceStart;
    }

    static List<AutoStore> of(BoxType box) {
        return Arrays.stream(values()).filter(autoStore -> autoStore.box == box).toList();
    }

    BoxType getBox() {
        return box;
    }

    int getValue() {
        return value;
    }

    /** Whether this switch is on in a box's saved number. */
    boolean isOnIn(int saved) {
        return (saved & value) != 0;
    }

    /** What to type after "auto" when the box has more than one switch. */
    String getCommandWord() {
        return commandWord;
    }

    /** The full command that changes this switch. */
    String getCommand() {
        String command = "/" + box.getCommand() + " " + BoxCommand.AUTO;
        return of(box).size() > 1 ? command + " " + commandWord : command;
    }

    String getDisplayName() {
        return displayName;
    }

    /** Explains what happens when it is on or off. */
    String describe(boolean on) {
        return sentenceStart + (on ? " straight into this box." : " into your inventory.");
    }

    String describeForChat(boolean on) {
        return sentenceStart + (on ? " straight into your " + box.getDisplayName() + "." : " into your inventory.");
    }
}
