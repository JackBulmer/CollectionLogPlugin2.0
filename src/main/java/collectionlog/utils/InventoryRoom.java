package collectionlog.utils;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Works out how much of an item fits in a player's inventory. */
public final class InventoryRoom {
    private InventoryRoom() {
    }

    public static int count(Player player, ItemStack item) {
        int room = 0;
        for (ItemStack content : player.getInventory().getStorageContents()) {
            if (content == null || content.getType().isAir()) {
                room += item.getMaxStackSize();
            } else if (content.isSimilar(item)) {
                room += Math.max(0, item.getMaxStackSize() - content.getAmount());
            }
        }
        return room;
    }
}
