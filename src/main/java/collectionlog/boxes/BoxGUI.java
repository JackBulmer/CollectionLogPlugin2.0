package collectionlog.boxes;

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
        if (slot >= BoxMenu.SIZE) {
            switch (event.getClick()) {
                case LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT -> storeClickedStack(player, menu, event);
                default -> { }
            }
        } else if (slot == BoxMenu.PREVIOUS_SLOT) {
            menu.changePage(-1);
        } else if (slot == BoxMenu.NEXT_SLOT) {
            menu.changePage(1);
        } else {
            takeFromBox(player, menu, menu.getType(slot), event.getClick());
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
        int amount = Math.min(wanted, countRoom(player, item));
        if (amount == 0) {
            player.sendMessage("§cYour inventory is full.");
            return;
        }
        boxManager.take(player, menu.getBox(), type, item, amount);
    }

    private static int countRoom(Player player, ItemStack item) {
        int room = 0;
        for (ItemStack content : player.getInventory().getStorageContents()) {
            if (content == null || content.getType().isAir()) {
                room += item.getMaxStackSize();
            } else if (content.isSimilar(item)) {
                room += Math.max(0, item.getMaxStackSize() - content.getAmount());
            }
        }
        return room;
    }
}
