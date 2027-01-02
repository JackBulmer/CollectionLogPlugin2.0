package collectionlog.cardtrader;

import collectionlog.utils.ItemSignatureHelper;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** How many trading cards a player is carrying and has in their TCG Binder. Cards are recognised like the trading card collection does. */
class CardStock {
    private static final ItemSignatureHelper SIGNATURES = new ItemSignatureHelper();

    private final Map<String, Integer> carried = new HashMap<>();
    private final BinderCards binder;

    CardStock(Player player, BinderCards binder) {
        this.binder = binder;
        for (ItemStack item : player.getInventory().getContents()) {
            for (String signature : signatures(item)) {
                carried.merge(signature, item.getAmount(), Integer::sum);
            }
        }
    }

    /** Name and custom model data, such as "Tadpole Card:635006". Empty if this can't be a card. */
    static Set<String> signatures(ItemStack item) {
        if (item == null || item.getType() != Material.PAPER || !item.hasItemMeta() || !item.getItemMeta().hasCustomModelData()) {
            return Set.of();
        }
        return SIGNATURES.generateSignatures(item);
    }

    /** All cards that count for this mob together. */
    int count(CardTrade trade) {
        return countCarried(trade) + binder.count(trade);
    }

    int countCarried(CardTrade trade) {
        return trade.cards().stream().mapToInt(card -> carried.getOrDefault(card.signature(), 0)).sum();
    }

    int count(Collection<CardTrade> trades) {
        return trades.stream().mapToInt(this::count).sum();
    }

    /** Such as "15 (3 carried, 12 in your Binder)". Only the number if the Binder has none of them. */
    String describe(Collection<CardTrade> trades) {
        int inBinder = trades.stream().mapToInt(binder::count).sum();
        int total = count(trades);
        return "§e" + total + (inBinder == 0 ? "" : " §7(" + (total - inBinder) + " carried, " + inBinder + " in your Binder)");
    }
}
