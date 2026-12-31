package collectionlog.utils;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;

/** Recognises items made by the ServerManager plugin by their hidden ID, never by name. */
public final class ServerManagerItems {
    public static final String HOME_TICKET = "guild_shop:home_ticket";

    private static final NamespacedKey ID_KEY = new NamespacedKey("servermanager", "custom_item_id");

    private ServerManagerItems() {
    }

    public static boolean is(ItemStack item, String id) {
        return item != null
                && item.hasItemMeta()
                && id.equals(item.getItemMeta().getPersistentDataContainer().get(ID_KEY, PersistentDataType.STRING));
    }

    /** Whether this is a right click with the item in the main hand that no other plugin has blocked. */
    public static boolean isRightClickWith(PlayerInteractEvent event, String id) {
        return event.getHand() == EquipmentSlot.HAND
                && (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)
                && event.useItemInHand() != Event.Result.DENY
                && is(event.getItem(), id);
    }

    /** How many of the item the player is carrying. */
    public static int count(Player player, String id) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (is(item, id)) {
                count += item.getAmount();
            }
        }
        return count;
    }

    /**
     * Takes one of the item, from the main hand if possible.
     *
     * @return false if the player isn't carrying any
     */
    public static boolean takeOne(Player player, String id) {
        PlayerInventory inventory = player.getInventory();
        if (takeOne(inventory, inventory.getHeldItemSlot(), id)) {
            return true;
        }
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (takeOne(inventory, slot, id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean takeOne(PlayerInventory inventory, int slot, String id) {
        ItemStack item = inventory.getItem(slot);
        if (!is(item, id)) {
            return false;
        }
        if (item.getAmount() <= 1) {
            inventory.setItem(slot, null);
        } else {
            item.setAmount(item.getAmount() - 1);
            inventory.setItem(slot, item);
        }
        return true;
    }
}
