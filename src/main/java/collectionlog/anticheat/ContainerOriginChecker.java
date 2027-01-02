package collectionlog.anticheat;

import collectionlog.database.dao.BlockOwnershipDAO;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.persistence.PersistentDataHolder;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Comparator;

/**
 * Decides whether a container was placed by a player or generated naturally.
 *
 * <p>Placed containers are marked in their PersistentDataContainer. If that mark is missing, the block
 * ownership records are used as a backup and the mark is restored. Ownership records are only ever
 * read here, because perks depend on them.</p>
 */
public class ContainerOriginChecker {

    public enum Origin {
        PLAYER_PLACED,
        NATURAL,
        /** Not something that generates with loot: GUIs, hoppers, chest boats, ender chests, ... */
        IGNORED
    }

    /** In blocks. The window has the minecart's own location, so this only needs to reach the minecart itself. */
    private static final double MINECART_SEARCH_RANGE = 0.5;

    private final Plugin plugin;
    private final BlockOwnershipDAO blockOwnershipDAO;
    private final NamespacedKey containerKey;

    public ContainerOriginChecker(Plugin plugin, BlockOwnershipDAO blockOwnershipDAO) {
        this.plugin = plugin;
        this.blockOwnershipDAO = blockOwnershipDAO;
        this.containerKey = new NamespacedKey(plugin, "player_placed_container");
    }

    /**
     * Checks an open inventory. A double chest counts as player-placed if either half is.
     */
    public Origin check(Inventory inventory) {
        if (inventory == null) {
            return Origin.IGNORED;
        }

        // A double chest has no PersistentDataContainer of its own; its two halves do
        if (inventory instanceof DoubleChestInventory doubleChest) {
            Origin left = check(doubleChest.getLeftSide());
            return left == Origin.PLAYER_PLACED ? left : check(doubleChest.getRightSide());
        }

        // Cheap test first: this runs for every item a hopper moves
        InventoryType type = inventory.getType();
        if (type != InventoryType.CHEST && type != InventoryType.BARREL
                && type != InventoryType.DISPENSER && type != InventoryType.DROPPER) {
            return Origin.IGNORED;
        }

        Location location = inventory.getLocation();
        if (location == null || location.getWorld() == null) {
            return Origin.IGNORED; // A GUI, not a container in the world
        }

        Block block = location.getBlock();
        if (canGenerateNaturally(block.getType())) {
            return check(block);
        }
        InventoryHolder holder = inventory.getHolder();
        // Plugins that give every player their own loot, such as UniqueLoot, open a window without a holder
        Entity container = holder == null ? findMinecart(location) : holder instanceof StorageMinecart minecart ? minecart : null;
        if (container == null) {
            return Origin.IGNORED;
        }
        return isMarked(container) ? Origin.PLAYER_PLACED : Origin.NATURAL;
    }

    /** @return the chest minecart at this location, or null if there is none */
    private static Entity findMinecart(Location location) {
        return location.getWorld().getNearbyEntities(location, MINECART_SEARCH_RANGE, MINECART_SEARCH_RANGE, MINECART_SEARCH_RANGE,
                        entity -> entity instanceof StorageMinecart).stream()
                .min(Comparator.comparingDouble(minecart -> minecart.getLocation().distanceSquared(location)))
                .orElse(null);
    }

    /**
     * Checks a single block, without looking at the other half of a double chest.
     */
    public Origin check(Block block) {
        if (!canGenerateNaturally(block.getType())) {
            return Origin.IGNORED;
        }
        if (isMarked(block)) {
            return Origin.PLAYER_PLACED;
        }
        if (isInOwnershipRecords(block)) {
            restoreMark(block);
            return Origin.PLAYER_PLACED;
        }
        return Origin.NATURAL;
    }

    public boolean isMarked(Block block) {
        return block.getState() instanceof TileState state && isMarked(state);
    }

    public boolean isMarked(PersistentDataHolder holder) {
        return holder.getPersistentDataContainer().has(containerKey, PersistentDataType.BYTE);
    }

    public boolean isInOwnershipRecords(Block block) {
        return blockOwnershipDAO.getOwner(block.getLocation()) != null;
    }

    public void mark(Block block) {
        if (block.getState() instanceof TileState state) {
            mark(state);
            state.update();
        }
    }

    public void mark(PersistentDataHolder holder) {
        holder.getPersistentDataContainer().set(containerKey, PersistentDataType.BYTE, (byte) 1);
    }

    /** Containers that can generate with loot. */
    public boolean canGenerateNaturally(Material material) {
        return switch (material) {
            case BARREL, DISPENSER, DROPPER -> true;
            default -> isChest(material);
        };
    }

    /** Normal, trapped and every copper chest, but not ender chests, which belong to the player. */
    public boolean isChest(Material material) {
        return material == Material.CHEST
                || (material.name().endsWith("_CHEST") && material != Material.ENDER_CHEST);
    }

    /** Saves looking the block up in the database again. Delayed so an inventory click can finish first. */
    private void restoreMark(Block block) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (canGenerateNaturally(block.getType()) && !isMarked(block) && isInOwnershipRecords(block)) {
                mark(block);
            }
        });
    }
}
