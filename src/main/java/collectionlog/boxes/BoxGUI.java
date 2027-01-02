package collectionlog.boxes;

import collectionlog.utils.InventoryRoom;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

/** Handles clicks in an open box. Every click is cancelled, and only the ones below do anything. */
class BoxGUI implements Listener {
    private final BoxManager boxManager;
    private final BoxItemChecker itemChecker;

    BoxGUI(BoxManager boxManager, BoxItemChecker itemChecker) {
        this.boxManager = boxManager;
        this.itemChecker = itemChecker;
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof BoxMenu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof BoxMenu menu)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        int slot = event.getRawSlot();
        if (slot >= BoxLayout.SIZE) {
            switch (event.getClick()) {
                case LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT -> storeClickedStack(player, menu, event);
                default -> { }
            }
        } else if (menu.isPreviousButton(slot)) {
            menu.changePage(-1);
        } else if (slot == BoxLayout.NEXT_SLOT) {
            menu.changePage(1);
        } else if (slot == BoxLayout.SWITCH_SLOT || slot == BoxLayout.SWITCH_END_SLOT) {
            clickSwitch(player, menu, event.getClick());
        } else if (menu.getTab(slot) != null) {
            menu.openTab(menu.getTab(slot));
        } else {
            takeFromBox(player, menu, menu.getType(slot), event.getClick());
        }
    }

    /** A double click also counts as a normal click, so only those are used. */
    private void clickSwitch(Player player, BoxMenu menu, ClickType click) {
        if (menu.isUnlocked() && (click == ClickType.LEFT || click == ClickType.RIGHT)) {
            boxManager.toggleAutoStore(player, menu.getAutoStore());
        }
    }

    private void storeClickedStack(Player player, BoxMenu menu, InventoryClickEvent event) {
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir() || event.getClickedInventory() == null) {
            return;
        }
        if (!menu.isUnlocked()) {
            player.sendMessage("§cThis box was removed. You can only take items out.");
            return;
        }
        BoxItemChecker.Result result = itemChecker.check(menu.getBox(), clicked);
        if (!result.canStore()) {
            player.sendMessage(result.problem());
            return;
        }
        if (boxManager.store(player, menu.getBox(), result.signature(), result.copy(), clicked.getAmount())) {
            event.getClickedInventory().setItem(event.getSlot(), null);
        }
    }

    private void takeFromBox(Player player, BoxMenu menu, String type, ClickType click) {
        if (type == null || menu.getStored(type).amount() <= 0) {
            return;
        }
        ItemStack item = menu.getStored(type).item();
        if (item == null) {
            player.sendMessage("§cThis saved item could not be read. It is still in your box: please tell an admin.");
            return;
        }

        int stack = item.getMaxStackSize();
        switch (click) {
            case LEFT -> takeIfRoom(player, menu, type, item, 1);
            case SHIFT_LEFT, SHIFT_RIGHT -> takeIfRoom(player, menu, type, item, stack);
            case DROP -> boxManager.throwOut(player, menu.getBox(), type, item, 1);
            case CONTROL_DROP -> boxManager.throwOut(player, menu.getBox(), type, item, stack);
            default -> { }
        }
    }

    private void takeIfRoom(Player player, BoxMenu menu, String type, ItemStack item, int wanted) {
        int amount = Math.min(wanted, InventoryRoom.count(player, item));
        if (amount == 0) {
            player.sendMessage("§cYour inventory is full.");
            return;
        }
        boxManager.take(player, menu.getBox(), type, item, amount);
    }
}
