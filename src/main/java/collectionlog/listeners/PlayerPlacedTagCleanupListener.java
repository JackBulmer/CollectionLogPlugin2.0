package collectionlog.listeners;

import collectionlog.CollectionLogPlugin;
import collectionlog.anticheat.ContainerOriginChecker;
import collectionlog.anticheat.ContainerOriginChecker.Origin;
import collectionlog.anticheat.ItemTrackingManager;
import collectionlog.anticheat.PlayerPlacedItemTag;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Removes item tags found anywhere other than in a natural container, so items stack normally again.
 * This also repairs items that were tagged by mistake in earlier versions.
 */
public class PlayerPlacedTagCleanupListener implements Listener {
    private final CollectionLogPlugin plugin;
    private final ContainerOriginChecker originChecker;
    private final ItemTrackingManager itemTrackingManager;
    private final PlayerPlacedItemTag itemTag;

    public PlayerPlacedTagCleanupListener(CollectionLogPlugin plugin) {
        this.plugin = plugin;
        this.originChecker = plugin.getContainerOriginChecker();
        this.itemTrackingManager = plugin.getItemTrackingManager();
        this.itemTag = new PlayerPlacedItemTag(plugin);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        itemTag.removeFromCarried(event.getPlayer());
        itemTag.removeFromAll(event.getPlayer().getEnderChest());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (originChecker.check(event.getInventory()) != Origin.NATURAL) {
            itemTag.removeFromAll(event.getInventory());
        }
    }

    /**
     * A tagged item on the ground was a player's, for example from a broken container, so it gives no
     * credit. The tag is cleared after the pickup: changing the item during the event can delete the
     * part of a stack that doesn't fit in the player's inventory.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onItemPickup(EntityPickupItemEvent event) {
        if (!itemTag.isOn(event.getItem().getItemStack())) {
            return;
        }
        itemTrackingManager.markPlayerDropped(event.getItem());
        if (event.getEntity() instanceof Player player) {
            plugin.getServer().getScheduler().runTask(plugin, () -> itemTag.removeFromCarried(player));
        }
    }
}
