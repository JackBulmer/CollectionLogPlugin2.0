package collectionlog.listeners;

import collectionlog.CollectionLogPlugin;
import collectionlog.anticheat.ItemTrackingManager;
import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Tracks items dropped from player inventories.
 * Prevents anyone, including the player who dropped them, from getting collection credit.
 */
public class PlayerDropItemListener implements Listener {
    private static final double DEATH_DROP_SEARCH_RADIUS = 2.5;

    private final CollectionLogPlugin plugin;
    private final ItemTrackingManager itemTrackingManager;

    public PlayerDropItemListener(CollectionLogPlugin plugin) {
        this.plugin = plugin;
        this.itemTrackingManager = plugin.getItemTrackingManager();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        Player player = event.getPlayer();

        itemTrackingManager.markPlayerDropped(event.getItemDrop());

        if (plugin.getConfig().getBoolean("plugin.debug", false)) {
            plugin.getLogger().info(player.getName() + " dropped "
                    + event.getItemDrop().getItemStack().getType() + " x"
                    + event.getItemDrop().getItemStack().getAmount());
        }
    }

    /** If a natural drop merges into a player's, the stack keeps the credit the natural drop deserves. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemMerge(ItemMergeEvent event) {
        if (!itemTrackingManager.isPlayerDropped(event.getEntity())) {
            itemTrackingManager.unmark(event.getTarget());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (event.getDrops().isEmpty()) {
            return;
        }

        Player player = event.getEntity();
        Location deathLocation = player.getLocation();

        // Delay one tick to capture spawned item entities from death drops
        new BukkitRunnable() {
            @Override
            public void run() {
                try {
                    deathLocation.getWorld().getNearbyEntities(
                            deathLocation,
                            DEATH_DROP_SEARCH_RADIUS,
                            DEATH_DROP_SEARCH_RADIUS,
                            DEATH_DROP_SEARCH_RADIUS
                    ).forEach(entity -> {
                        if (entity instanceof Item itemEntity && !itemEntity.isDead()) {
                            itemTrackingManager.markPlayerDropped(itemEntity);
                        }
                    });

                    if (plugin.getConfig().getBoolean("plugin.debug", false)) {
                        plugin.getLogger().info("Tracked death drops for " + player.getName());
                    }
                } catch (Exception e) {
                    plugin.getLogger().severe("Failed to track player death drops: " + e.getMessage());
                }
            }
        }.runTaskLater(plugin, 1L);
    }
}
