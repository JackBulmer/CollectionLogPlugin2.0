package collectionlog.listeners;

import collectionlog.CollectionLogPlugin;
import collectionlog.anticheat.ContainerOriginChecker;
import collectionlog.anticheat.ContainerOriginChecker.Origin;
import collectionlog.anticheat.ItemTrackingManager;
import collectionlog.anticheat.PlayerPlacedItemTag;
import collectionlog.managers.ProgressTrackingManager;
import collectionlog.utils.CollectionMatcher;
import collectionlog.utils.EnchantmentCollectionTracker;
import collectionlog.utils.ItemSignatureHelper;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tracks items collected from naturally generated containers using Persistent Data Containers (PDC).
 *
 * <p>Two-level tracking:</p>
 * <ul>
 *   <li>Level 1: Permanently marks player-placed block/entity containers with a PDC tag on place.</li>
 *   <li>Level 2: Temporarily marks items placed by players in natural containers with a PDC tag.</li>
 * </ul>
 * <p>When a player takes an item from a container, both levels are checked before granting
 * collection credit. Only natural items (no item PDC) from natural containers (no container PDC)
 * are counted.</p>
 */
public class NaturalContainerTrackingListener implements Listener {

    private final CollectionLogPlugin plugin;
    private final CollectionMatcher collectionMatcher;
    private final ProgressTrackingManager progressTrackingManager;
    private final ItemTrackingManager itemTrackingManager;
    private final ContainerOriginChecker originChecker;
    private final PlayerPlacedItemTag itemTag;
    private final List<PendingClick> pendingClicks = new ArrayList<>();

    public NaturalContainerTrackingListener(CollectionLogPlugin plugin) {
        this.plugin = plugin;
        this.collectionMatcher = plugin.getCollectionMatcher();
        this.progressTrackingManager = plugin.getProgressTrackingManager();
        this.itemTrackingManager = plugin.getItemTrackingManager();
        this.originChecker = plugin.getContainerOriginChecker();
        this.itemTag = new PlayerPlacedItemTag(plugin);
    }

    // ─── Level 1: Container Tracking ─────────────────────────────────────────

    /**
     * Marks block containers placed by players with a permanent PDC tag so they can be
     * distinguished from naturally generated containers.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        if (isTrackableContainer(block.getType())) {
            originChecker.mark(block);
        }
    }

    /**
     * Marks entity containers (e.g. minecart with chest) placed by players with a permanent PDC tag.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof StorageMinecart) {
            originChecker.mark(entity);
        }
    }

    // ─── Level 2 + 3: Item Tagging & Collection Tracking ────────────────────

    /**
     * Handles inventory clicks in trackable containers:
     * <ul>
     *   <li>Tags cursor items placed into natural containers (temporary PDC).</li>
     *   <li>Tracks collection credit when items are taken from natural containers.</li>
     *   <li>Tags items shift-clicked from the player's inventory into a natural container.</li>
     * </ul>
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (collectionMatcher == null || progressTrackingManager == null) {
            return;
        }

        finishPendingClicks();

        // Player-placed containers give no credit, so there is nothing to track or tag in them
        Inventory topInventory = event.getView().getTopInventory();
        if (originChecker.check(topInventory) != Origin.NATURAL) {
            return;
        }

        Inventory clickedInventory = event.getClickedInventory();
        if (clickedInventory == null) {
            return;
        }

        InventoryAction action = event.getAction();
        boolean clickedInContainer = clickedInventory.equals(topInventory);

        if (clickedInContainer) {
            boolean leavesPlayerItem = handleClickInContainer(player, action, event);
            finishAfterClick(player, topInventory, leavesPlayerItem ? Set.of(event.getSlot()) : Set.of());
        } else {
            // Shift-click from player inventory → container: tag the item being sent
            if (action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                itemTag.addTo(event.getCurrentItem());
                finishAfterClick(player, topInventory, Set.of());
            }
        }
    }

    /**
     * @return true if whatever is in the clicked slot afterwards came from a player
     */
    private boolean handleClickInContainer(Player player, InventoryAction action, InventoryClickEvent event) {
        boolean leavesPlayerItem = false;
        ItemStack containerItem = event.getCurrentItem();

        // Taking an item out of the container.
        // HOTBAR_SWAP and SWAP_WITH_CURSOR are bidirectional: the container item leaves
        // (tracked here) while another item enters (handled in the sections below).
        boolean isTakeAction = switch (action) {
            case PICKUP_ALL, PICKUP_HALF, PICKUP_ONE, PICKUP_SOME,
                 MOVE_TO_OTHER_INVENTORY,
                 HOTBAR_SWAP, HOTBAR_MOVE_AND_READD,
                 COLLECT_TO_CURSOR,
                 DROP_ALL_SLOT, DROP_ONE_SLOT,
                 SWAP_WITH_CURSOR -> true;
            default -> false;
        };

        if (isTakeAction && containerItem != null && !containerItem.getType().isAir()) {
            if (itemTag.removeFrom(containerItem)) {
                // Untagged now so it stacks as it is taken; anything left behind is tagged again
                leavesPlayerItem = true;
            } else {
                trackCollection(player, containerItem);
                if (containerItem.getType() != Material.ENCHANTED_BOOK) {
                    EnchantmentCollectionTracker.trackEnchantments(
                            plugin,
                            collectionMatcher,
                            progressTrackingManager,
                            player,
                            containerItem,
                            false,
                            "natural container");
                }
            }
        }

        // Placing the cursor item into the container.
        // SWAP_WITH_CURSOR also appears in isTakeAction above because it simultaneously
        // takes the container item (tracked above) and places the cursor item (tagged here).
        boolean isPlaceAction = switch (action) {
            case PLACE_ALL, PLACE_ONE, PLACE_SOME, SWAP_WITH_CURSOR -> true;
            default -> false;
        };

        if (isPlaceAction) {
            itemTag.addTo(event.getCursor());
            leavesPlayerItem = true;
        }

        // For HOTBAR_SWAP the hotbar (or off-hand) item goes into the container slot – tag it.
        // (HOTBAR_SWAP is already in isTakeAction to track the container item leaving;
        //  this block handles the other direction: the hotbar item entering the container.)
        if (action == InventoryAction.HOTBAR_SWAP) {
            int hotbarSlot = event.getHotbarButton();
            if (hotbarSlot >= 0) {
                itemTag.addTo(event.getView().getBottomInventory().getItem(hotbarSlot));
            }
            leavesPlayerItem = true;
        }
        return leavesPlayerItem;
    }

    /**
     * Tags items dragged into natural containers with a temporary PDC so other players do not
     * receive collection credit when taking them out.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }

        finishPendingClicks();

        Inventory topInventory = event.getView().getTopInventory();
        if (originChecker.check(topInventory) != Origin.NATURAL) {
            return;
        }

        int topSize = topInventory.getSize();
        Set<Integer> containerSlots = event.getRawSlots().stream()
                .filter(slot -> slot < topSize)
                .collect(Collectors.toSet());
        if (!containerSlots.isEmpty()) {
            // The server ignores changes made to the dragged items during the event, so tag them after
            finishAfterClick((Player) event.getWhoClicked(), topInventory, containerSlots);
        }
    }

    /**
     * Tags items that a hopper or dropper moves into a natural container, so a player taking them out
     * does not receive collection credit. Items moved anywhere else
     * lose the tag, so they stack normally.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        if (originChecker.check(event.getDestination()) == Origin.NATURAL) {
            itemTag.addTo(event.getItem());
        } else {
            itemTag.removeFrom(event.getItem());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityPickupItem(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || collectionMatcher == null
                || progressTrackingManager == null
                || itemTrackingManager.isPlayerDropped(event.getItem())) {
            return;
        }

        ItemStack item = event.getItem().getItemStack();
        if (!item.getType().name().endsWith(ItemSignatureHelper.ARMOR_TRIM_SMITHING_TEMPLATE_SUFFIX)) {
            return;
        }

        trackCollection(player, item);
    }

    // ─── Helper Methods ───────────────────────────────────────────────────────

    private void trackCollection(Player player, ItemStack item) {
        for (CollectionMatcher.CollectionMatch match : collectionMatcher.findMatches(item)) {
            progressTrackingManager.trackItemCollection(player, match.collection(), match.signature())
                    .exceptionally(throwable -> {
                        plugin.getLogger().severe(
                                "Failed to track natural container item collection: " + throwable.getMessage());
                        return null;
                    });
        }
    }

    /** Containers that are marked when a player places them. */
    private boolean isTrackableContainer(Material material) {
        return switch (material) {
            case BARREL, HOPPER, DISPENSER, DROPPER, DECORATED_POT -> true;
            default -> originChecker.isChest(material);
        };
    }

    /**
     * Corrects the tags once the server has finished moving items: the tag belongs on player items in
     * the container, and on nothing the player is carrying. Without this, items that didn't fit in the
     * container would stay tagged and stop stacking.
     */
    private void finishAfterClick(Player player, Inventory container, Set<Integer> playerItemSlots) {
        pendingClicks.add(new PendingClick(player, container, playerItemSlots));
        plugin.getServer().getScheduler().runTask(plugin, this::finishPendingClicks);
    }

    private void finishPendingClicks() {
        List<PendingClick> clicks = List.copyOf(pendingClicks);
        pendingClicks.clear();
        for (PendingClick click : clicks) {
            for (int slot : click.playerItemSlots()) {
                ItemStack item = click.container().getItem(slot);
                if (item != null && !item.getType().isAir() && !itemTag.isOn(item)) {
                    itemTag.addTo(item);
                    click.container().setItem(slot, item);
                }
            }
            itemTag.removeFromCarried(click.player());
        }
    }

    private record PendingClick(Player player, Inventory container, Set<Integer> playerItemSlots) {
    }
}
