package collectionlog.cardtrader;

import collectionlog.CollectionLogPlugin;
import collectionlog.listeners.MobHeadDropListener;
import collectionlog.utils.CollectedItemTracker;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** The card trader: a vendor that swaps trading cards for the head or spawn egg of the mob on them. */
public class CardTrader {
    private final CollectionLogPlugin plugin;
    private final TradeRewards rewards;
    private final CardTrades trades;
    private final TradePrices prices;

    public CardTrader(CollectionLogPlugin plugin, MobHeadDropListener drops) {
        this.plugin = plugin;
        this.rewards = new TradeRewards(drops);
        this.trades = new CardTrades(plugin, rewards);
        this.prices = new TradePrices((path, fallback) -> plugin.getConfig().getInt(path, fallback));
        trades.load();
        plugin.getServer().getPluginManager().registerEvents(new CardTraderListener(plugin, this), plugin);
        // ServerManager may start after this plugin
        plugin.getServer().getScheduler().runTask(plugin, trades::checkCards);
    }

    /** @return false if card_trades.yml has a mistake that stops it loading. The trades from before are then kept */
    public boolean reload() {
        closeMenus(); // They still show the old trades and prices
        boolean loaded = trades.load();
        trades.checkCards();
        return loaded;
    }

    /** Without the plugin, nothing stops players taking the pictures out of an open menu. */
    public void shutdown() {
        closeMenus();
    }

    private void closeMenus() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof CardTraderMenu) {
                player.closeInventory();
            }
        }
    }

    List<CardTrade> getTrades() {
        return trades.getAll();
    }

    TradePrices getPrices() {
        return prices;
    }

    TradeRewards getRewards() {
        return rewards;
    }

    /** Takes the cards, gives the reward and counts it for the collection, or tells the player why not. */
    void trade(Player player, CardTrade trade, RewardType type) {
        int price = prices.get(trade, type);
        ItemStack reward = rewards.create(trade, type);
        Exchange exchange = Exchange.plan(player, trade, price, reward);
        if (exchange.getProblem() != null) {
            player.sendMessage("§c" + exchange.getProblem().getMessage() + ".");
            return;
        }
        exchange.carryOut();
        // The pickup check never sees an item that is put straight into the inventory
        new CollectedItemTracker(plugin).track(player, reward);
        player.sendMessage("§aYou got §e" + trade.mob() + " " + type.getDisplayName() + " §afor §e" + price + " "
                + trade.mainCard().name() + (price == 1 ? "" : "s") + "§a!");
    }
}
