package collectionlog.anticheat;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Item;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Marks items lying on the ground that came from a player, so picking them up gives no collection credit.
 *
 * <p>The marker is on the dropped item <em>entity</em>, not the item itself. It lasts as long as the
 * drop does (including restarts and unloaded chunks) and disappears on pickup, so it never affects
 * stacking.</p>
 */
public class ItemTrackingManager {
    private final NamespacedKey playerDroppedKey;

    public ItemTrackingManager(Plugin plugin) {
        this.playerDroppedKey = new NamespacedKey(plugin, "player_dropped");
    }

    public void markPlayerDropped(Item itemEntity) {
        itemEntity.getPersistentDataContainer().set(playerDroppedKey, PersistentDataType.BYTE, (byte) 1);
    }

    public void unmark(Item itemEntity) {
        itemEntity.getPersistentDataContainer().remove(playerDroppedKey);
    }

    public boolean isPlayerDropped(Item itemEntity) {
        return itemEntity.getPersistentDataContainer().has(playerDroppedKey, PersistentDataType.BYTE);
    }
}
