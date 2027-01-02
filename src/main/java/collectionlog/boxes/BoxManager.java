package collectionlog.boxes;

import collectionlog.CollectionLogPlugin;
import collectionlog.anticheat.ItemTrackingManager;
import collectionlog.boxes.BoxDAO.StoredBox;
import collectionlog.boxes.BoxDAO.StoredType;
import collectionlog.collections.SpecialCollectionLoader;
import collectionlog.database.DatabaseType;
import collectionlog.utils.ItemCodec;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Moves items between players and their boxes without losing or duplicating any.
 *
 * <p>Database work runs one job at a time on its own thread, so changes and their results always
 * happen in the order the player made them. Everything else here must be called on the main thread.</p>
 */
public class BoxManager {
    private static final int SHUTDOWN_WAIT_SECONDS = 30;
    private static final int THROWN_ITEM_PICKUP_DELAY_TICKS = 40;
    private static final double THROW_SPEED = 0.3;

    @FunctionalInterface
    private interface DatabaseWork<T> {
        T run(Connection conn) throws SQLException;
    }

    private final CollectionLogPlugin plugin;
    private final ItemTrackingManager itemTrackingManager;
    private final Map<AutoStore, Set<UUID>> autoStoring = new EnumMap<>(AutoStore.class);
    private final Queue<Runnable> results = new ConcurrentLinkedQueue<>();
    private final ExecutorService databaseThread = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "CollectionLog-Boxes");
        thread.setDaemon(true);
        return thread;
    });
    private boolean shuttingDown;

    public BoxManager(CollectionLogPlugin plugin) {
        this.plugin = plugin;
        this.itemTrackingManager = plugin.getItemTrackingManager();
        for (AutoStore autoStore : AutoStore.values()) {
            autoStoring.put(autoStore, new HashSet<>());
        }
    }

    // ── Unlocking and automatic storing ───────────────────────────────────────

    /** @param onDone told whether it was newly unlocked: false means the player already had it */
    public void unlock(UUID playerId, BoxType box, Consumer<Boolean> onDone, Consumer<Exception> onError) {
        run(conn -> BoxDAO.unlock(conn, getDatabaseType(), playerId, box), onDone, onError);
    }

    /** Undoes {@link #unlock}. */
    public void lock(UUID playerId, BoxType box) {
        run(conn -> BoxDAO.lock(conn, playerId, box), done -> { }, error -> logError("lock the " + box.getDisplayName() + " of " + playerId, error));
    }

    public void addByAdmin(CommandSender admin, UUID playerId, String playerName, BoxType box) {
        unlock(playerId, box, unlocked -> {
            if (!unlocked) {
                admin.sendMessage("§e" + playerName + " already has the " + box.getDisplayName() + ".");
                return;
            }
            BoxMenu menu = getOpenMenu(playerId, box);
            if (menu != null) {
                menu.setUnlocked(true);
                menu.draw();
            }
            admin.sendMessage("§aGave the " + box.getDisplayName() + " to " + playerName + ".");
            tell(playerId, "§aYou were given the " + box.getDisplayName() + "! Open it with §f/" + box.getCommand() + "§a.");
        }, error -> {
            logError("give the " + box.getDisplayName() + " to " + playerName, error);
            admin.sendMessage("§cSomething went wrong. " + playerName + " was not given the " + box.getDisplayName() + ".");
        });
    }

    /** The items stay saved: the player can take them out, but not store any more. */
    public void removeByAdmin(CommandSender admin, UUID playerId, String playerName, BoxType box) {
        run(conn -> BoxDAO.lock(conn, playerId, box), result -> {
            String itemsLeft = String.format(Locale.UK, "%,d", result.itemsLeft());
            if (!result.removed()) {
                admin.sendMessage("§e" + playerName + " doesn't have the " + box.getDisplayName() + "."
                        + (result.itemsLeft() > 0 ? " They still have " + itemsLeft + " items to take out." : ""));
                return;
            }

            AutoStore.of(box).forEach(autoStore -> setAutoStoring(playerId, autoStore, false));
            BoxMenu menu = getOpenMenu(playerId, box);
            if (menu != null) {
                menu.setUnlocked(false);
                menu.draw();
                closeIfFinished(playerId, menu);
            }

            admin.sendMessage("§aRemoved the " + box.getDisplayName() + " from " + playerName + "."
                    + (result.itemsLeft() > 0 ? " They can still take out the " + itemsLeft + " items in it ("
                    + result.typesLeft() + (result.typesLeft() == 1 ? " type)." : " types).") : ""));
            tell(playerId, "§eYour " + box.getDisplayName() + " was removed."
                    + (result.itemsLeft() > 0 ? " You can still take your items out with §f/" + box.getCommand() + "§e." : ""));
        }, error -> {
            logError("remove the " + box.getDisplayName() + " from " + playerName, error);
            admin.sendMessage("§cSomething went wrong. " + playerName + " still has the " + box.getDisplayName() + ".");
        });
    }

    void toggleAutoStore(Player player, AutoStore autoStore) {
        UUID playerId = player.getUniqueId();
        run(conn -> BoxDAO.toggleAutoStore(conn, playerId, autoStore), nowOn -> {
            Player target = plugin.getServer().getPlayer(playerId);
            if (target == null) {
                return;
            }
            if (nowOn.isEmpty()) {
                sendLocked(target, autoStore.getBox());
                return;
            }
            setAutoStoring(playerId, autoStore, nowOn.get());
            BoxMenu menu = getOpenMenu(playerId, autoStore.getBox());
            if (menu != null) {
                menu.draw(); // The switch in the menu shows the change
                return;
            }
            target.sendMessage((nowOn.get() ? "§aAutomatic storing is on. " : "§eAutomatic storing is off. ")
                    + autoStore.describeForChat(nowOn.get()));
        }, error -> {
            logError("switch automatic storing for " + playerId, error);
            tell(playerId, "§cSomething went wrong. Please try again.");
        });
    }

    boolean isAutoStoring(UUID playerId, AutoStore autoStore) {
        return autoStoring.get(autoStore).contains(playerId);
    }

    /** Call when a player joins. */
    public void loadPlayer(UUID playerId) {
        run(conn -> BoxDAO.loadAutoStoring(conn, playerId), switches -> {
            if (plugin.getServer().getPlayer(playerId) != null) {
                switches.forEach(autoStore -> setAutoStoring(playerId, autoStore, true));
            }
        }, error -> logError("load the boxes of " + playerId, error));
    }

    /** Call when a player leaves. */
    public void unloadPlayer(UUID playerId) {
        autoStoring.values().forEach(players -> players.remove(playerId));
    }

    private void setAutoStoring(UUID playerId, AutoStore autoStore, boolean on) {
        if (on) {
            autoStoring.get(autoStore).add(playerId);
        } else {
            autoStoring.get(autoStore).remove(playerId);
        }
    }

    // ── Opening ───────────────────────────────────────────────────────────────

    public void open(Player player, BoxType box) {
        UUID playerId = player.getUniqueId();
        run(conn -> BoxDAO.load(conn, playerId, box), stored -> {
            Player target = plugin.getServer().getPlayer(playerId);
            if (target == null || shuttingDown) {
                return;
            }
            if (stored.isEmpty()) {
                sendLocked(target, box);
                return;
            }
            target.openInventory(createMenu(playerId, box, stored.get()).getInventory());
        }, error -> {
            logError("open the " + box.getDisplayName() + " of " + playerId, error);
            tell(playerId, "§cYour " + box.getDisplayName() + " could not be opened. Please try again.");
        });
    }

    private BoxMenu createMenu(UUID playerId, BoxType box, StoredBox stored) {
        SpecialCollectionLoader collections = plugin.getSpecialCollectionLoader();
        BoxMenu menu = new BoxMenu(box, collections.getSpecialCollection(box.getCollectionId()), collections::getRarity,
                stored.unlocked(), autoStore -> isAutoStoring(playerId, autoStore));
        for (StoredType type : stored.types()) {
            menu.setStored(type.signature(), type.amount(), readItem(playerId, type));
        }
        menu.draw();
        return menu;
    }

    /** @return the saved copy of the item, or null if it can't be read */
    private ItemStack readItem(UUID playerId, StoredType type) {
        try {
            return ItemCodec.fromText(type.itemData());
        } catch (IOException e) {
            logError("read the saved " + type.signature() + " of " + playerId, e);
            return null;
        }
    }

    private void updateOpenMenu(UUID playerId, BoxType box, String signature, long amount, ItemStack item) {
        BoxMenu menu = getOpenMenu(playerId, box);
        if (menu != null) {
            menu.setStored(signature, amount, item);
            menu.draw();
        }
    }

    /** @return the player's open menu for this box, or null if they don't have it open */
    private BoxMenu getOpenMenu(UUID playerId, BoxType box) {
        Player player = plugin.getServer().getPlayer(playerId);
        return player != null
                && player.getOpenInventory().getTopInventory().getHolder() instanceof BoxMenu menu
                && menu.getBox() == box ? menu : null;
    }

    /** Closes a removed box once the last item has been taken out. */
    private void closeIfFinished(UUID playerId, BoxMenu menu) {
        Player player = plugin.getServer().getPlayer(playerId);
        if (player != null && !menu.isUnlocked() && menu.isEmpty()) {
            player.closeInventory();
            player.sendMessage("§eYour " + menu.getBox().getDisplayName() + " is empty, so it is now locked.");
        }
    }

    // ── Storing and taking ────────────────────────────────────────────────────

    /**
     * Stores items. When this returns true the caller must remove them from wherever they were.
     * If saving then fails, they are given back to the player.
     */
    public boolean store(Player player, BoxType box, String signature, ItemStack copy, int amount) {
        String itemData;
        try {
            itemData = ItemCodec.toText(copy);
        } catch (IOException | RuntimeException e) {
            logError("save a " + signature + " for " + player.getName(), e);
            player.sendMessage("§cThat item could not be stored.");
            return false;
        }
        store(player.getUniqueId(), player.getLocation(), box, signature, copy, itemData, amount);
        return true;
    }

    private void store(UUID playerId, Location location, BoxType box, String signature,
                       ItemStack copy, String itemData, int amount) {
        run(conn -> BoxDAO.add(conn, getDatabaseType(), playerId, box, signature, itemData, amount), total ->
                // These were the first ones, so their copy was saved. Otherwise the older copy was kept
                updateOpenMenu(playerId, box, signature, total, total == amount ? copy : null), error -> {
            logError("store " + amount + " " + signature + " for " + playerId, error);
            tell(playerId, "§cYour " + box.getDisplayName() + " could not be saved, so you were given the items back.");
            giveBack(playerId, location, withAmount(copy, amount));
        });
    }

    /** Takes items out and puts them in the player's inventory. */
    public void take(Player player, BoxType box, String signature, ItemStack copy, int amount) {
        takeOut(player, box, signature, copy, amount, (target, items) -> {
            // The inventory may have filled up since the click: anything left goes back in the box
            int leftOver = target.getInventory().addItem(items).values().stream().mapToInt(ItemStack::getAmount).sum();
            if (leftOver > 0) {
                putBack(target.getUniqueId(), target.getLocation(), box, signature, copy, leftOver);
            }
            return leftOver == 0;
        });
    }

    /** Takes items out and throws them on the ground. Like anything a player drops, they give no credit. */
    public void throwOut(Player player, BoxType box, String signature, ItemStack copy, int amount) {
        takeOut(player, box, signature, copy, amount, (target, items) -> {
            Location eyes = target.getEyeLocation();
            target.getWorld().dropItem(eyes.clone().subtract(0, 0.3, 0), items, drop -> {
                itemTrackingManager.markPlayerDropped(drop);
                drop.setThrower(target.getUniqueId());
                drop.setPickupDelay(THROWN_ITEM_PICKUP_DELAY_TICKS);
                drop.setVelocity(eyes.getDirection().multiply(THROW_SPEED));
            });
            return true;
        });
    }

    /** @param handOver gives the items to the player, and returns false if any went back in the box */
    private void takeOut(Player player, BoxType box, String signature, ItemStack copy, int amount,
                         BiPredicate<Player, ItemStack> handOver) {
        UUID playerId = player.getUniqueId();
        Location location = player.getLocation();
        run(conn -> BoxDAO.take(conn, playerId, box, signature, amount), result -> {
            updateOpenMenu(playerId, box, signature, result.left(), null);
            if (result.taken() == 0) {
                return;
            }
            Player target = getPlayerWhoCanHoldItems(playerId);
            if (target == null) {
                putBack(playerId, location, box, signature, copy, result.taken());
                return;
            }
            boolean allHandedOver = handOver.test(target, withAmount(copy, result.taken()));
            BoxMenu menu = getOpenMenu(playerId, box);
            if (allHandedOver && menu != null) {
                closeIfFinished(playerId, menu);
            }
        }, error -> {
            logError("take " + amount + " " + signature + " for " + playerId, error);
            tell(playerId, "§cThat could not be taken out. It is still in your " + box.getDisplayName() + ".");
        });
    }

    /** Puts items back. If that fails, the player gets them, or they are left at the location. */
    public void putBack(UUID playerId, Location location, BoxType box, String signature, ItemStack copy, int amount) {
        try {
            store(playerId, location, box, signature, copy, ItemCodec.toText(copy), amount);
        } catch (IOException e) {
            logError("put back " + amount + " " + signature + " for " + playerId, e);
            giveBack(playerId, location, withAmount(copy, amount));
        }
    }

    /** Gives items to the player, or leaves them on the ground if they have no room or have left. */
    private void giveBack(UUID playerId, Location location, ItemStack items) {
        Player player = getPlayerWhoCanHoldItems(playerId);
        if (player == null) {
            drop(location, items);
        } else {
            player.getInventory().addItem(items).values().forEach(leftOver -> drop(player.getLocation(), leftOver));
        }
    }

    // Marked as dropped by a player, so they aren't automatically stored again while saving is failing
    private void drop(Location location, ItemStack items) {
        location.getWorld().dropItem(location, items, itemTrackingManager::markPlayerDropped);
    }

    /** Looked up again each time: items given to a player who has left or died would be lost. */
    private Player getPlayerWhoCanHoldItems(UUID playerId) {
        Player player = plugin.getServer().getPlayer(playerId);
        return player == null || player.isDead() ? null : player;
    }

    private static ItemStack withAmount(ItemStack copy, int amount) {
        ItemStack items = copy.clone();
        items.setAmount(amount);
        return items;
    }

    // ── For the card trader, and for other plugins through BoxAccess ──────────

    /** @param item a copy of the item */
    public record StoredItem(long amount, ItemStack item) {
    }

    /** What a player has in a box. Anything that can't be read is left out. */
    public CompletableFuture<Map<String, StoredItem>> getContents(UUID playerId, BoxType box) {
        CompletableFuture<Map<String, StoredItem>> answer = new CompletableFuture<>();
        run(conn -> BoxDAO.load(conn, playerId, box), stored -> {
            Map<String, StoredItem> contents = new HashMap<>();
            stored.ifPresent(found -> found.types().forEach(type -> {
                ItemStack item = readItem(playerId, type);
                if (item != null) {
                    contents.put(type.signature(), new StoredItem(type.amount(), item));
                }
            }));
            answer.complete(contents);
        }, answer::completeExceptionally);
        return answer;
    }

    CompletableFuture<Map<String, Long>> getAmounts(UUID playerId, BoxType box) {
        CompletableFuture<Map<String, Long>> answer = new CompletableFuture<>();
        run(conn -> BoxDAO.load(conn, playerId, box), stored -> {
            Map<String, Long> amounts = new HashMap<>();
            stored.ifPresent(found -> found.types().forEach(type -> amounts.put(type.signature(), type.amount())));
            answer.complete(amounts);
        }, answer::completeExceptionally);
        return answer;
    }

    /** @return how many were really taken. They are out of the box then, so use them or put them back */
    public CompletableFuture<Integer> take(UUID playerId, BoxType box, String signature, int amount) {
        CompletableFuture<Integer> answer = new CompletableFuture<>();
        run(conn -> BoxDAO.take(conn, playerId, box, signature, amount), result -> {
            updateOpenMenu(playerId, box, signature, result.left(), null);
            answer.complete(result.taken());
        }, answer::completeExceptionally);
        return answer;
    }

    CompletableFuture<Void> putBack(UUID playerId, BoxType box, String signature, int amount) {
        CompletableFuture<Void> answer = new CompletableFuture<>();
        run(conn -> BoxDAO.putBack(conn, playerId, box, signature, amount), type -> {
            updateOpenMenu(playerId, box, signature, type.amount(), readItem(playerId, type));
            answer.complete(null);
        }, error -> {
            logError("put back " + amount + " " + signature + " for " + playerId, error);
            answer.completeExceptionally(error);
        });
        return answer;
    }

    // ── Database thread ───────────────────────────────────────────────────────

    /** Does the work on the database thread, then calls onDone or onError on the main thread. */
    private <T> void run(DatabaseWork<T> work, Consumer<T> onDone, Consumer<Exception> onError) {
        Runnable job = () -> results.add(doWork(work, onDone, onError));
        if (shuttingDown) {
            job.run(); // shutdown() is waiting for the result
            return;
        }
        databaseThread.execute(() -> {
            job.run();
            try {
                plugin.getServer().getScheduler().runTask(plugin, this::handleResults);
            } catch (IllegalPluginAccessException e) {
                // The plugin is being disabled: shutdown() handles the result
            }
        });
    }

    private <T> Runnable doWork(DatabaseWork<T> work, Consumer<T> onDone, Consumer<Exception> onError) {
        T result = null;
        boolean finished = false;
        try (Connection conn = plugin.getDatabaseManager().getConnection()) {
            result = work.run(conn);
            finished = true;
        } catch (Exception e) {
            // An error from closing the connection doesn't undo work that has finished
            if (!finished) {
                return () -> onError.accept(e);
            }
        }
        T finalResult = result;
        return () -> onDone.accept(finalResult);
    }

    private void handleResults() {
        Runnable result;
        while ((result = results.poll()) != null) {
            try {
                result.run();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to finish a box change", e);
            }
        }
    }

    /** Finishes every change that was started. Call before the database is closed. */
    public void shutdown() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof BoxMenu) {
                player.closeInventory(); // Without the plugin, nothing stops the icons being taken
            }
        }
        shuttingDown = true;
        databaseThread.shutdown();
        try {
            if (!databaseThread.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
                plugin.getLogger().severe("Some box changes were not saved in time");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        handleResults();
    }

    private DatabaseType getDatabaseType() {
        return plugin.getDatabaseManager().getDatabaseType();
    }

    // ── Messages ──────────────────────────────────────────────────────────────

    private void sendLocked(Player player, BoxType box) {
        player.sendMessage("§cYou haven't unlocked the " + box.getDisplayName()
                + ". Right-click its ticket from the guild shop to unlock it.");
    }

    private void tell(UUID playerId, String message) {
        Player player = plugin.getServer().getPlayer(playerId);
        if (player != null) {
            player.sendMessage(message);
        }
    }

    private void logError(String action, Exception error) {
        plugin.getLogger().log(Level.SEVERE, "Failed to " + action, error);
    }
}
