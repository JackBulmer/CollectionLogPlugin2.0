package collectionlog.cardtrader;

import collectionlog.CollectionLogPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Opens the menu when the trader is clicked, and handles clicks in it. Nothing can be moved while it is open. */
class CardTraderListener implements Listener {
    private final CollectionLogPlugin plugin;
    private final CardTrader trader;

    CardTraderListener(CollectionLogPlugin plugin, CardTrader trader) {
        this.plugin = plugin;
        this.trader = trader;
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!CardTraderNpc.is(plugin, event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        // The same click also comes in for the off hand
        if (event.getHand() == EquipmentSlot.HAND) {
            trader.getTrading().openMenu(trader, event.getPlayer());
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (CardTraderNpc.is(plugin, event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof CardTraderMenu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof CardTraderMenu menu)) {
            return;
        }
        event.setCancelled(true);
        switch (event.getClick()) {
            case LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT -> { }
            default -> {
                return;
            }
        }
        // The raw slot, so clicks in the player's own inventory do nothing
        Runnable action = menu.getAction(event.getRawSlot());
        if (action == null) {
            return;
        }
        // Menus can't be opened or closed during the click itself. Clicks during a trade are ignored
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (menu.isOpen() && !trader.getTrading().isBusy(menu.getPlayer())) {
                action.run();
            }
        });
    }
}
