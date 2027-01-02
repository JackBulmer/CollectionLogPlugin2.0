package collectionlog.cardtrader;

import collectionlog.CollectionLogPlugin;
import collectionlog.utils.ServerManagerPictures;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/** Loads the mobs that can be traded from card_trades.yml. */
class CardTrades {
    private static final String FILE_NAME = "card_trades.yml";

    private final CollectionLogPlugin plugin;
    private final TradeRewards rewards;
    private List<CardTrade> trades = List.of();

    CardTrades(CollectionLogPlugin plugin, TradeRewards rewards) {
        this.plugin = plugin;
        this.rewards = rewards;
    }

    /** In alphabetical order. */
    List<CardTrade> getAll() {
        return trades;
    }

    /** @return false if the file has a mistake that stops it loading. The trades from before are then kept */
    boolean load() {
        File file = new File(plugin.getDataFolder(), FILE_NAME);
        if (!file.exists()) {
            plugin.saveResource(FILE_NAME, false);
        }

        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not read " + FILE_NAME, e);
            return false;
        }

        List<CardTrade> loaded = read(config.getConfigurationSection("trades"));
        if (loaded.isEmpty()) {
            plugin.getLogger().severe(FILE_NAME + " has nothing that can be traded");
            return false;
        }
        trades = List.copyOf(loaded);
        plugin.getLogger().info("Card trader: " + trades.size() + " mobs can be traded");
        warnAboutPricesForUnknownMobs();
        return true;
    }

    private List<CardTrade> read(ConfigurationSection section) {
        List<CardTrade> loaded = new ArrayList<>();
        if (section == null) {
            return loaded;
        }
        Map<String, String> mobsByCard = new HashMap<>();
        for (String mob : section.getKeys(false)) {
            ConfigurationSection settings = section.getConfigurationSection(mob);
            if (settings == null) {
                warn("'" + mob + "' has no settings");
                continue;
            }
            List<String> cards = settings.isList("card") ? settings.getStringList("card") : List.of(settings.getString("card", ""));
            CardTrade trade = CardTrade.create(new CardTrade.Entry(mob, cards, settings.getString("rarity", ""),
                    settings.getString("head", ""), settings.getString("egg", ""), settings.getString("picture", "")),
                    rewards::exists, this::warn);
            if (trade == null) {
                continue;
            }
            for (TradingCard card : trade.cards()) {
                String other = mobsByCard.putIfAbsent(card.signature(), mob);
                if (other != null) {
                    warn(card.signature() + " is used for both " + other + " and " + mob);
                }
            }
            loaded.add(trade);
        }
        loaded.sort(Comparator.comparing(CardTrade::mob, String.CASE_INSENSITIVE_ORDER));
        return loaded;
    }

    private void warnAboutPricesForUnknownMobs() {
        ConfigurationSection prices = plugin.getConfig().getConfigurationSection(TradePrices.PATH + TradePrices.MOBS);
        if (prices == null) {
            return;
        }
        for (String mob : prices.getKeys(false)) {
            if (trades.stream().noneMatch(trade -> trade.mob().equals(mob))) {
                plugin.getLogger().warning("config.yml has a card trader price for '" + mob + "', which is not in " + FILE_NAME);
            }
        }
    }

    /** Warns about cards ServerManager doesn't have. Only works once ServerManager has started. */
    void checkCards() {
        if (!Bukkit.getPluginManager().isPluginEnabled(ServerManagerPictures.PLUGIN)) {
            return;
        }
        for (CardTrade trade : trades) {
            ItemStack card = CardPictures.createItem(trade.picture());
            if (card == null) {
                warn(trade.mob() + ": ServerManager has no card " + trade.picture()
                        + ". If its ID is different, add it as picture: \"mctcg:the_id\"");
            } else if (!CardPictures.isCardOf(trade, card)) {
                warn(trade.mob() + ": " + trade.picture() + " in ServerManager is not " + trade.mainCard().signature() + " but " + describe(card));
            }
        }
    }

    private static String describe(ItemStack card) {
        ItemMeta meta = card.getItemMeta();
        return ChatColor.stripColor(meta.getDisplayName()) + ":" + (meta.hasCustomModelData() ? meta.getCustomModelData() : "none");
    }

    private void warn(String problem) {
        plugin.getLogger().warning(FILE_NAME + ": " + problem);
    }
}
