package collectionlog.cardtrader;

/**
 * A trading card. Both parts are needed to recognise one: there are two different Tadpole Cards.
 *
 * @param name      such as Tadpole Card
 * @param modelData its custom model data
 */
record TradingCard(String name, int modelData) {
    /** @param text such as "Tadpole Card:635006"
     *  @return the card, or null if it is written wrong */
    static TradingCard parse(String text) {
        int colon = text.lastIndexOf(':');
        if (colon < 1) {
            return null;
        }
        String name = text.substring(0, colon).trim();
        try {
            int modelData = Integer.parseInt(text.substring(colon + 1).trim());
            return name.isEmpty() || modelData < 1 ? null : new TradingCard(name, modelData);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The same text the trading card collection uses. */
    String signature() {
        return name + ":" + modelData;
    }
}
