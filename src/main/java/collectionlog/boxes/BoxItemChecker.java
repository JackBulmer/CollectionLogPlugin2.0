package collectionlog.boxes;

import collectionlog.CollectionLogPlugin;
import collectionlog.anticheat.PlayerPlacedItemTag;
import collectionlog.listeners.MobHeadDropListener;
import collectionlog.utils.CollectedItemTracker;
import collectionlog.utils.CollectionMatcher.CollectionMatch;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.Objects;

/** Decides whether an item can go in a box, and which type it is stored as. */
class BoxItemChecker {
    /**
     * @param signature what it is stored as, or null if it can't be stored. See {@link StoredKey}
     * @param autoStore the switch that stores it automatically
     * @param copy      one of the item, to save
     * @param problem   why it can't be stored
     */
    record Result(String signature, AutoStore autoStore, ItemStack copy, String problem) {
        boolean canStore() {
            return signature != null;
        }
    }

    static final String CHANGED = "§cThis item has a custom name or extra data that would be lost, so it was not stored.";

    private final PluginItemChecker pluginItems = new PluginItemChecker();
    private final CollectedItemTracker itemTracker;
    private final MobHeadDropListener mobHeads;
    private final PlayerPlacedItemTag playerPlacedTag;
    private final List<NamespacedKey> dropTags;

    BoxItemChecker(CollectionLogPlugin plugin, CollectedItemTracker itemTracker, MobHeadDropListener mobHeads) {
        this.itemTracker = itemTracker;
        this.mobHeads = mobHeads;
        this.playerPlacedTag = new PlayerPlacedItemTag(plugin);
        this.dropTags = List.of(
                new NamespacedKey(plugin, "spawn_egg"),
                new NamespacedKey(plugin, "mob_head"),
                new NamespacedKey(plugin, "mythic_mob_head"),
                new NamespacedKey(plugin, "mythic_mob_head_id"));
    }

    Result check(BoxType box, ItemStack item) {
        String signature = findSignature(box, item);
        if (signature == null) {
            return refuse("§cOnly " + box.getContents() + " can go in here.");
        }

        ItemStack copy = item.clone();
        copy.setAmount(1);
        playerPlacedTag.removeFrom(copy);

        if (box == BoxType.FISH || box == BoxType.TCG) {
            return pluginItems.check(box, signature, copy);
        }

        ItemStack original = createOriginal(copy);
        if (original == null) {
            return refuse("§cThis head can't be checked right now, so it was not stored.");
        }
        if (!isUnchanged(copy, original)) {
            return refuse(CHANGED);
        }
        return new Result(signature, AutoStore.of(box).getFirst(), copy, null);
    }

    static Result refuse(String problem) {
        return new Result(null, null, null, problem);
    }

    private String findSignature(BoxType box, ItemStack item) {
        ExtraItem extra = PluginItemChecker.findExtra(box, item);
        if (extra != null) {
            return extra.getId();
        }
        for (CollectionMatch match : itemTracker.findMatches(item)) {
            if (match.collection().getId().equals(box.getCollectionId())
                    && match.collection().getItems().contains(match.signature())) {
                return match.signature();
            }
        }
        return null;
    }

    /** @return the item as it was when it dropped, or null if HeadDatabase doesn't have the head */
    private ItemStack createOriginal(ItemStack item) {
        if (item.getType() != Material.PLAYER_HEAD) {
            return new ItemStack(item.getType());
        }
        String mythicName = itemTracker.getMythicMobName(item);
        if (mythicName != null) {
            return mobHeads.getCustomMobHead(mythicName);
        }
        EntityType entityType = itemTracker.getMobHeadEntityType(item);
        return entityType != null ? mobHeads.getMobHead(entityType) : null;
    }

    private boolean isUnchanged(ItemStack item, ItemStack original) {
        return Objects.equals(getName(item), getName(original))
                && withoutExpectedData(item).isSimilar(withoutExpectedData(original));
    }

    private static String getName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.hasDisplayName() ? meta.getDisplayName() : null;
    }

    /** Removes the name, checked separately, and what tells apart otherwise identical drops of one type. */
    private ItemStack withoutExpectedData(ItemStack item) {
        ItemStack stripped = item.clone();
        stripped.setAmount(1);
        ItemMeta meta = stripped.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(null);
            dropTags.forEach(meta.getPersistentDataContainer()::remove);
            if (meta instanceof SkullMeta skullMeta) {
                skullMeta.setOwnerProfile(null);
            }
            stripped.setItemMeta(meta);
        }
        return stripped;
    }
}
