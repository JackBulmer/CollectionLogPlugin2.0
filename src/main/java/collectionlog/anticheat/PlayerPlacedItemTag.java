package collectionlog.anticheat;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * The tag put on items a player deposits in a natural container.
 *
 * <p>A tagged item does not stack with an untagged one, so the tag must only exist while the item is
 * inside a natural container.</p>
 */
public class PlayerPlacedItemTag {
    private final NamespacedKey key;

    public PlayerPlacedItemTag(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "player_placed_item");
    }

    public boolean isOn(ItemStack item) {
        return item != null
                && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    public void addTo(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
    }

    /** @return true if the item was tagged */
    public boolean removeFrom(ItemStack item) {
        if (!isOn(item)) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().remove(key);
        item.setItemMeta(meta);
        return true;
    }

    public void removeFromAll(Inventory inventory) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (removeFrom(item)) {
                inventory.setItem(slot, item);
            }
        }
    }

    /** Clears the tag from everything the player is carrying, including on their cursor. */
    public void removeFromCarried(Player player) {
        removeFromAll(player.getInventory());
        ItemStack cursor = player.getItemOnCursor();
        if (removeFrom(cursor)) {
            player.setItemOnCursor(cursor);
        }
    }
}
