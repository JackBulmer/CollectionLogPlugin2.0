package collectionlog.boxes;

import collectionlog.CollectionLogPlugin;
import collectionlog.anticheat.ItemTrackingManager;
import collectionlog.anticheat.PlayerPlacedItemTag;
import collectionlog.utils.CollectedItemTracker;
import org.bukkit.Sound;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;

/**
 * Puts eggs and heads straight into a player's box when automatic storing is on.
 *
 * <p>The normal pickup event only happens when at least one of the item fits in the inventory. When
 * none fit, only Paper's PlayerAttemptPickupItemEvent happens. Each handler covers one of those two
 * cases, so an item is never handled twice.</p>
 */
class BoxPickupListener implements Listener {
    private static final String PAPER_PICKUP_EVENT = "org.bukkit.event.player.PlayerAttemptPickupItemEvent";

    private record Match(BoxType box, BoxItemChecker.Result item) {
    }

    private final CollectionLogPlugin plugin;
    private final BoxManager boxManager;
    private final BoxItemChecker itemChecker;
    private final CollectedItemTracker itemTracker;
    private final ItemTrackingManager itemTrackingManager;
    private final PlayerPlacedItemTag playerPlacedTag;
    private boolean askingOtherPlugins;

    BoxPickupListener(CollectionLogPlugin plugin, BoxManager boxManager, BoxItemChecker itemChecker,
                      CollectedItemTracker itemTracker) {
        this.plugin = plugin;
        this.boxManager = boxManager;
        this.itemChecker = itemChecker;
        this.itemTracker = itemTracker;
        this.itemTrackingManager = plugin.getItemTrackingManager();
        this.playerPlacedTag = new PlayerPlacedItemTag(plugin);
    }

    void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        registerFullInventoryPickup();
        plugin.getServer().getOnlinePlayers().forEach(player -> boxManager.loadPlayer(player.getUniqueId()));
    }

    /** The plugin is built against Spigot, which doesn't have this event, so it is found by name. */
    private void registerFullInventoryPickup() {
        try {
            Class<? extends Event> eventClass = Class.forName(PAPER_PICKUP_EVENT).asSubclass(Event.class);
            Method getItem = eventClass.getMethod("getItem");
            Method getRemaining = eventClass.getMethod("getRemaining");
            plugin.getServer().getPluginManager().registerEvent(eventClass, this, EventPriority.HIGHEST,
                    (listener, event) -> {
                        try {
                            onPickupAttempt(event, (Item) getItem.invoke(event), (int) getRemaining.invoke(event));
                        } catch (ReflectiveOperationException e) {
                            throw new EventException(e);
                        }
                    }, plugin, true);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("This server isn't running Paper, so eggs and heads can't be stored"
                    + " automatically while a player's inventory is full");
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        boxManager.loadPlayer(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        boxManager.unloadPlayer(event.getPlayer().getUniqueId());
    }

    /** At least one of the item fits in the inventory. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemPickup(EntityPickupItemEvent event) {
        if (askingOtherPlugins || !(event.getEntity() instanceof Player player)) {
            return;
        }
        Item drop = event.getItem();
        ItemStack items = drop.getItemStack().clone();
        // During this event the stack is only what fits; the rest would have stayed on the ground
        items.setAmount(items.getAmount() + event.getRemaining());

        Match match = findBox(player, drop, items);
        if (match != null && store(player, match, drop, items.getAmount())) {
            event.setCancelled(true);
            // ItemPickupListener ignores cancelled pickups, so the credit is given here
            itemTracker.track(player, items);
        }
    }

    private void onPickupAttempt(Event event, Item drop, int remaining) {
        ItemStack items = drop.getItemStack().clone();
        if (remaining < items.getAmount()) {
            return; // Some fit, so onItemPickup handles it
        }
        Player player = ((PlayerEvent) event).getPlayer();
        Match match = findBox(player, drop, items);
        // Paper doesn't check with other plugins when nothing fits, so do that first. This also gives
        // the credit, through ItemPickupListener
        if (match != null && player.getCanPickupItems() && isPickupAllowed(player, drop)
                && store(player, match, drop, items.getAmount())) {
            ((Cancellable) event).setCancelled(true);
        }
    }

    private boolean isPickupAllowed(Player player, Item drop) {
        EntityPickupItemEvent pickup = new EntityPickupItemEvent(player, drop, 0);
        askingOtherPlugins = true;
        try {
            plugin.getServer().getPluginManager().callEvent(pickup);
        } finally {
            askingOtherPlugins = false;
        }
        return !pickup.isCancelled() && drop.isValid();
    }

    /** @return the box this drop should go into, or null to pick it up normally */
    private Match findBox(Player player, Item drop, ItemStack items) {
        for (BoxType box : BoxType.values()) {
            if (!boxManager.isAutoStoring(player.getUniqueId(), box)
                    || itemTrackingManager.isPlayerDropped(drop)
                    || playerPlacedTag.isOn(items)
                    || (drop.getOwner() != null && !drop.getOwner().equals(player.getUniqueId()))) {
                continue;
            }
            BoxItemChecker.Result result = itemChecker.check(box, items);
            if (result.canStore()) {
                return new Match(box, result);
            }
        }
        return null;
    }

    private boolean store(Player player, Match match, Item drop, int amount) {
        if (!boxManager.store(player, match.box(), match.item().signature(), match.item().copy(), amount)) {
            return false;
        }
        drop.remove();
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.2f, 1.5f);
        return true;
    }
}
