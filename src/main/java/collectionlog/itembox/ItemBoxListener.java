package collectionlog.itembox;

import collectionlog.CollectionLogPlugin;
import collectionlog.itembox.PrizeTable.Prize;
import collectionlog.utils.CollectedItemTracker;
import collectionlog.utils.PendingUses;
import collectionlog.utils.ServerManagerItems;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.stream.Collectors;

/** Right-clicking a Random Item Box gives a random prize, a few times a day. */
public class ItemBoxListener implements Listener {
    private static final String ITEM_BOX = "guild_shop:item_box";
    private static final int DEFAULT_DAILY_LIMIT = 3;

    private final CollectionLogPlugin plugin;
    private final ItemBoxPrizes prizes;
    private final CollectedItemTracker itemTracker;
    private final PendingUses pendingUses = new PendingUses();

    public ItemBoxListener(CollectionLogPlugin plugin, ItemBoxPrizes prizes) {
        this.plugin = plugin;
        this.prizes = prizes;
        this.itemTracker = new CollectedItemTracker(plugin);
    }

    // Clicks in the air always arrive as cancelled, so ignoreCancelled would miss them
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!ServerManagerItems.isRightClickWith(event, ITEM_BOX)) {
            return;
        }
        event.setCancelled(true);

        Player player = event.getPlayer();
        int limit = plugin.getConfig().getInt("item_box.daily_limit", DEFAULT_DAILY_LIMIT);
        if (prizes.getTable() == null || limit <= 0) {
            player.sendMessage("§cRandom Item Boxes can't be opened right now.");
            return;
        }

        UUID playerId = player.getUniqueId();
        if (!pendingUses.tryStart(playerId, ServerManagerItems.count(player, ITEM_BOX))) {
            return;
        }
        plugin.getAsyncTaskManager().runAsync(() -> {
            try (Connection conn = plugin.getDatabaseManager().getConnection()) {
                return DailyLimitDAO.tryOpen(conn, plugin.getDatabaseManager().getDatabaseType(), playerId, limit,
                        System.currentTimeMillis());
            }
        }).whenComplete((result, error) -> plugin.getServer().getScheduler().runTask(plugin, () -> {
            pendingUses.finish(playerId);
            finishOpening(playerId, result, limit, error);
        }));
    }

    private void finishOpening(UUID playerId, DailyLimitDAO.Result result, int limit, Throwable error) {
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
        givePrize(player, prizes.getTable().pick(ThreadLocalRandom.current()), result.left());
    }

    private void givePrize(Player player, Prize prize, int boxesLeft) {
        ItemStack item = new ItemStack(Material.valueOf(prize.item()));
        item.setAmount(Math.min(prize.amount(), item.getMaxStackSize()));
        String prizeName = item.getAmount() + " " + formatName(prize.item());

        // The pickup check never sees items put straight into the inventory, so the credit is given here
        itemTracker.track(player, item);
        for (ItemStack leftOver : player.getInventory().addItem(item.clone()).values()) {
            // Only the player who opened the box gets the credit, even if someone else picks it up
            player.getWorld().dropItem(player.getLocation(), leftOver, plugin.getItemTrackingManager()::markPlayerDropped);
            player.sendMessage("§eYour inventory is full, so your prize was dropped at your feet.");
        }

        player.sendMessage("§aYou won §f" + prizeName + " §7(" + prize.tier().name() + ")§a! Boxes left today: §f" + boxesLeft);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
        if (prize.tier().announce()) {
            plugin.getServer().broadcastMessage("§6§l✦ §e" + player.getName() + " §6won §e" + prizeName
                    + " §6from a Random Item Box! §7(" + prize.tier().name() + ")");
        }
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

    /** For example "OAK_PLANKS" becomes "Oak Planks". */
    private static String formatName(String item) {
        return Arrays.stream(item.toLowerCase(Locale.ROOT).split("_"))
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));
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
