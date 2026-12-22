package collectionlog.listeners;

import collectionlog.CollectionLogPlugin;
import collectionlog.managers.StrafeManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Allows players to strafe by right-clicking with a sword.
 * Boosts player based on movement direction with an upward burst.
 */
public class StrafeListener implements Listener {
    private static final double MIN_HORIZONTAL_MOVEMENT = 0.001;
    private static final long MOVEMENT_CACHE_DURATION_MS = 500;

    private final CollectionLogPlugin plugin;
    private final StrafeManager strafeManager;
    private final Map<UUID, Long> airborneTime = new HashMap<>();
    private final Map<UUID, Vector> playerMovementDirection = new HashMap<>();
    private final Map<UUID, Long> lastMovementUpdate = new HashMap<>();
    private final Map<UUID, Long> lastOtherUse = new HashMap<>();

    // Interactable blocks that prevent strafing
    private static final Set<Material> INTERACTABLE_BLOCKS = Set.of(
            Material.CRAFTING_TABLE, Material.CHEST, Material.ENDER_CHEST, Material.TRAPPED_CHEST,
            Material.FURNACE, Material.BLAST_FURNACE, Material.SMOKER,
            Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL,
            Material.ENCHANTING_TABLE, Material.BREWING_STAND, Material.SMITHING_TABLE,
            Material.STONECUTTER, Material.LOOM, Material.CARTOGRAPHY_TABLE, Material.GRINDSTONE,
            Material.BARREL, Material.SHULKER_BOX, Material.HOPPER, Material.DROPPER, Material.DISPENSER,
            Material.LECTERN, Material.BEACON, Material.RESPAWN_ANCHOR,
            Material.CRAFTER, Material.BELL, Material.JUKEBOX, Material.NOTE_BLOCK,
            Material.CHISELED_BOOKSHELF, Material.DECORATED_POT, Material.CAKE, Material.LEVER,
            // Redstone
            Material.REPEATER, Material.COMPARATOR, Material.DAYLIGHT_DETECTOR
    );

    /**
     * Name suffixes of interactable block families. Matching by suffix covers every wood type,
     * copper stage and dye colour, so new variants don't have to be listed one by one.
     */
    private static final List<String> INTERACTABLE_SUFFIXES = List.of(
            "_DOOR", "_TRAPDOOR", "_FENCE_GATE", "_BUTTON", "_BED", "_SIGN",
            "_SHULKER_BOX", "_CHEST", "_SHELF"
    );

    /** Off-hand items that do something when right-clicked, regardless of what is being looked at. */
    private static final Set<Material> USABLE_OFF_HAND_ITEMS = Set.of(
            Material.SHIELD, Material.BOW, Material.CROSSBOW, Material.TRIDENT, Material.FISHING_ROD,
            Material.ENDER_PEARL, Material.ENDER_EYE, Material.SNOWBALL, Material.WIND_CHARGE,
            Material.EGG, Material.BLUE_EGG, Material.BROWN_EGG, Material.EXPERIENCE_BOTTLE,
            Material.FIREWORK_ROCKET, Material.GOAT_HORN, Material.SPYGLASS, Material.MAP,
            Material.WRITABLE_BOOK, Material.WRITTEN_BOOK,
            Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION,
            // Always consumable, even with a full hunger bar
            Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE, Material.CHORUS_FRUIT,
            Material.SUSPICIOUS_STEW, Material.HONEY_BOTTLE
    );

    /** Non-block off-hand items that are used on the clicked block. */
    private static final Set<Material> BLOCK_USE_OFF_HAND_ITEMS = Set.of(
            Material.BONE_MEAL, Material.FLINT_AND_STEEL, Material.FIRE_CHARGE, Material.REDSTONE,
            Material.STRING, Material.BRUSH, Material.ITEM_FRAME, Material.GLOW_ITEM_FRAME,
            Material.PAINTING, Material.ARMOR_STAND, Material.END_CRYSTAL
    );

    /**
     * How long to keep suppressing strafe after right-click was used for something else. Holding
     * right-click repeats the click every few ticks, so without this a strafe would trigger once a
     * door swings open or the last bite of food fills the hunger bar.
     */
    private static final long OTHER_USE_GRACE_MS = 400;

    public StrafeListener(CollectionLogPlugin plugin, StrafeManager strafeManager) {
        this.plugin = plugin;
        this.strafeManager = strafeManager;
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        Location from = event.getFrom();
        Location to = event.getTo();

        if (to != null) {
            // Calculate movement direction from position delta
            double deltaX = to.getX() - from.getX();
            double deltaZ = to.getZ() - from.getZ();

            // Only update if there's significant horizontal movement
            if (Math.abs(deltaX) > MIN_HORIZONTAL_MOVEMENT || Math.abs(deltaZ) > MIN_HORIZONTAL_MOVEMENT) {
                Vector movementDirection = new Vector(deltaX, 0, deltaZ).normalize();
                playerMovementDirection.put(playerId, movementDirection);
                lastMovementUpdate.put(playerId, System.currentTimeMillis());
            }
        }

        // Track airborne time
        if (!player.isOnGround()) {
            if (!airborneTime.containsKey(playerId)) {
                airborneTime.put(playerId, System.currentTimeMillis());
            }

            long timeInAir = System.currentTimeMillis() - airborneTime.get(playerId);

            // Remove fall damage protection after more than 3 seconds in air
            if (timeInAir > 3000) {
                strafeManager.removeFallProtection(playerId);
            }
        } else {
            // Player is on ground, reset airborne time
            airborneTime.remove(playerId);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        ItemStack item = event.getItem();

        if (item == null || !isSword(item.getType())) {
            return;
        }

        // Leave the click alone when strafe is disabled
        if (!plugin.getPerkManager().isActive(playerId, "strafe")) {
            return;
        }

        // Check if player is looking at an interactable block
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            Block clickedBlock = event.getClickedBlock();
            if (clickedBlock != null && isInteractable(clickedBlock.getType())) {
                lastOtherUse.put(playerId, System.currentTimeMillis());
                return; // Allow block interaction, don't strafe
            }
        }

        // Additional check: ray trace for nearby interactable blocks
        RayTraceResult rayTrace = player.rayTraceBlocks(5.0);
        if (rayTrace != null && rayTrace.getHitBlock() != null) {
            if (isInteractable(rayTrace.getHitBlock().getType())) {
                lastOtherUse.put(playerId, System.currentTimeMillis());
                return; // Block interaction takes priority
            }
        }

        // Still holding right-click from opening a door, eating, etc.
        Long lastInteraction = lastOtherUse.get(playerId);
        if (lastInteraction != null) {
            if (System.currentTimeMillis() - lastInteraction < OTHER_USE_GRACE_MS) {
                lastOtherUse.put(playerId, System.currentTimeMillis());
                return;
            }
            lastOtherUse.remove(playerId);
        }

        // The click is meant for the off-hand item (shield, food, torch, ...)
        if (willUseOffHand(player, event.getAction())) {
            return;
        }

        event.setCancelled(true);

        // Check cooldown
        if (!strafeManager.canStrafe(player)) {
            return;
        }

        // Can't strafe if in air for more than 2 seconds
        Long timeInAir = airborneTime.get(playerId);
        if (timeInAir != null) {
            long duration = System.currentTimeMillis() - timeInAir;
            if (duration > 1000) {
                return; // Been in air too long
            }
        }

        // Perform strafe
        performStrafe(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemConsume(PlayerItemConsumeEvent event) {
        lastOtherUse.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        strafeManager.cleanupPlayer(playerId);
        airborneTime.remove(playerId);
        playerMovementDirection.remove(playerId);
        lastMovementUpdate.remove(playerId);
        lastOtherUse.remove(playerId);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;

        UUID playerId = player.getUniqueId();

        if (strafeManager.hasFallDamageProtection(playerId)) {
            event.setCancelled(true);
        }
    }

    private static boolean isInteractable(Material material) {
        if (INTERACTABLE_BLOCKS.contains(material)) {
            return true;
        }
        String name = material.name();
        return INTERACTABLE_SUFFIXES.stream().anyMatch(name::endsWith);
    }

    /**
     * Whether this right-click would use the item in the player's off-hand.
     */
    private static boolean willUseOffHand(Player player, Action action) {
        Material offHand = player.getInventory().getItemInOffHand().getType();
        if (offHand.isAir()) {
            return false;
        }

        String name = offHand.name();
        if (USABLE_OFF_HAND_ITEMS.contains(offHand)
                || name.endsWith("BUCKET") || name.endsWith("BUNDLE")
                || name.endsWith("_BOAT") || name.endsWith("_RAFT")) {
            return true;
        }

        if (offHand.isEdible() && player.getFoodLevel() < 20) {
            return true;
        }

        // Placing or using something on the block being looked at
        return action == Action.RIGHT_CLICK_BLOCK
                && (offHand.isBlock() || BLOCK_USE_OFF_HAND_ITEMS.contains(offHand)
                || name.endsWith("_SEEDS") || name.endsWith("_SPAWN_EGG") || name.endsWith("MINECART"));
    }

    private boolean isSword(Material material) {
        return material == Material.WOODEN_SWORD ||
               material == Material.STONE_SWORD ||
               material == Material.IRON_SWORD ||
               material == Material.GOLDEN_SWORD ||
               material == Material.DIAMOND_SWORD ||
               material == Material.NETHERITE_SWORD;
    }

    private void performStrafe(Player player) {
        // Get player's movement direction
        Vector direction = getMovementDirection(player);

        // V1 values: 0.6 horizontal, 0.75 vertical
        Vector strafeVelocity = direction.multiply(0.6);
        strafeVelocity.setY(0.75);

        player.setVelocity(strafeVelocity);
        player.playSound(player.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1.0f, 1.5f);

        strafeManager.useStrafe(player);
    }

    /**
     * Get movement direction based on recent player movement or facing direction.
     * Uses V1's approach: track position delta in PlayerMoveEvent.
     */
    private Vector getMovementDirection(Player player) {
        UUID playerId = player.getUniqueId();
        Vector movementDirection = playerMovementDirection.get(playerId);
        Long lastUpdate = lastMovementUpdate.get(playerId);

        // If we have recent movement data (within last MOVEMENT_CACHE_DURATION_MS), use it
        if (movementDirection != null && lastUpdate != null &&
                (System.currentTimeMillis() - lastUpdate) < MOVEMENT_CACHE_DURATION_MS) {
            return movementDirection.clone();
        }

        // Otherwise, use the direction the player is facing
        Vector facingDirection = player.getLocation().getDirection().clone();
        facingDirection.setY(0);

        if (facingDirection.lengthSquared() < 0.01) {
            // If facing nearly straight up/down, use forward direction
            facingDirection = new Vector(0, 0, 1);
        } else {
            facingDirection.normalize();
        }

        return facingDirection;
    }
}
