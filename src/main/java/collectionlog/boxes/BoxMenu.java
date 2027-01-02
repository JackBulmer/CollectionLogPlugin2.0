package collectionlog.boxes;

import collectionlog.collections.CollectionDefinition;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** One player's open box. The items shown are only pictures: {@link BoxGUI} blocks taking them. */
class BoxMenu implements InventoryHolder {
    /** @param item a copy of the stored item, or null if none are stored or it couldn't be read */
    record Stored(long amount, ItemStack item) {
        static final Stored NONE = new Stored(0, null);
    }

    private final BoxType box;
    private final BoxLayout layout;
    private final BoxPictures pictures;
    private final UnaryOperator<String> rarities;
    private final Predicate<AutoStore> autoStoring;
    private final Inventory inventory;
    private final List<BoxTab> tabs;
    /** Every type in the collection's own order, so each one always has the same place. */
    private final Map<BoxTab, List<String>> types = new EnumMap<>(BoxTab.class);
    private final Map<String, Stored> stored = new HashMap<>();
    /** False once an admin has removed the box: items can then only be taken out. */
    private boolean unlocked;
    private BoxTab tab;
    private int page;

    /**
     * @param rarities    gives the rarity of a collection entry, or null
     * @param autoStoring whether a switch is on at the moment
     */
    BoxMenu(BoxType box, CollectionDefinition collection, UnaryOperator<String> rarities, boolean unlocked,
            Predicate<AutoStore> autoStoring) {
        this.box = box;
        this.layout = BoxLayout.of(box);
        this.pictures = new BoxPictures(box, collection);
        this.rarities = rarities;
        this.unlocked = unlocked;
        this.autoStoring = autoStoring;
        this.tabs = BoxTab.of(box);
        this.tab = tabs.getFirst();
        this.inventory = Bukkit.createInventory(this, BoxLayout.SIZE, box.getTitle());

        tabs.forEach(each -> types.put(each, new ArrayList<>()));
        List<ExtraItem> extras = ExtraItem.of(box);
        for (String entry : collection.getItems()) {
            if (extras.stream().noneMatch(extra -> extra.isEntry(entry))) {
                addType(entry);
            }
        }
        extras.forEach(extra -> addType(extra.getId()));
    }

    private void addType(String key) {
        types.get(BoxTab.find(box, key, rarities.apply(StoredKey.getType(key)))).add(key);
    }

    /** Call when an admin gives or removes the box. */
    void setUnlocked(boolean unlocked) {
        this.unlocked = unlocked;
    }

    boolean isUnlocked() {
        return unlocked;
    }

    boolean isEmpty() {
        return stored.values().stream().allMatch(type -> type.amount() <= 0);
    }

    /** @param item the copy that was saved, or null to keep the one already known */
    void setStored(String key, long amount, ItemStack item) {
        if (types.values().stream().noneMatch(list -> list.contains(key))) {
            addType(key); // Removed from the collection since: players must still be able to get it out
        }
        stored.put(key, new Stored(amount, item != null ? item : getStored(key).item()));
    }

    Stored getStored(String key) {
        return stored.getOrDefault(key, Stored.NONE);
    }

    /** @return the type shown in a slot, or null if there isn't one */
    String getType(int slot) {
        int place = layout.getPlace(slot);
        int index = page * layout.getItemsPerPage() + place;
        List<String> shown = types.get(tab);
        return place >= 0 && index < shown.size() ? shown.get(index) : null;
    }

    /** @return the tab in a slot, or null if there isn't one */
    BoxTab getTab(int slot) {
        int index = layout.getTab(slot);
        return index >= 0 && index < tabs.size() ? tabs.get(index) : null;
    }

    void openTab(BoxTab newTab) {
        tab = newTab;
        page = 0;
        draw();
    }

    boolean isPreviousButton(int slot) {
        return slot == layout.getPreviousSlot();
    }

    void changePage(int change) {
        int newPage = page + change;
        if (newPage >= 0 && newPage < getPageCount()) {
            page = newPage;
            draw();
        }
    }

    private int getPageCount() {
        return layout.getPageCount(types.get(tab).size());
    }

    /** The switch that is shown now. */
    AutoStore getAutoStore() {
        return tab.getAutoStore();
    }

    void draw() {
        inventory.clear();
        for (int place = 0; place < layout.getItemsPerPage(); place++) {
            int slot = layout.getItemSlot(place);
            String type = getType(slot);
            if (type != null) {
                inventory.setItem(slot, pictures.item(type, getStored(type).amount()));
            }
        }
        if (layout == BoxLayout.WITH_TABS) {
            drawTabs();
        }
        if (unlocked) {
            drawSwitch();
        }
        if (page > 0) {
            inventory.setItem(layout.getPreviousSlot(), BoxPictures.button("previous", "§6Previous Page", List.of()));
        }
        if (page < getPageCount() - 1) {
            inventory.setItem(BoxLayout.NEXT_SLOT, BoxPictures.button("next", "§6Next Page", List.of()));
        }
        inventory.setItem(BoxLayout.INFO_SLOT, createInfo());
    }

    private void drawTabs() {
        for (int i = 0; i < tabs.size(); i++) {
            BoxTab each = tabs.get(i);
            inventory.setItem(BoxLayout.getTabSlot(i), BoxPictures.button(
                    each.getPicture() + (each == tab ? "_on" : "_off"), "§6" + each.getDisplayName(), List.of()));
        }
    }

    private void drawSwitch() {
        AutoStore autoStore = getAutoStore();
        boolean on = autoStoring.test(autoStore);
        String name = "§6Auto-store " + autoStore.getDisplayName() + ": " + (on ? "§aON" : "§cOFF");
        List<String> lore = List.of("§7" + autoStore.describe(on), "§eClick to turn " + (on ? "off" : "on"));
        inventory.setItem(BoxLayout.SWITCH_SLOT, BoxPictures.button(on ? "switch_on" : "switch_off", name, lore));
        inventory.setItem(BoxLayout.SWITCH_END_SLOT, BoxPictures.button("blank", name, lore));
    }

    private ItemStack createInfo() {
        List<String> lore = new ArrayList<>();
        if (unlocked) {
            lore.add("§eClick an item in your inventory §7to store the stack");
        }
        lore.add("§eLeft click §7to take 1");
        lore.add("§eShift click §7to take a stack");
        lore.add("§eDrop §7to throw away 1, or a stack with Ctrl");
        lore.add("");
        if (unlocked) {
            lore.add("§7Automatic storing: " + (autoStoring.test(getAutoStore()) ? "§aon" : "§coff"));
            lore.add("§7Change it with the switch or §f" + getAutoStore().getCommand());
        } else {
            lore.add("§cThis box was removed.");
            lore.add("§cYou can take items out, but not store any.");
        }
        String openTab = tab.getDisplayName().isEmpty() ? "" : tab.getDisplayName() + ", ";
        return BoxPictures.button("info", "§6" + box.getDisplayName()
                + " §7(" + openTab + "page " + (page + 1) + " of " + getPageCount() + ")", lore);
    }

    BoxType getBox() {
        return box;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
