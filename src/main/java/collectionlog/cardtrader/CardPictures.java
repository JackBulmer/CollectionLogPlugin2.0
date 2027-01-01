package collectionlog.cardtrader;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.function.Consumer;

/**
 * The pictures in the card trader menu. ServerManager makes them, so its methods are called by name.
 * Without ServerManager, or with an older one, the normal card is shown instead.
 */
final class CardPictures {
    static final String PLUGIN = "ServerManager";

    static final int BACK = 25106;
    static final int NEXT = 25107;
    static final int PREVIOUS = 25108;
    static final int CARD_PACK = 630001;

    private static final String MENU_PICTURES = "Server.Manager.serverManager.CustomItemManager.MenuPictures";
    private static final String CARD_TRADER = "card_trader";
    private static final String GUILD_MENU = "guild_menu";
    /** The most Minecraft can show on an item. */
    private static final int MAX_AMOUNT = 99;

    private CardPictures() {
    }

    /** @return the item with this full ID, or null if ServerManager doesn't have it */
    static ItemStack createItem(String fullId) {
        return call("createItem", String.class, fullId, ItemStack.class);
    }

    static ItemStack card(CardTrade trade) {
        ItemStack card = createItem(trade.picture());
        return isCardOf(trade, card) ? card : paper(trade.mainCard().modelData());
    }

    /** Whether ServerManager's item really is this mob's card. If its ID is wrong, it could be another item. */
    static boolean isCardOf(CardTrade trade, ItemStack card) {
        if (card == null || card.getType() != Material.PAPER || !card.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = card.getItemMeta();
        if (!meta.hasDisplayName() || !meta.hasCustomModelData()) {
            return false;
        }
        // ServerManager's own items have raw colour codes in their names, such as "&fCow Card"
        String name = ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', meta.getDisplayName())).trim();
        return name.equals(trade.mainCard().name()) && meta.getCustomModelData() == trade.mainCard().modelData();
    }

    static ItemStack shadow(CardTrade trade) {
        NamespacedKey picture = isCardOf(trade, createItem(trade.picture()))
                ? call("shadowPicture", String.class, trade.picture(), NamespacedKey.class)
                : null;
        return picture != null ? picture(picture) : card(trade);
    }

    static ItemStack big(CardTrade trade) {
        ItemStack card = card(trade);
        NamespacedKey picture = call("bigPicture", ItemStack.class, card, NamespacedKey.class);
        return picture != null ? picture(picture) : card;
    }

    static ItemStack trader(String name) {
        return picture(new NamespacedKey(CARD_TRADER, name));
    }

    static ItemStack guildMenu(String name) {
        return picture(new NamespacedKey(GUILD_MENU, name));
    }

    static ItemStack paper(int modelData) {
        return edit(new ItemStack(Material.PAPER), meta -> meta.setCustomModelData(modelData));
    }

    private static ItemStack picture(NamespacedKey model) {
        return edit(new ItemStack(Material.PAPER), meta -> meta.setItemModel(model));
    }

    static ItemStack describe(ItemStack item, String name, List<String> lore) {
        return edit(item, meta -> {
            meta.setDisplayName(name);
            meta.setLore(lore);
        });
    }

    static ItemStack hideTooltip(ItemStack item) {
        return edit(item, meta -> meta.setHideTooltip(true));
    }

    static ItemStack withNumbers(ItemStack item, List<Float> numbers) {
        return edit(item, meta -> {
            CustomModelDataComponent data = meta.getCustomModelDataComponent();
            data.setFloats(numbers);
            meta.setCustomModelDataComponent(data);
        });
    }

    static ItemStack withFlags(ItemStack item, List<Boolean> flags) {
        return edit(item, meta -> {
            CustomModelDataComponent data = meta.getCustomModelDataComponent();
            data.setFlags(flags);
            meta.setCustomModelDataComponent(data);
        });
    }

    /** Shows the amount as the stack size. Minecraft can't show 0 or more than 99. */
    static ItemStack withAmount(ItemStack item, int amount) {
        edit(item, meta -> meta.setMaxStackSize(MAX_AMOUNT));
        item.setAmount(Math.clamp(amount, 1, MAX_AMOUNT));
        return item;
    }

    private static ItemStack edit(ItemStack item, Consumer<ItemMeta> change) {
        ItemMeta meta = item.getItemMeta();
        change.accept(meta);
        item.setItemMeta(meta);
        return item;
    }

    private static <A, R> R call(String method, Class<A> argumentType, A argument, Class<R> resultType) {
        Plugin serverManager = Bukkit.getPluginManager().getPlugin(PLUGIN);
        if (serverManager == null || !serverManager.isEnabled()) {
            return null;
        }
        try {
            Class<?> pictures = Class.forName(MENU_PICTURES, true, serverManager.getClass().getClassLoader());
            return resultType.cast(pictures.getMethod(method, argumentType).invoke(null, argument));
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException e) {
            return null; // An older ServerManager
        } catch (InvocationTargetException e) {
            serverManager.getLogger().warning("MenuPictures." + method + " failed: " + e.getCause());
            return null;
        }
    }
}
