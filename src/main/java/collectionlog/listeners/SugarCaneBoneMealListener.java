package collectionlog.listeners;

import collectionlog.CollectionLogPlugin;
import collectionlog.utils.GriefPreventionUtil;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Lets players use bone meal on sugar cane, as in Bedrock Edition: one bone meal grows it to full height.
 *
 * <p>Grown blocks are not recorded as player-placed, the same as sugar cane that grows naturally.</p>
 */
public class SugarCaneBoneMealListener implements Listener {
    /** The height sugar cane grows to on its own. */
    private static final int MAX_HEIGHT = 3;

    private final CollectionLogPlugin plugin;

    public SugarCaneBoneMealListener(CollectionLogPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Block clicked = event.getClickedBlock();
        ItemStack item = event.getItem();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || clicked == null || clicked.getType() != Material.SUGAR_CANE
                || item == null || item.getType() != Material.BONE_MEAL) {
            return;
        }

        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.ADVENTURE || !grow(player, clicked)) {
            return; // Nothing grew, so don't use up the bone meal
        }

        event.setCancelled(true);
        if (player.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }
        if (event.getHand() == EquipmentSlot.OFF_HAND) {
            player.swingOffHand();
        } else {
            player.swingMainHand();
        }
    }

    /** @return true if the sugar cane grew by at least one block */
    private boolean grow(Player player, Block clicked) {
        Block bottom = clicked;
        while (bottom.getRelative(BlockFace.DOWN).getType() == Material.SUGAR_CANE) {
            bottom = bottom.getRelative(BlockFace.DOWN);
        }

        boolean grew = false;
        for (int height = 1; height < MAX_HEIGHT; height++) {
            Block block = bottom.getRelative(BlockFace.UP, height);
            if (block.getType() == Material.SUGAR_CANE) {
                continue;
            }
            if (!block.getType().isAir()
                    || block.getY() >= block.getWorld().getMaxHeight()
                    || !GriefPreventionUtil.canBuild(player, block.getLocation(), Material.SUGAR_CANE)) {
                break;
            }

            // Let other plugins see or stop the growth, as they can when it happens naturally
            BlockState grown = block.getState();
            grown.setType(Material.SUGAR_CANE);
            BlockGrowEvent growEvent = new BlockGrowEvent(block, grown);
            plugin.getServer().getPluginManager().callEvent(growEvent);
            if (growEvent.isCancelled()) {
                break;
            }

            grown.update(true);
            block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,
                    block.getLocation().add(0.5, 0.5, 0.5), 10, 0.3, 0.3, 0.3);
            grew = true;
        }

        if (grew) {
            clicked.getWorld().playSound(clicked.getLocation(), Sound.ITEM_BONE_MEAL_USE, 1.0f, 1.0f);
        }
        return grew;
    }
}
