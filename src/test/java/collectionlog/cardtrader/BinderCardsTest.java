package collectionlog.cardtrader;

import collectionlog.cardtrader.BinderCards.Take;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class BinderCardsTest {
    private static final CardTrade SHEEP = trade(new TradingCard("Sheep Card", 635034), new TradingCard("Sheep Card", 635203));
    private static final CardTrade TADPOLE = trade(new TradingCard("Tadpole Card", 635006));

    private static CardTrade trade(TradingCard... cards) {
        return new CardTrade("Mob", List.of(cards), CardRarity.COMMON, "HEAD", null, "mctcg:card");
    }

    @Test
    public void countsOnlyTheCardsOfTheTrade() {
        BinderCards binder = new BinderCards(Map.of("Tadpole Card:635006", 3L, "Tadpole Card:635059", 9L, "mctcg:card_pack", 5L));
        assertEquals(3, binder.count(TADPOLE));
        assertEquals(0, binder.count(SHEEP));
        assertEquals(0, BinderCards.NONE.count(TADPOLE));
    }

    @Test
    public void takesTheFirstCardFirst() {
        BinderCards binder = new BinderCards(Map.of("Sheep Card:635203", 10L, "Sheep Card:635034", 3L));
        assertEquals(13, binder.count(SHEEP));
        assertEquals(List.of(new Take("Sheep Card:635034", 2)), binder.choose(SHEEP, 2));
        assertEquals(List.of(new Take("Sheep Card:635034", 3), new Take("Sheep Card:635203", 1)), binder.choose(SHEEP, 4));
    }

    @Test
    public void cardsFromAnotherPluginCountToo() {
        BinderCards binder = new BinderCards(Map.of("Tadpole Card:635006#plain", 2L, "Tadpole Card:635006", 1L));
        assertEquals(3, binder.count(TADPOLE));
        assertEquals(List.of(new Take("Tadpole Card:635006", 1), new Take("Tadpole Card:635006#plain", 1)), binder.choose(TADPOLE, 2));
    }

    @Test
    public void neverTakesMoreThanThereAre() {
        BinderCards binder = new BinderCards(Map.of("Tadpole Card:635006", 1L));
        assertEquals(List.of(new Take("Tadpole Card:635006", 1)), binder.choose(TADPOLE, 4));
        assertEquals(List.of(), binder.choose(TADPOLE, 0));
        assertEquals(Integer.MAX_VALUE, new BinderCards(Map.of("Tadpole Card:635006", Long.MAX_VALUE)).count(TADPOLE));
    }
}
