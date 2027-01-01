package collectionlog.itembox;

import collectionlog.CollectionLogPlugin;
import collectionlog.itembox.PrizeTable.Prize;
import collectionlog.utils.CollectedItemTracker;
import collectionlog.utils.InventoryRoom;
import collectionlog.utils.ServerManagerItems;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;

/**
 * Right-clicking a Random Item Box gives a random prize, a few times a day.
 *
 * <p>The box is taken and the prize is picked before the animation starts. Until it ends, the prize is
 * kept in {@link WaitingPrizes}, and {@link #giveWaitingPrize} is the only way out of there.</p>
 */
public class ItemBoxListener implements Listener {
    private static final String ITEM_BOX = "guild_shop:item_box";
    private static final int DEFAULT_DAILY_LIMIT = 3;
    private static final int SHUTDOWN_WAIT_SECONDS = 10;

    private enum Moment {
        /** The box was opened and shown to the end. */
        ANIMATION_ENDED,
        /** The box was opened without an animation, or it was cut short. */
        OPENED,
        /** The player died, left or crashed before getting it. */
        LATER,
        PLAYER_LEAVING,
        SERVER_STOPPING
    }

    private final CollectionLogPlugin plugin;
    private final ItemBoxPrizes prizes;
    private final CollectedItemTracker itemTracker;
    private final WaitingPrizes waitingPrizes;
    /** Players whose click is still being saved. */
    private final Set<UUID> saving = new HashSet<>();
    private final Map<UUID, OpeningAnimation> animations = new HashMap<>();
    /** Players who have seen the tip since they joined. */
    private final Set<UUID> tipShown = new HashSet<>();

    public ItemBoxListener(CollectionLogPlugin plugin, ItemBoxPrizes prizes) {
        this.plugin = plugin;
        this.prizes = prizes;
        this.itemTracker = new CollectedItemTracker(plugin);
        this.waitingPrizes = new WaitingPrizes(plugin);
        plugin.getServer().getOnlinePlayers().forEach(this::giveLater); // After a plugin reload
    }

    // Clicks in the air always arrive as cancelled, so ignoreCancelled would miss them
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!ServerManagerItems.isRightClickWith(event, ITEM_BOX)) {
            return;
        }
        event.setCancelled(true);

        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        if (saving.contains(playerId) || animations.containsKey(playerId)) {
            return; // One box at a time
        }
        if (waitingPrizes.get(player) != null) {
            giveWaitingPrize(player, Moment.LATER);
            return;
        }

        int limit = plugin.getConfig().getInt("item_box.daily_limit", DEFAULT_DAILY_LIMIT);
        if (prizes.getTable() == null || limit <= 0) {
            player.sendMessage("§cRandom Item Boxes can't be opened right now.");
            return;
        }

        boolean animate = !player.isSneaking() && plugin.getConfig().getBoolean("item_box.animation", true);
        saving.add(playerId);
        plugin.getAsyncTaskManager().runAsync(() -> {
            try (Connection conn = plugin.getDatabaseManager().getConnection()) {
                return DailyLimitDAO.tryOpen(conn, plugin.getDatabaseManager().getDatabaseType(), playerId, limit,
                        System.currentTimeMillis());
            }
        }).whenComplete((result, error) -> plugin.getServer().getScheduler().runTask(plugin, () -> {
            saving.remove(playerId);
            finishOpening(playerId, result, limit, animate, error);
        }));
    }

    private void finishOpening(UUID playerId, DailyLimitDAO.Result result, int limit, boolean animate,
                               Throwable error) {
        // Looked up again because the player may have left or rejoined since the click
        Player player = plugin.getServer().getPlayer(playerId);

        if (error != null) {
            tell(player, "§cSomething went wrong. Your box was not opened.");
            return;
        }
        if (!result.allowed()) {
            tell(player, "§cYou can only open " + limit + " Random Item Boxes a day. You can open more in §f"
                    + formatTime(result.millisToEnd()) + "§c.");
            return;
        }

        // The box is only taken now that it has been counted. If it's gone, don't count it
        if (player == null || !ServerManagerItems.takeOne(player, ITEM_BOX)) {
            undoOpen(playerId);
            tell(player, "§cYour box was no longer in your inventory, so it was not opened.");
            return;
        }
        open(player, prizes.getTable(), result.left(), animate);
    }

    private void open(Player player, PrizeTable table, int boxesLeft, boolean animate) {
        Prize prize = table.pick(ThreadLocalRandom.current());
        int maxAmount = new ItemStack(Material.valueOf(prize.item())).getMaxStackSize();
        WonPrize won = new WonPrize(prize.item(), Math.min(prize.amount(), maxAmount), prize.tier().name(),
                prize.tier().announce(), boxesLeft);
        waitingPrizes.set(player, won);

        UUID playerId = player.getUniqueId();
        OpeningAnimation animation = !animate || player.isDead() ? null
                : OpeningAnimation.start(plugin, player, won, table.getClimbTo(prize.tier()), playedToTheEnd -> {
                    animations.remove(playerId);
                    Player winner = plugin.getServer().getPlayer(playerId);
                    if (winner != null) {
                        giveWaitingPrize(winner, playedToTheEnd ? Moment.ANIMATION_ENDED : Moment.OPENED);
                    }
                });
        if (animation != null) {
            animations.put(playerId, animation);
        } else {
            giveWaitingPrize(player, Moment.OPENED);
        }
    }

    // ── Giving prizes ─────────────────────────────────────────────────────────

    /** Early, so that plugins which save inventories when a player leaves include the prize. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        stopAnimation(player.getUniqueId());
        giveWaitingPrize(player, Moment.PLAYER_LEAVING);
        tipShown.remove(player.getUniqueId());
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        giveLater(event.getPlayer());
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        giveLater(event.getPlayer());
    }

    /** Waits a tick, until the player has fully joined or respawned. */
    private void giveLater(Player player) {
        UUID playerId = player.getUniqueId();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Player winner = plugin.getServer().getPlayer(playerId);
            if (winner != null && !animations.containsKey(playerId)) {
                giveWaitingPrize(winner, Moment.LATER);
            }
        });
    }

    /** Gives everyone their prize and waits until the credit is saved. Call before the database is closed. */
    public void shutdown() {
        List<CompletableFuture<Void>> credits = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            try {
                stopAnimation(player.getUniqueId());
                credits.add(giveWaitingPrize(player, Moment.SERVER_STOPPING));
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to give an item box prize to " + player.getName(), e);
            }
        }
        try {
            CompletableFuture.allOf(credits.toArray(CompletableFuture[]::new)).get(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            plugin.getLogger().log(Level.SEVERE, "Some item box prizes may not count for the collection", e);
        }
    }

    private void stopAnimation(UUID playerId) {
        OpeningAnimation animation = animations.remove(playerId);
        if (animation != null) {
            animation.stop();
        }
    }

    /**
     * Gives the player their waiting prize, if they have one and can hold it. Otherwise it keeps waiting.
     *
     * @return done once the collection credit is saved
     */
    private CompletableFuture<Void> giveWaitingPrize(Player player, Moment moment) {
        WonPrize prize = waitingPrizes.get(player);
        if (prize == null || player.isDead()) {
            return CompletableFuture.completedFuture(null); // Dead players lose what they are given when they respawn
        }
        ItemStack item = new ItemStack(Material.valueOf(prize.item()), prize.amount());
        boolean leaving = moment == Moment.PLAYER_LEAVING || moment == Moment.SERVER_STOPPING;
        if (leaving && InventoryRoom.count(player, item) < item.getAmount()) {
            return CompletableFuture.completedFuture(null); // They wouldn't be there to pick it up
        }

        // Removed first, so it can only ever be given once
        waitingPrizes.remove(player);
        return givePrize(player, prize, item, moment);
    }

    private CompletableFuture<Void> givePrize(Player player, WonPrize prize, ItemStack item, Moment moment) {
        for (ItemStack leftOver : player.getInventory().addItem(item.clone()).values()) {
            // Only the player who opened the box gets the credit, even if someone else picks it up
            player.getWorld().dropItem(player.getLocation(), leftOver, plugin.getItemTrackingManager()::markPlayerDropped);
            player.sendMessage("§eYour inventory is full, so your prize was dropped at your feet.");
        }
        // The pickup check never sees items put straight into the inventory, so the credit is given here
        CompletableFuture<Void> credit = itemTracker.track(player, item, moment == Moment.SERVER_STOPPING);

        String description = "§f" + prize.describe() + " §7(" + prize.tierName() + ")";
        player.sendMessage(moment == Moment.LATER
                ? "§aYour Random Item Box prize: " + description
                : "§aYou won " + description + "§a! Boxes left today: §f" + prize.boxesLeft());
        if (moment == Moment.ANIMATION_ENDED && tipShown.add(player.getUniqueId())) {
            player.sendMessage("§7Tip: sneak while opening to skip the animation");
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
        if (prize.announce()) {
            plugin.getServer().broadcastMessage("§6§l✦ §e" + player.getName() + " §6won §e" + prize.describe()
                    + " §6from a Random Item Box! §7(" + prize.tierName() + ")");
        }
        return credit;
    }

    private void undoOpen(UUID playerId) {
        plugin.getAsyncTaskManager().runAsync(() -> {
            try (Connection conn = plugin.getDatabaseManager().getConnection()) {
                DailyLimitDAO.undoOpen(conn, playerId);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to give back an item box opening to " + playerId, e);
            }
        });
    }

    /** For example "23h 5m". Rounded up, so waiting that long is always enough. */
    static String formatTime(long millis) {
        long minutes = Math.max(1, TimeUnit.MILLISECONDS.toMinutes(millis + TimeUnit.MINUTES.toMillis(1) - 1));
        return minutes < 60 ? minutes + "m" : minutes / 60 + "h " + minutes % 60 + "m";
    }

    private void tell(Player player, String message) {
        if (player != null) {
            player.sendMessage(message);
        }
    }
}
