package collectionlog.boxes;

import collectionlog.CollectionLogPlugin;
import collectionlog.utils.PendingUses;
import collectionlog.utils.ServerManagerItems;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/** Right-clicking an Egg Box or Head Box Ticket unlocks that box for the player. */
class BoxTicketListener implements Listener {
    private final CollectionLogPlugin plugin;
    private final BoxManager boxManager;
    private final Map<BoxType, PendingUses> pendingUses = new EnumMap<>(BoxType.class);

    BoxTicketListener(CollectionLogPlugin plugin, BoxManager boxManager) {
        this.plugin = plugin;
        this.boxManager = boxManager;
        for (BoxType box : BoxType.values()) {
            pendingUses.put(box, new PendingUses());
        }
    }

    // Clicks in the air always arrive as cancelled, so ignoreCancelled would miss them
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        for (BoxType box : BoxType.values()) {
            if (ServerManagerItems.isRightClickWith(event, box.getTicketId())) {
                event.setCancelled(true);
                use(event.getPlayer(), box);
                return;
            }
        }
    }

    private void use(Player player, BoxType box) {
        UUID playerId = player.getUniqueId();
        PendingUses pending = pendingUses.get(box);
        if (!pending.tryStart(playerId, ServerManagerItems.count(player, box.getTicketId()))) {
            return;
        }
        boxManager.unlock(playerId, box, unlocked -> {
            pending.finish(playerId);
            finishUse(playerId, box, unlocked);
        }, error -> {
            pending.finish(playerId);
            plugin.getLogger().log(Level.SEVERE, "Failed to unlock the " + box.getDisplayName() + " for " + playerId, error);
            tell(plugin.getServer().getPlayer(playerId), "§cSomething went wrong. Your ticket was not used.");
        });
    }

    private void finishUse(UUID playerId, BoxType box, boolean unlocked) {
        // Looked up again because the player may have left or rejoined since the click
        Player player = plugin.getServer().getPlayer(playerId);
        if (!unlocked) {
            tell(player, "§cYou have already unlocked the " + box.getDisplayName() + ". Open it with §f/"
                    + box.getCommand() + "§c. Your ticket was not used.");
            return;
        }

        // The ticket is only taken now that the box is saved as unlocked. If it's gone, lock it again
        if (player == null || !ServerManagerItems.takeOne(player, box.getTicketId())) {
            boxManager.lock(playerId, box);
            tell(player, "§cYour ticket was no longer in your inventory, so it was not used.");
            return;
        }

        tell(player, "§a" + box.getDisplayName() + " unlocked! Open it with §f/" + box.getCommand()
                + "§a, or use §f/" + box.getCommand() + " auto§a to store " + box.getContents() + " automatically.");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
    }

    private void tell(Player player, String message) {
        if (player != null) {
            player.sendMessage(message);
        }
    }
}
