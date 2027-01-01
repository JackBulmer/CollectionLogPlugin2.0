package collectionlog.cardtrader;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class CardTradeTest {
    private final List<String> warnings = new ArrayList<>();

    private CardTrade create(List<String> cards, String rarity, String head, String egg, String picture) {
        return CardTrade.create(new CardTrade.Entry("Blue Tit", cards, rarity, head, egg, picture),
                (type, name) -> name.equals("KNOWN"), warnings::add);
    }

    @Test
    public void aCompleteEntry() {
        CardTrade trade = create(List.of("Blue Tit Card:635304", "Blue Tit Card:1"), "ultra_rare", "KNOWN", "KNOWN", "");
        assertEquals(List.of(new TradingCard("Blue Tit Card", 635304), new TradingCard("Blue Tit Card", 1)), trade.cards());
        assertEquals(CardRarity.ULTRA_RARE, trade.rarity());
        assertEquals("KNOWN", trade.reward(RewardType.EGG));
        assertEquals("mctcg:card_ultra_rare_blue_tit", trade.picture());
        assertEquals(List.of(), warnings);
    }

    @Test
    public void thePictureDependsOnTheRarityUnlessItIsSet() {
        List<String> card = List.of("Blue Tit Card:635304");
        assertEquals("mctcg:card_blue_tit", create(card, "common", "KNOWN", "", "").picture());
        assertEquals("mctcg:card_rare_blue_tit", create(card, "rare", "KNOWN", "", "").picture());
        assertEquals("mctcg:other", create(card, "rare", "KNOWN", "", "mctcg:other").picture());
    }

    @Test
    public void anEggIsOptional() {
        assertNull(create(List.of("Blue Tit Card:635304"), "common", "KNOWN", "", "mctcg:other").reward(RewardType.EGG));
        assertEquals(List.of(), warnings);
    }

    @Test
    public void anUnknownEggIsLeftOutWithAWarning() {
        CardTrade trade = create(List.of("Blue Tit Card:635304"), "common", "KNOWN", "UNKNOWN", "");
        assertEquals("KNOWN", trade.reward(RewardType.HEAD));
        assertNull(trade.reward(RewardType.EGG));
        assertEquals(1, warnings.size());
    }

    @Test
    public void entriesThatCantWorkAreSkippedWithAWarning() {
        assertNull(create(List.of("Blue Tit Card"), "common", "KNOWN", "", ""));
        assertNull(create(List.of("Blue Tit Card:635304"), "epic", "KNOWN", "", ""));
        assertNull(create(List.of("Blue Tit Card:635304"), "common", "UNKNOWN", "", ""));
        assertEquals(6, warnings.size());
    }

    @Test
    public void cardsNeedANameAndANumber() {
        assertEquals("Tadpole Card:635006", TradingCard.parse(" Tadpole Card : 635006 ").signature());
        assertNull(TradingCard.parse("635006"));
        assertNull(TradingCard.parse(":635006"));
        assertNull(TradingCard.parse("Tadpole Card:fish"));
        assertNull(TradingCard.parse("Tadpole Card:0"));
    }

    @Test
    public void pricesFallBackFromMobToRarityToDefault() {
        CardTrade trade = create(List.of("Blue Tit Card:635304"), "rare", "KNOWN", "KNOWN", "");
        TradePrices defaults = new TradePrices((path, fallback) -> fallback);
        assertEquals(2, defaults.get(trade, RewardType.HEAD));
        assertEquals(4, defaults.get(trade, RewardType.EGG));
        assertEquals(2, defaults.cheapest(trade));

        Map<String, Integer> config = Map.of("card_trader.prices.rare.head", 7, "card_trader.prices.rare.egg", 8,
                "card_trader.prices.mobs.Blue Tit.egg", 3, "card_trader.prices.common.head", 1);
        TradePrices prices = new TradePrices(config::getOrDefault);
        assertEquals(7, prices.get(trade, RewardType.HEAD));
        assertEquals(3, prices.get(trade, RewardType.EGG));
        assertEquals(3, prices.cheapest(trade));
    }

    @Test
    public void pricesStayFromOneToNinetyNine() {
        CardTrade trade = create(List.of("Blue Tit Card:635304"), "rare", "KNOWN", "", "");
        assertEquals(1, new TradePrices((path, fallback) -> -5).get(trade, RewardType.HEAD));
        assertEquals(99, new TradePrices((path, fallback) -> 100).get(trade, RewardType.HEAD));
        assertEquals(9, new TradePrices((path, fallback) -> path.endsWith("egg") ? 1 : 9).cheapest(trade));
    }
}
