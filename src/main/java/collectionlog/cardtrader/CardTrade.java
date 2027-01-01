package collectionlog.cardtrader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * One mob at the card trader.
 *
 * @param mob     the mob's name, as players see it
 * @param cards   every card that counts for it. The first one is shown in the menu and is taken first
 * @param head    the mob or custom_mob_heads.yml entry whose head is given, or null if there is none
 * @param egg     the mob whose spawn egg is given, or null if there is none
 * @param picture the first card's ID in ServerManager
 */
record CardTrade(String mob, List<TradingCard> cards, CardRarity rarity, String head, String egg, String picture) {
    private static final String PICTURE_START = "mctcg:card_";

    /** What card_trades.yml says about one mob. Empty text means it isn't there. */
    record Entry(String mob, List<String> cards, String rarity, String head, String egg, String picture) {
    }

    /**
     * Checks an entry. A head or egg that doesn't exist is left out.
     *
     * @param exists whether there is a head or egg for a name
     * @param warn   told about every mistake
     * @return the trade, or null if it can't be used
     */
    static CardTrade create(Entry entry, BiPredicate<RewardType, String> exists, Consumer<String> warn) {
        List<TradingCard> cards = new ArrayList<>();
        for (String text : entry.cards()) {
            TradingCard card = TradingCard.parse(text);
            if (card == null) {
                warn.accept(entry.mob() + ": '" + text + "' is not a card. Write it like \"Cow Card:635013\"");
            } else {
                cards.add(card);
            }
        }
        CardRarity rarity = CardRarity.find(entry.rarity());
        if (rarity == null) {
            warn.accept(entry.mob() + ": the rarity must be common, rare or ultra_rare");
        }
        String head = findReward(entry, RewardType.HEAD, entry.head(), exists, warn);
        String egg = findReward(entry, RewardType.EGG, entry.egg(), exists, warn);
        if (cards.isEmpty() || rarity == null || (head == null && egg == null)) {
            warn.accept(entry.mob() + " can't be traded: it needs a card, a rarity and a head or egg");
            return null;
        }
        String picture = entry.picture().isBlank() ? defaultPicture(entry.mob(), rarity) : entry.picture().trim();
        return new CardTrade(entry.mob(), List.copyOf(cards), rarity, head, egg, picture);
    }

    /** Such as mctcg:card_cow, mctcg:card_rare_allay or mctcg:card_ultra_rare_iron_golem. */
    private static String defaultPicture(String mob, CardRarity rarity) {
        String rarityPart = rarity == CardRarity.COMMON ? "" : rarity.getKey() + "_";
        return PICTURE_START + rarityPart + mob.toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    private static String findReward(Entry entry, RewardType type, String name, BiPredicate<RewardType, String> exists,
                                     Consumer<String> warn) {
        if (name.isBlank()) {
            return null;
        }
        if (!exists.test(type, name.trim())) {
            warn.accept(entry.mob() + ": there is no " + type.getKey() + " called '" + name + "'");
            return null;
        }
        return name.trim();
    }

    TradingCard mainCard() {
        return cards.getFirst();
    }

    /** @return the head or egg's name in card_trades.yml, or null if this mob has none */
    String reward(RewardType type) {
        return type == RewardType.HEAD ? head : egg;
    }
}
