package collectionlog.cardtrader;

import collectionlog.boxes.StoredKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * How many cards a player has in their TCG Binder.
 *
 * @param amounts what each type is saved as, and how many there are
 */
record BinderCards(Map<String, Long> amounts) {
    static final BinderCards NONE = new BinderCards(Map.of());

    /** @param key what the type is saved as in the Binder */
    record Take(String key, int amount) {
    }

    /** All cards that count for this mob together. */
    int count(CardTrade trade) {
        long count = trade.cards().stream().flatMap(card -> findKeys(card).stream()).mapToLong(amounts::get).sum();
        return (int) Math.min(Integer.MAX_VALUE, count);
    }

    /** Chooses which cards to take, in the order of the trade's cards. Fewer than asked for if there aren't enough. */
    List<Take> choose(CardTrade trade, int wanted) {
        List<Take> takes = new ArrayList<>();
        int left = wanted;
        for (TradingCard card : trade.cards()) {
            for (String key : findKeys(card)) {
                int amount = (int) Math.min(left, amounts.get(key));
                if (amount > 0) {
                    takes.add(new Take(key, amount));
                    left -= amount;
                }
            }
        }
        return takes;
    }

    /** The same card made by another plugin is saved apart, but counts too. The usual one comes first. */
    private List<String> findKeys(TradingCard card) {
        return amounts.keySet().stream().filter(key -> StoredKey.getType(key).equals(card.signature())).sorted().toList();
    }
}
