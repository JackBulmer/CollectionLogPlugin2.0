package collectionlog.boxes;

import collectionlog.utils.ServerManagerPictures;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Checks fish, bait, cards and card packs: whether they are exactly as the plugin that made them left them, and
 * which plugin that was. Caught fish have no hidden ID. Cards and packs have one from MC-TCG, and bait has one
 * from ServerManager. ServerManager can also give fish and packs, but those don't stack with the others.
 */
class PluginItemChecker {
    private static final NamespacedKey SERVER_MANAGER_ID = new NamespacedKey("servermanager", "custom_item_id");
    private static final NamespacedKey MC_TCG_ID = new NamespacedKey("mc-tcg", "item_id");

    private enum Maker {
        NONE, MC_TCG, SERVER_MANAGER;

        private String getKey() {
            return this == NONE ? "plain" : this == MC_TCG ? "mctcg" : "servermanager";
        }
    }

    /** @return the bait or pack this is, or null. Recognised by its hidden ID, never by name */
    static ExtraItem findExtra(BoxType box, ItemStack item) {
        if (item.getType() != Material.PAPER) {
            return null;
        }
        String id = readId(item, MC_TCG_ID);
        return ExtraItem.find(box, id != null ? id : readId(item, SERVER_MANAGER_ID));
    }

    /** @param copy one of the item */
    BoxItemChecker.Result check(BoxType box, String type, ItemStack copy) {
        Maker maker = readId(copy, MC_TCG_ID) != null ? Maker.MC_TCG
                : readId(copy, SERVER_MANAGER_ID) != null ? Maker.SERVER_MANAGER : Maker.NONE;
        if (maker == Maker.SERVER_MANAGER) {
            ItemStack original = ServerManagerPictures.createItem(readId(copy, SERVER_MANAGER_ID));
            if (original == null) {
                return BoxItemChecker.refuse("§cThis item can't be checked right now, so it was not stored.");
            }
            if (!getName(copy).equals(getName(original))) {
                return BoxItemChecker.refuse(BoxItemChecker.CHANGED);
            }
        } else if (getName(copy).indexOf(ChatColor.COLOR_CHAR) < 0) {
            // These plugins always colour the name, and an anvil removes the colour
            return BoxItemChecker.refuse(BoxItemChecker.CHANGED);
        }
        if (!hasOnlyExpectedData(copy)) {
            return BoxItemChecker.refuse(BoxItemChecker.CHANGED);
        }

        BoxTab tab = BoxTab.find(box, type, null);
        String key = maker == getUsualMaker(tab.getAutoStore()) ? type : StoredKey.withMaker(type, maker.getKey());
        return new BoxItemChecker.Result(key, tab.getAutoStore(), copy, null);
    }

    private static Maker getUsualMaker(AutoStore autoStore) {
        return switch (autoStore) {
            case CARDS, PACKS -> Maker.MC_TCG;
            case BAIT -> Maker.SERVER_MANAGER;
            default -> Maker.NONE;
        };
    }

    /** Whether there is nothing else on it than a name, text, custom model data and one hidden ID. */
    private static boolean hasOnlyExpectedData(ItemStack copy) {
        ItemStack stripped = copy.clone();
        ItemMeta meta = stripped.getItemMeta();
        if (meta == null || !meta.hasCustomModelData()) {
            return false;
        }
        meta.setDisplayName(null);
        meta.setLore(null);
        meta.getPersistentDataContainer().remove(MC_TCG_ID);
        meta.getPersistentDataContainer().remove(SERVER_MANAGER_ID);
        stripped.setItemMeta(meta);

        ItemStack plain = new ItemStack(copy.getType());
        ItemMeta plainMeta = plain.getItemMeta();
        plainMeta.setCustomModelData(copy.getItemMeta().getCustomModelData());
        plain.setItemMeta(plainMeta);
        return stripped.isSimilar(plain);
    }

    private static String getName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.hasDisplayName() ? meta.getDisplayName() : "";
    }

    private static String readId(ItemStack item, NamespacedKey key) {
        return item.hasItemMeta() ? item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING) : null;
    }
}
