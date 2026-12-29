package collectionlog.listeners;

import collectionlog.CollectionLogPlugin;
import collectionlog.managers.ProgressTrackingManager;
import collectionlog.utils.CollectionMatcher;
import collectionlog.utils.ItemSignatureHelper;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Tracks crafted items for collection progress.
 */
public class CraftItemListener implements Listener {
    private final CollectionLogPlugin plugin;
    private final CollectionMatcher collectionMatcher;
    private final ProgressTrackingManager progressTrackingManager;

    public CraftItemListener(CollectionLogPlugin plugin) {
        this.plugin = plugin;
        this.collectionMatcher = plugin.getCollectionMatcher();
        this.progressTrackingManager = plugin.getProgressTrackingManager();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onCraftItem(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || collectionMatcher == null
                || progressTrackingManager == null) {
            return;
        }

        ItemStack craftedItem = event.getCurrentItem();
        if (craftedItem == null || craftedItem.getType().isAir()) {
            return;
        }

        // ServerManager cancels its own crafts and hands the item over itself, so those still count
        if (event.isCancelled() && !isServerManagerItem(craftedItem)) {
            return;
        }

        if (craftedItem.getType().name().endsWith(ItemSignatureHelper.ARMOR_TRIM_SMITHING_TEMPLATE_SUFFIX)) {
            return;
        }

        for (CollectionMatcher.CollectionMatch match : collectionMatcher.findMatches(craftedItem)) {
            progressTrackingManager.trackItemCollection(player, match.collection(), match.signature())
                    .exceptionally(throwable -> {
                        plugin.getLogger().severe("Failed to track crafted-item progress: " + throwable.getMessage());
                        return null;
                    });
        }
    }

    private static boolean isServerManagerItem(ItemStack item) {
        return item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(
                new NamespacedKey("servermanager", "custom_item_id"),
                PersistentDataType.STRING);
    }
}
