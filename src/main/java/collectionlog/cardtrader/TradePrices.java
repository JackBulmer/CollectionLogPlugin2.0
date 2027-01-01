package collectionlog.cardtrader;

/** How many cards a head or egg costs, from config.yml. */
class TradePrices {
    static final String PATH = "card_trader.prices.";
    static final String MOBS = "mobs";
    private static final int MIN = 1;
    /** Two digits fit on the button. */
    private static final int MAX = 99;
    private static final int DEFAULT_HEAD = 2;
    private static final int DEFAULT_EGG = 4;

    /** The config's getInt. */
    interface Source {
        int getInt(String path, int fallback);
    }

    private final Source config;

    TradePrices(Source config) {
        this.config = config;
    }

    /** The mob's own price, or else the price of its rarity. */
    int get(CardTrade trade, RewardType type) {
        int fallback = type == RewardType.HEAD ? DEFAULT_HEAD : DEFAULT_EGG;
        int price = config.getInt(PATH + trade.rarity().getKey() + "." + type.getKey(), fallback);
        price = config.getInt(PATH + MOBS + "." + trade.mob() + "." + type.getKey(), price);
        return Math.clamp(price, MIN, MAX);
    }

    /** What the cheapest reward of this mob costs. */
    int cheapest(CardTrade trade) {
        int cheapest = MAX;
        for (RewardType type : RewardType.values()) {
            if (trade.reward(type) != null) {
                cheapest = Math.min(cheapest, get(trade, type));
            }
        }
        return cheapest;
    }
}
