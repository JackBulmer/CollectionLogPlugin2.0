package collectionlog.cardtrader;

import collectionlog.utils.ItemSignatureHelper;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** How many trading cards a player is carrying. Cards are recognised like the trading card collection does. */
class CardStock {
    private static final ItemSignatureHelper SIGNATURES = new ItemSignatureHelper();

    private final Map<String, Integer> amounts = new HashMap<>();

    CardStock(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            for (String signature : signatures(item)) {
                amounts.merge(signature, item.getAmount(), Integer::sum);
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
        return trade.cards().stream().mapToInt(card -> amounts.getOrDefault(card.signature(), 0)).sum();
    }

    int count(Collection<CardTrade> trades) {
        return trades.stream().mapToInt(this::count).sum();
    }
}
