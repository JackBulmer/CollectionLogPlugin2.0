package collectionlog.boxes;

/** Where everything goes in a box's menu. Tabs take up the first column, so those boxes show fewer items. */
enum BoxLayout {
    WITHOUT_TABS(0, 45),
    WITH_TABS(1, 52);

    static final int SIZE = 54;
    static final int NEXT_SLOT = 53;
    /** The picture of the switch is two slots wide. */
    static final int SWITCH_SLOT = 48;
    static final int SWITCH_END_SLOT = 49;
    static final int INFO_SLOT = 50;

    private static final int COLUMNS = 9;
    private static final int ITEM_ROWS = 5;

    private final int firstColumn;
    private final int previousSlot;

    BoxLayout(int firstColumn, int previousSlot) {
        this.firstColumn = firstColumn;
        this.previousSlot = previousSlot;
    }

    static BoxLayout of(BoxType box) {
        return BoxTab.of(box).size() > 1 ? WITH_TABS : WITHOUT_TABS;
    }

    int getPreviousSlot() {
        return previousSlot;
    }

    int getItemsPerPage() {
        return (COLUMNS - firstColumn) * ITEM_ROWS;
    }

    int getPageCount(int items) {
        return Math.max(1, Math.ceilDiv(items, getItemsPerPage()));
    }

    /** @param place the item's place on the page, from 0 */
    int getItemSlot(int place) {
        int width = COLUMNS - firstColumn;
        return place / width * COLUMNS + place % width + firstColumn;
    }

    /** @return the item's place on the page, or -1 if items aren't shown in this slot */
    int getPlace(int slot) {
        int column = slot % COLUMNS;
        return slot < 0 || slot >= ITEM_ROWS * COLUMNS || column < firstColumn
                ? -1
                : slot / COLUMNS * (COLUMNS - firstColumn) + column - firstColumn;
    }

    /** @return which tab is in this slot, from 0, or -1 if it isn't in the tab column */
    int getTab(int slot) {
        return firstColumn > 0 && slot >= 0 && slot < SIZE && slot % COLUMNS == 0 ? slot / COLUMNS : -1;
    }

    static int getTabSlot(int tab) {
        return tab * COLUMNS;
    }
}
