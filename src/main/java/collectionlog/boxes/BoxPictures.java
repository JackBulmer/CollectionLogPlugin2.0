package collectionlog.boxes;

import collectionlog.collections.CollectionDefinition;
import collectionlog.gui.GUIHelper;
import collectionlog.utils.ServerManagerPictures;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Makes the icons in a box's menu. ServerManager has the pictures. */
class BoxPictures {
    private static final String STORAGE_BOX = "storage_box";
    /** The most Minecraft can show on an icon. */
    private static final int MAX_ICON_AMOUNT = 99;

    private final BoxType box;
    private final CollectionDefinition collection;
    /** ServerManager's fish or cards by custom model data. Empty for the other boxes. */
    private final Map<Integer, String> serverManagerIds;

    BoxPictures(BoxType box, CollectionDefinition collection) {
        this.box = box;
        this.collection = collection;
        this.serverManagerIds = switch (box) {
            case FISH -> ServerManagerPictures.findIds("fish");
            case TCG -> ServerManagerPictures.findIds("mctcg");
            case EGG, HEAD -> Map.of();
        };
    }

    /** A button or tab, such as storage_box:info. */
    static ItemStack button(String picture, String name, List<String> lore) {
        ItemStack icon = picture(new NamespacedKey(STORAGE_BOX, picture));
        ItemMeta meta = icon.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    private static ItemStack picture(NamespacedKey model) {
        ItemStack icon = new ItemStack(Material.PAPER);
        ItemMeta meta = icon.getItemMeta();
        meta.setItemModel(model);
        icon.setItemMeta(meta);
        return icon;
    }

    /** In colour with the amount, or a dark shadow if none are stored. */
    ItemStack item(String key, long amount) {
        String type = StoredKey.getType(key);
        ItemStack icon = inColour(type, amount > 0);
        ItemMeta colourMeta = icon.getItemMeta();
        if (colourMeta == null) {
            return icon;
        }
        String name = colourMeta.getDisplayName();
        NamespacedKey shadow = amount > 0 ? null : findShadow(type);
        if (shadow != null) {
            icon = picture(shadow);
        }
        ItemMeta meta = icon.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(List.of("§7Stored: §f" + String.format(Locale.UK, "%,d", amount)));
        meta.setMaxStackSize(MAX_ICON_AMOUNT);
        icon.setItemMeta(meta);
        icon.setAmount((int) Math.clamp(amount, 1, MAX_ICON_AMOUNT));
        return icon;
    }

    private ItemStack inColour(String type, boolean stored) {
        ExtraItem extra = ExtraItem.find(box, type);
        if (extra == null) {
            return GUIHelper.createItemDisplay(type, stored, collection.getName(), collection.getId());
        }
        ItemStack icon = new ItemStack(Material.PAPER);
        ItemMeta meta = icon.getItemMeta();
        meta.setCustomModelData(extra.getModelData());
        meta.setDisplayName((stored ? ChatColor.GREEN : ChatColor.RED) + extra.getDisplayName());
        icon.setItemMeta(meta);
        if (stored) {
            GUIHelper.applyGlow(icon);
        }
        return icon;
    }

    /** @return the shadow picture, or null if there is none and the item should be shown in colour */
    private NamespacedKey findShadow(String type) {
        return switch (box) {
            case EGG -> new NamespacedKey(STORAGE_BOX, "shadow_" + type.toLowerCase(Locale.ROOT));
            case HEAD -> new NamespacedKey(STORAGE_BOX, "shadow_head");
            case FISH -> {
                ExtraItem bait = ExtraItem.find(box, type);
                yield bait != null
                        ? new NamespacedKey(STORAGE_BOX, "shadow_" + bait.name().toLowerCase(Locale.ROOT))
                        : findServerManagerShadow(serverManagerIds.get(StoredKey.getModelData(type)));
            }
            case TCG -> {
                ExtraItem pack = ExtraItem.find(box, type);
                yield findServerManagerShadow(pack != null
                        ? pack.getId()
                        : serverManagerIds.get(StoredKey.getModelData(type)));
            }
        };
    }

    private static NamespacedKey findServerManagerShadow(String id) {
        return id == null ? null : ServerManagerPictures.shadowPicture(id);
    }
}
