package collectionlog.cardtrader;

import collectionlog.CollectionLogPlugin;
import collectionlog.boxes.BoxManager;
import collectionlog.boxes.BoxManager.StoredItem;
import collectionlog.boxes.BoxType;
import collectionlog.utils.CollectedItemTracker;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Carries out trades with the cards a player carries and the ones in their TCG Binder.
 *
 * <p>The Binder has its own thread, so its answers come later, on the main thread. Its cards are taken first.
 * Then everything else is checked again, and if anything is wrong they are put back.</p>
 */
class CardTrading {
    private static final BoxType BINDER = BoxType.TCG;

    /** @param price how many cards it costs */
    private record Order(Player player, Location location, CardTrade trade, RewardType type, int price) {
    }

    private record Taken(String key, ItemStack copy, int amount) {
    }

    private final CollectionLogPlugin plugin;
    private final TradePrices prices;
    private final TradeRewards rewards;
    /** Players whose Binder is being read or changed. Their clicks are ignored until that is done. */
    private final Set<UUID> busy = new HashSet<>();

    CardTrading(CollectionLogPlugin plugin, TradePrices prices, TradeRewards rewards) {
        this.plugin = plugin;
        this.prices = prices;
        this.rewards = rewards;
    }

    boolean isBusy(Player player) {
        return busy.contains(player.getUniqueId());
    }

    /** Opens the menu once the Binder has been read. */
    void openMenu(CardTrader trader, Player player) {
        if (busy.add(player.getUniqueId())) {
            showBinder(player, binder -> new CardTraderMenu(trader, player, binder).open());
        }
    }

    /**
     * Takes the cards, gives the reward and counts it for the collection, or tells the player why not.
     * Draws the menu again afterwards.
     */
    void trade(CardTraderMenu menu, Player player, CardTrade trade, RewardType type) {
        Order order = new Order(player, player.getLocation(), trade, type, prices.get(trade, type));
        if (countCarried(order) >= order.price()) {
            // The Binder isn't needed
            Exchange exchange = plan(order, order.price());
            if (exchange.getProblem() == null) {
                carryOut(order, exchange);
            } else {
                tell(player, "§c" + exchange.getProblem().getMessage() + ".");
            }
            menu.open();
            return;
        }
        if (!busy.add(player.getUniqueId())) {
            return;
        }
        Runnable whenDone = () -> showBinder(player, menu::refresh);
        boxes().getContents(player.getUniqueId(), BINDER).whenComplete((contents, error) -> {
            if (error != null) {
                tell(player, "§cYour Binder could not be read. Please try again.");
                whenDone.run();
            } else {
                try {
                    tradeWithBinder(order, contents, whenDone);
                } catch (RuntimeException e) {
                    logError("start a card trade of " + player.getName(), e);
                    whenDone.run();
                }
            }
        });
    }

    private void tradeWithBinder(Order order, Map<String, StoredItem> contents, Runnable whenDone) {
        Player player = order.player();
        BinderCards binder = toCards(contents);
        int carried = Math.min(order.price(), countCarried(order));
        int missing = order.price() - carried;

        Exchange.Problem problem = !isStillHere(player) || binder.count(order.trade()) < missing
                ? Exchange.Problem.NOT_ENOUGH_CARDS
                : plan(order, carried).getProblem();
        if (problem != null) {
            tell(player, "§c" + problem.getMessage() + ".");
            whenDone.run();
            return;
        }

        List<Taken> taken = new ArrayList<>();
        List<CompletableFuture<?>> answers = new ArrayList<>();
        for (BinderCards.Take take : binder.choose(order.trade(), missing)) {
            answers.add(boxes().take(player.getUniqueId(), BINDER, take.key(), take.amount()).handle((amount, error) -> {
                if (error != null) {
                    logError("take cards from the Binder of " + player.getName(), error);
                } else if (amount > 0) {
                    taken.add(new Taken(take.key(), contents.get(take.key()).item(), amount));
                }
                return null;
            }));
        }
        CompletableFuture.allOf(answers.toArray(CompletableFuture[]::new)).thenRun(() -> {
            try {
                finish(order, carried, taken);
            } catch (RuntimeException e) {
                logError("finish a card trade of " + player.getName(), e);
            } finally {
                whenDone.run();
            }
        });
    }

    /** The Binder's cards are out of it now: give the reward for them, or put them back. */
    private void finish(Order order, int carried, List<Taken> taken) {
        Player player = order.player();
        Exchange exchange = null;
        // The player may have left, or used their cards or last free slot, while the Binder was busy
        if (isStillHere(player) && carried + taken.stream().mapToInt(Taken::amount).sum() == order.price()) {
            try {
                exchange = plan(order, carried);
            } catch (RuntimeException e) {
                logError("check a card trade of " + player.getName(), e); // The cards are put back below
            }
            if (exchange != null && exchange.getProblem() == null) {
                carryOut(order, exchange);
                return;
            }
        }
        for (Taken cards : taken) {
            boxes().putBack(player.getUniqueId(), order.location(), BINDER, cards.key(), cards.copy(), cards.amount());
        }
        tell(player, (exchange != null ? "§c" + exchange.getProblem().getMessage() + "." : "§cThe trade did not work.")
                + (taken.isEmpty() ? "" : " Your cards were put back in your Binder."));
    }

    /** @param carried how many of the cards come out of the inventory */
    private Exchange plan(Order order, int carried) {
        return Exchange.plan(order.player(), order.trade(), carried, rewards.create(order.trade(), order.type()));
    }

    private void carryOut(Order order, Exchange exchange) {
        exchange.carryOut();
        CardTrade trade = order.trade();
        tell(order.player(), "§aYou got §e" + trade.mob() + " " + order.type().getDisplayName() + " §afor §e" + order.price()
                + " " + trade.mainCard().name() + (order.price() == 1 ? "" : "s") + "§a!");
        // The pickup check never sees an item that is put straight into the inventory.
        // Messages and milestones only work while the plugin is running
        new CollectedItemTracker(plugin).track(order.player(), rewards.create(trade, order.type()), !plugin.isEnabled());
    }

    private static int countCarried(Order order) {
        return new CardStock(order.player(), BinderCards.NONE).countCarried(order.trade());
    }

    /** False if the player has left, also if they have joined again since: that is a new Player. */
    private boolean isStillHere(Player player) {
        return plugin.getServer().getPlayer(player.getUniqueId()) == player && !player.isDead();
    }

    /** Reads the Binder and shows it, and then lets the player click again. */
    private void showBinder(Player player, Consumer<BinderCards> show) {
        boxes().getContents(player.getUniqueId(), BINDER).whenComplete((contents, error) -> {
            busy.remove(player.getUniqueId());
            if (!isStillHere(player) || !plugin.isEnabled()) {
                return;
            }
            if (error != null) {
                tell(player, "§cYour Binder could not be read, so only the cards you carry are shown.");
            }
            try {
                show.accept(error != null ? BinderCards.NONE : toCards(contents));
            } catch (RuntimeException e) {
                logError("show the card trader to " + player.getName(), e);
            }
        });
    }

    private static BinderCards toCards(Map<String, StoredItem> contents) {
        Map<String, Long> amounts = new HashMap<>();
        contents.forEach((key, stored) -> amounts.put(key, stored.amount()));
        return new BinderCards(amounts);
    }

    private BoxManager boxes() {
        return plugin.getBoxManager();
    }

    private void logError(String action, Throwable error) {
        plugin.getLogger().log(Level.SEVERE, "Failed to " + action, error);
    }

    private static void tell(Player player, String message) {
        player.sendMessage(message);
    }
}
