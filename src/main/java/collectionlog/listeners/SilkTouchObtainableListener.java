package collectionlog.listeners;

import collectionlog.CollectionLogPlugin;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Makes normally unobtainable blocks, and blocks that normally need shears, obtainable with Silk Touch.
 * Add materials to the SILK_TOUCH_OBTAINABLE set to make them drop when broken with Silk Touch.
 */
public class SilkTouchObtainableListener implements Listener {

    private final CollectionLogPlugin plugin;

    /**
     * Add any Material here to make it obtainable with Silk Touch.
     * These blocks will drop themselves when broken with a Silk Touch tool.
     */
    private static final Set<Material> SILK_TOUCH_OBTAINABLE = new HashSet<>(Set.of(
            Material.BUDDING_AMETHYST,
            Material.REINFORCED_DEEPSLATE,
            Material.DIRT_PATH,
            Material.FROGSPAWN,
            // Vanilla shears only give the short version of these two
            Material.TALL_GRASS,
            Material.LARGE_FERN
    ));

    /**
     * Blocks that vanilla only drops when using shears.
     * With Silk Touch these give exactly what shears would give.
     */
    private static final Set<Material> SHEARS_ONLY = Set.of(
            Material.SHORT_GRASS,
            Material.FERN,
            Material.BUSH,
            Material.DEAD_BUSH,
            Material.SHORT_DRY_GRASS,
            Material.TALL_DRY_GRASS,
            Material.VINE,
            Material.GLOW_LICHEN,
            Material.HANGING_ROOTS,
            Material.SMALL_DRIPLEAF,
            Material.NETHER_SPROUTS,
            Material.SEAGRASS,
            Material.TALL_SEAGRASS
    );

    public SilkTouchObtainableListener(CollectionLogPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Material blockType = block.getType();

        boolean shearsOnly = SHEARS_ONLY.contains(blockType);
        if (!shearsOnly && !SILK_TOUCH_OBTAINABLE.contains(blockType)) {
            return;
        }

        Player player = event.getPlayer();

        if (player.getGameMode() != GameMode.SURVIVAL) {
            return;
        }

        ItemStack tool = player.getInventory().getItemInMainHand();

        if (tool == null || !tool.containsEnchantment(Enchantment.SILK_TOUCH)) {
            return;
        }

        // Work out the drops before the block is changed
        Collection<ItemStack> drops = shearsOnly
                ? block.getDrops(new ItemStack(Material.SHEARS))
                : List.of(new ItemStack(blockType, 1));

        // Cancel vanilla drop behavior
        event.setDropItems(false);

        for (ItemStack drop : drops) {
            block.getWorld().dropItemNaturally(block.getLocation(), drop);
        }

        removeBlock(block);

        // Shears-only plants are broken far too often to log each one
        if (!shearsOnly) {
            plugin.getLogger().info("✨ Player " + player.getName() + " obtained " + blockType + " with Silk Touch");
        }
    }

    /**
     * Removes the block, including the other half of two-block-tall plants, leaving
     * water behind where the plant was underwater.
     */
    private void removeBlock(Block block) {
        BlockData data = block.getBlockData();
        if (data instanceof Bisected bisected) {
            Block otherHalf = block.getRelative(
                    bisected.getHalf() == Bisected.Half.BOTTOM ? BlockFace.UP : BlockFace.DOWN);
            if (otherHalf.getType() == block.getType()) {
                // No physics, so the half still standing doesn't break and drop as well
                otherHalf.setType(getReplacement(otherHalf), false);
            }
        }
        block.setType(getReplacement(block));
    }

    private Material getReplacement(Block block) {
        Material type = block.getType();
        boolean underwater = type == Material.SEAGRASS || type == Material.TALL_SEAGRASS
                || (block.getBlockData() instanceof Waterlogged waterlogged && waterlogged.isWaterlogged());
        return underwater ? Material.WATER : Material.AIR;
    }

    /**
     * Add a material to the silk touch obtainable list
     */
    public static void addObtainableMaterial(Material material) {
        SILK_TOUCH_OBTAINABLE.add(material);
    }

    /**
     * Remove a material from the silk touch obtainable list
     */
    public static void removeObtainableMaterial(Material material) {
        SILK_TOUCH_OBTAINABLE.remove(material);
    }

    /**
     * Get all silk touch obtainable materials
     */
    public static Set<Material> getObtainableMaterials() {
        return new HashSet<>(SILK_TOUCH_OBTAINABLE);
    }

    /**
     * Check if a material is silk touch obtainable
     */
    public static boolean isObtainable(Material material) {
        return SILK_TOUCH_OBTAINABLE.contains(material);
    }
}
