package collectionlog.listeners;

import collectionlog.CollectionLogPlugin;
import collectionlog.anticheat.ItemTrackingManager;
import collectionlog.utils.CollectedItemTracker;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;

/**
 * Gives collection credit for items picked up from the ground.
 * Items dropped by a player, including your own, can be picked up but never give credit.
 */
public class ItemPickupListener implements Listener {
    private final CollectionLogPlugin plugin;
    private final ItemTrackingManager itemTrackingManager;
    private final CollectedItemTracker itemTracker;

    public ItemPickupListener(CollectionLogPlugin plugin) {
        this.plugin = plugin;
        this.itemTrackingManager = plugin.getItemTrackingManager();
        this.itemTracker = new CollectedItemTracker(plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player picker)) {
            return;
        }

        boolean playerDropped = itemTrackingManager.isPlayerDropped(event.getItem());
        if (plugin.getConfig().getBoolean("plugin.debug", false)) {
            plugin.getLogger().info(picker.getName() + " picked up " + event.getItem().getItemStack().getType()
                    + (playerDropped ? " dropped by a player (no collection credit)" : " (collection credit)"));
        }

        if (!playerDropped) {
            itemTracker.track(picker, event.getItem().getItemStack());
        }
    }
}
