package collectionlog.listeners;

import org.bukkit.Material;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;

/** Stops players from turning a spawner into a Wither spawner, which would give infinite Withers. */
public class WitherEggSpawnerListener implements Listener {
    /** Late, so that no other plugin allows it again. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getMaterial() != Material.WITHER_SPAWN_EGG
                || !isSpawner(event.getClickedBlock().getType())
                || event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        event.getPlayer().sendMessage("§cWither spawn eggs can't be used on spawners, as that would give infinite Withers.");
    }

    private static boolean isSpawner(Material block) {
        return block == Material.SPAWNER || block == Material.TRIAL_SPAWNER;
    }
}
