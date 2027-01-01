package collectionlog.boxes;

import collectionlog.collections.CollectionDefinition;
import collectionlog.gui.GUIHelper;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One player's open box. The items shown are only pictures: {@link BoxGUI} blocks taking them. */
class BoxMenu implements InventoryHolder {
    static final int TYPES_PER_PAGE = 45;
    static final int SIZE = 54;
    static final int PREVIOUS_SLOT = 45;
    static final int INFO_SLOT = 49;
    static final int NEXT_SLOT = 53;

    private static final int PREVIOUS_ICON = 100002;
    private static final int NEXT_ICON = 100003;
    /** The most Minecraft can show on an icon. */
    private static final int MAX_ICON_AMOUNT = 99;

    /** @param item a copy of the stored item, or null if none are stored or it couldn't be read */
    record Stored(long amount, ItemStack item) {
        static final Stored NONE = new Stored(0, null);
    }

    private final BoxType box;
    private final CollectionDefinition collection;
    /** False once an admin has removed the box: items can then only be taken out. */
    private boolean unlocked;
    private boolean autoStoring;
    private final Inventory inventory;
    /** Every type in the collection's own order, so each one always has the same place. */
    private final List<String> types;
    private final Map<String, Stored> stored = new HashMap<>();
    private int page;

    BoxMenu(BoxType box, CollectionDefinition collection, boolean unlocked, boolean autoStoring) {
        this.box = box;
        this.collection = collection;
        this.unlocked = unlocked;
        this.autoStoring = autoStoring;
        this.types = new ArrayList<>(collection.getItems());
        this.inventory = Bukkit.createInventory(this, SIZE, box.getDisplayName());
    }

    /** Call when an admin gives or removes the box. Automatic storing is off after either. */
    void setUnlocked(boolean unlocked) {
        this.unlocked = unlocked;
        this.autoStoring = false;
    }

    boolean isUnlocked() {
        return unlocked;
    }

    boolean isEmpty() {
        return stored.values().stream().allMatch(type -> type.amount() <= 0);
    }

    /** @param item the copy that was saved, or null to keep the one already known */
    void setStored(String signature, long amount, ItemStack item) {
        if (!types.contains(signature)) {
            types.add(signature); // Removed from the collection since: players must still be able to get it out
        }
        stored.put(signature, new Stored(amount, item != null ? item : getStored(signature).item()));
    }

    Stored getStored(String signature) {
        return stored.getOrDefault(signature, Stored.NONE);
    }

    /** @return the type shown in a slot, or null if there isn't one */
    String getType(int slot) {
        int index = page * TYPES_PER_PAGE + slot;
        return slot >= 0 && slot < TYPES_PER_PAGE && index < types.size() ? types.get(index) : null;
    }

    void changePage(int change) {
        int newPage = page + change;
        if (newPage >= 0 && newPage < getPageCount()) {
            page = newPage;
            draw();
        }
    }

    private int getPageCount() {
        return Math.max(1, (types.size() + TYPES_PER_PAGE - 1) / TYPES_PER_PAGE);
    }

    void draw() {
        for (int slot = 0; slot < TYPES_PER_PAGE; slot++) {
            String type = getType(slot);
            inventory.setItem(slot, type == null ? null : createIcon(type));
        }
        inventory.setItem(PREVIOUS_SLOT, page > 0
                ? GUIHelper.createNavigationButton("Previous Page", PREVIOUS_ICON) : null);
        inventory.setItem(NEXT_SLOT, page < getPageCount() - 1
                ? GUIHelper.createNavigationButton("Next Page", NEXT_ICON) : null);
        inventory.setItem(INFO_SLOT, createInfoIcon());
    }

    private ItemStack createIcon(String type) {
        long amount = getStored(type).amount();
        ItemStack icon = GUIHelper.createItemDisplay(type, amount > 0, collection.getName(), collection.getId());
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            meta.setLore(List.of("§7Stored: §f" + String.format(Locale.UK, "%,d", amount)));
            meta.setMaxStackSize(MAX_ICON_AMOUNT);
            icon.setItemMeta(meta);
        }
        icon.setAmount((int) Math.max(1, Math.min(MAX_ICON_AMOUNT, amount)));
        return icon;
    }

    private ItemStack createInfoIcon() {
        ItemStack icon = new ItemStack(Material.BOOK);
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6" + box.getDisplayName() + " §7(page " + (page + 1) + " of " + getPageCount() + ")");
            List<String> lore = new ArrayList<>();
            if (unlocked) {
                lore.add("§eClick an item in your inventory §7to store the stack");
            }
            lore.add("§eLeft click §7to take 1");
            lore.add("§eShift click §7to take a stack");
            lore.add("§eDrop §7to throw away 1, or a stack with Ctrl");
            lore.add("");
            if (unlocked) {
                lore.add("§7Automatic storing: " + (autoStoring ? "§aon" : "§coff"));
                lore.add("§7Change it with §f/" + box.getCommand() + " auto");
            } else {
                lore.add("§cThis box was removed.");
                lore.add("§cYou can take items out, but not store any.");
            }
            meta.setLore(lore);
            icon.setItemMeta(meta);
        }
        return icon;
    }

    BoxType getBox() {
        return box;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
