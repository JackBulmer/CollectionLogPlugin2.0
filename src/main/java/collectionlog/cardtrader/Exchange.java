package collectionlog.cardtrader;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.Map;

/**
 * Swaps cards for a head or egg. Everything is worked out on copies first, so either the whole trade
 * happens or nothing does.
 */
final class Exchange {
    enum Problem {
        NOT_ENOUGH_CARDS("You don't have enough cards"),
        NO_ROOM("You have no room in your inventory"),
        NO_REWARD("This can't be traded right now");

        private final String message;

        Problem(String message) {
            this.message = message;
        }

        String getMessage() {
            return message;
        }
    }

    private final PlayerInventory inventory;
    private final Problem problem;
    /** Slots to what will be in them afterwards. */
    private final Map<Integer, ItemStack> changes;

    private Exchange(PlayerInventory inventory, Problem problem, Map<Integer, ItemStack> changes) {
        this.inventory = inventory;
        this.problem = problem;
        this.changes = changes;
    }

    /**
     * Works out a trade without changing anything.
     *
     * @param price  how many carried cards it takes. Any from the Binder come on top
     * @param reward what the player gets, or null if it could not be made
     */
    static Exchange plan(Player player, CardTrade trade, int price, ItemStack reward) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        Map<Integer, ItemStack> changes = new HashMap<>();
        if (!takeCards(contents, trade, price, changes)) {
            return new Exchange(inventory, Problem.NOT_ENOUGH_CARDS, Map.of());
        }
        if (reward == null) {
            return new Exchange(inventory, Problem.NO_REWARD, Map.of());
        }
        // The main inventory comes first. Armour and the off hand can't hold the reward
        int storageSlots = inventory.getStorageContents().length;
        if (!addReward(contents, storageSlots, reward, changes)) {
            return new Exchange(inventory, Problem.NO_ROOM, Map.of());
        }
        return new Exchange(inventory, null, changes);
    }

    private static boolean takeCards(ItemStack[] contents, CardTrade trade, int price, Map<Integer, ItemStack> changes) {
        int left = price;
        for (TradingCard card : trade.cards()) {
            for (int slot = 0; slot < contents.length && left > 0; slot++) {
                if (!CardStock.signatures(contents[slot]).contains(card.signature())) {
                    continue;
                }
                int taken = Math.min(left, contents[slot].getAmount());
                left -= taken;
                ItemStack rest = null;
                if (taken < contents[slot].getAmount()) {
                    rest = contents[slot].clone();
                    rest.setAmount(rest.getAmount() - taken);
                }
                changes.put(slot, rest);
            }
        }
        return left == 0;
    }

    /** Onto a stack of the same item if possible, or else into an empty slot, which the cards may have left. */
    private static boolean addReward(ItemStack[] contents, int storageSlots, ItemStack reward, Map<Integer, ItemStack> changes) {
        int empty = -1;
        for (int slot = 0; slot < storageSlots; slot++) {
            ItemStack item = changes.containsKey(slot) ? changes.get(slot) : contents[slot];
            if (item == null || item.getType().isAir()) {
                empty = empty < 0 ? slot : empty;
            } else if (item.isSimilar(reward) && item.getAmount() + reward.getAmount() <= item.getMaxStackSize()) {
                ItemStack stack = item.clone();
                stack.setAmount(stack.getAmount() + reward.getAmount());
                changes.put(slot, stack);
                return true;
            }
        }
        if (empty < 0) {
            return false;
        }
        changes.put(empty, reward.clone());
        return true;
    }

    /** @return why this can't be traded, or null if it can */
    Problem getProblem() {
        return problem;
    }

    /** Takes the cards and gives the reward. Only call this straight after planning it. */
    void carryOut() {
        if (problem != null) {
            throw new IllegalStateException(problem.getMessage());
        }
        changes.forEach(inventory::setItem);
    }
}
