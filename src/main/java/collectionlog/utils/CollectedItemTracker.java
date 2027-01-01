package collectionlog.utils;

import collectionlog.CollectionLogPlugin;
import collectionlog.collections.CollectionDefinition;
import collectionlog.utils.CollectionMatcher.CollectionMatch;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Works out which collections an item belongs to, including mob heads, and gives credit for it. */
public class CollectedItemTracker {
    private static final String MOB_HEADS_COLLECTION = "mob_heads";

    private final CollectionLogPlugin plugin;
    private final CollectionMatcher collectionMatcher;
    private final NamespacedKey mobHeadKey;
    private final NamespacedKey mythicMobHeadKey;
    private final NamespacedKey mythicMobHeadIdKey;

    public CollectedItemTracker(CollectionLogPlugin plugin) {
        this.plugin = plugin;
        this.collectionMatcher = plugin.getCollectionMatcher();
        this.mobHeadKey = new NamespacedKey(plugin, "mob_head");
        this.mythicMobHeadKey = new NamespacedKey(plugin, "mythic_mob_head");
        this.mythicMobHeadIdKey = new NamespacedKey(plugin, "mythic_mob_head_id");
    }

    /** Gives the player collection credit for the item. */
    public void track(Player player, ItemStack item) {
        track(player, item, false);
    }

    /**
     * Gives the player collection credit for the item.
     *
     * @param silent true to only save it, without messages or milestones. Those need the plugin to be running
     * @return done once the credit is saved
     */
    public CompletableFuture<Void> track(Player player, ItemStack item, boolean silent) {
        String mythicName = readHeadTag(item, mythicMobHeadKey);
        if (mythicName != null && readHeadTag(item, mythicMobHeadIdKey) == null) {
            plugin.getLogger().warning("Mythic mob head missing HeadDatabase ID tag for mob: " + mythicName);
        }

        List<CompletableFuture<?>> saves = new ArrayList<>();
        for (CollectionMatch match : findMatches(item)) {
            saves.add(plugin.getProgressTrackingManager().trackItemCollection(player, match.collection(), match.signature(), silent)
                    .exceptionally(throwable -> {
                        plugin.getLogger().severe("Failed to track picked-up item progress: " + throwable.getMessage());
                        return null;
                    }));
        }
        return CompletableFuture.allOf(saves.toArray(CompletableFuture[]::new));
    }

    public List<CollectionMatch> findMatches(ItemStack item) {
        if (readHeadTag(item, mythicMobHeadKey) == null) {
            return collectionMatcher.findMatches(item, getMobHeadEntityType(item));
        }

        String headId = readHeadTag(item, mythicMobHeadIdKey);
        CollectionDefinition mobHeads = plugin.getSpecialCollectionLoader().getSpecialCollection(MOB_HEADS_COLLECTION);
        if (headId == null || mobHeads == null) {
            return List.of();
        }
        return List.of(new CollectionMatch(mobHeads, buildMythicMobHeadSignature(item.getItemMeta(), headId, mobHeads)));
    }

    /** @return the mob a custom head dropped from, or null if it isn't a tagged mob head */
    public EntityType getMobHeadEntityType(ItemStack item) {
        String value = readHeadTag(item, mobHeadKey);
        if (value == null) {
            return null;
        }
        // Stored format is "ENTITY_NAME_HEAD"; strip the trailing "_HEAD" to get entity name.
        String entityName = value.endsWith("_HEAD") ? value.substring(0, value.length() - 5) : value;
        try {
            return EntityType.valueOf(entityName);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** @return the MythicMobs name of the mob a head dropped from, or null if it isn't one */
    public String getMythicMobName(ItemStack item) {
        return readHeadTag(item, mythicMobHeadKey);
    }

    private String readHeadTag(ItemStack item, NamespacedKey key) {
        if (item.getType() != Material.PLAYER_HEAD || !item.hasItemMeta()) {
            return null;
        }
        String value = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return value == null || value.isBlank() ? null : value;
    }

    private String buildMythicMobHeadSignature(ItemMeta meta, String headId, CollectionDefinition mobHeadsCollection) {
        String fallbackSignature = "MYTHIC:" + headId;
        if (!meta.hasDisplayName()) {
            return fallbackSignature;
        }

        String displayName = ChatColor.stripColor(meta.getDisplayName());
        if (displayName == null || displayName.isBlank()) {
            return fallbackSignature;
        }

        String preferredSignature = displayName.trim().replaceAll("\\s+", " ") + ":" + headId;
        return mobHeadsCollection.getItems().contains(preferredSignature)
                ? preferredSignature
                : fallbackSignature;
    }
}
