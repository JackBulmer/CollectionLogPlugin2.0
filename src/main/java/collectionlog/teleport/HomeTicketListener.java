package collectionlog.teleport;

import collectionlog.CollectionLogPlugin;
import collectionlog.teleport.data.TeleportSettings;
import collectionlog.utils.PendingUses;
import collectionlog.utils.ServerManagerItems;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.OptionalInt;
import java.util.UUID;
import java.util.logging.Level;

/** Right-clicking a Home Ticket permanently raises the player's maximum number of homes by one. */
public class HomeTicketListener implements Listener {
    private final CollectionLogPlugin plugin;
    private final TeleportSettingsManager settingsManager;
    private final PendingUses pendingUses = new PendingUses();

    public HomeTicketListener(CollectionLogPlugin plugin, TeleportSettingsManager settingsManager) {
        this.plugin = plugin;
        this.settingsManager = settingsManager;
    }

    // Clicks in the air always arrive as cancelled, so ignoreCancelled would miss them
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND
                || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)
                || event.useItemInHand() == Event.Result.DENY
                || !ServerManagerItems.is(event.getItem(), ServerManagerItems.HOME_TICKET)) {
            return;
        }
        event.setCancelled(true);

        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        if (!pendingUses.tryStart(playerId, ServerManagerItems.count(player, ServerManagerItems.HOME_TICKET))) {
            return;
        }

        settingsManager.addMaxHome(playerId).whenComplete((newMax, error) ->
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    pendingUses.finish(playerId);
                    finishUse(playerId, newMax, error);
                }));
    }

    private void finishUse(UUID playerId, OptionalInt newMax, Throwable error) {
        // Looked up again because the player may have left or rejoined since the click
        Player player = plugin.getServer().getPlayer(playerId);

        if (error != null) {
            plugin.getLogger().log(Level.SEVERE, "Failed to use a home ticket for " + playerId, error);
            tell(player, "§cSomething went wrong. Your ticket was not used.");
            return;
        }
        if (newMax.isEmpty()) {
            tell(player, "§cYou already have the maximum of " + TeleportSettings.MAX_HOMES_LIMIT
                    + " homes. Your ticket was not used.");
            return;
        }

        // The ticket is only taken now that the home is saved. If it's gone, take the home back
        if (player == null || !ServerManagerItems.takeOne(player, ServerManagerItems.HOME_TICKET)) {
            settingsManager.removeMaxHome(playerId);
            tell(player, "§cYour ticket was no longer in your inventory, so it was not used.");
            return;
        }

        tell(player, "§aHome ticket used! You can now have §f" + newMax.getAsInt() + "§a homes.");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
    }

    private void tell(Player player, String message) {
        if (player != null) {
            player.sendMessage(message);
        }
    }
}
