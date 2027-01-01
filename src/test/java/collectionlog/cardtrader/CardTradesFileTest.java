package collectionlog.cardtrader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Checks the card_trades.yml that comes with the plugin against its other files. */
public class CardTradesFileTest {
    /** Cards from this number on are newer than tcg.json. */
    private static final int FIRST_NEW_CARD = 635300;

    private final List<String> warnings = new ArrayList<>();
    private final List<CardTrade> trades = load();

    @Test
    public void everyEntryWorks() {
        assertEquals(List.of(), warnings);
        assertEquals(119, trades.size());
    }

    @Test
    public void olderCardsAreTheSameAsInTheCollection() {
        Set<String> collection = new HashSet<>();
        for (JsonElement card : json("special_collections/tcg.json").getAsJsonArray()) {
            JsonObject object = card.getAsJsonObject();
            collection.add(object.get("name").getAsString() + ":" + object.get("customModelData").getAsInt()
                    + ":" + object.get("rarity").getAsString());
        }
        for (CardTrade trade : trades) {
            TradingCard card = trade.mainCard();
            if (card.modelData() < FIRST_NEW_CARD) {
                assertTrue(card.signature(), collection.contains(card.signature() + ":" + trade.rarity()));
            }
        }
    }

    @Test
    public void noCardIsUsedTwiceAndBossesAndFishAreLeftOut() {
        Set<Integer> cards = new HashSet<>();
        for (CardTrade trade : trades) {
            for (TradingCard card : trade.cards()) {
                assertTrue(card.signature(), cards.add(card.modelData()));
            }
        }
        // Alex, Moobloom, Steve, Warden, Wither, the fish Tadpole and the new bosses
        for (int card : new int[]{635001, 635002, 635003, 635204, 635205, 635059, 635380, 635381, 635382, 635383, 635384}) {
            assertFalse(cards.contains(card));
        }
        assertTrue(cards.stream().noneMatch(card -> card >= 635045 && card <= 635080));
    }

    @Test
    public void bothSheepCardsCountForTheCommonPrice() {
        CardTrade sheep = trades.stream().filter(trade -> trade.mob().equals("Sheep")).findFirst().orElseThrow();
        assertEquals(List.of(new TradingCard("Sheep Card", 635034), new TradingCard("Sheep Card", 635203)), sheep.cards());
        assertEquals(CardRarity.COMMON, sheep.rarity());
    }

    private List<CardTrade> load() {
        JsonObject mobHeads = json("special_collections/mob_heads.json").getAsJsonObject();
        Set<String> heads = new HashSet<>(mobHeads.getAsJsonObject("custom").keySet());
        mobHeads.getAsJsonArray("vanilla").forEach(head -> heads.add(head.getAsString()));
        heads.addAll(yaml("custom_mob_heads.yml", "custom_mobs").keySet());
        JsonArray eggList = json("special_collections/spawn_eggs.json").getAsJsonArray();
        Set<String> eggs = new HashSet<>();
        eggList.forEach(egg -> eggs.add(egg.getAsString()));

        List<CardTrade> loaded = new ArrayList<>();
        yaml("card_trades.yml", "trades").forEach((mob, value) -> {
            Map<?, ?> settings = (Map<?, ?>) value;
            Object card = settings.get("card");
            List<String> cards = card instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of(String.valueOf(card));
            loaded.add(CardTrade.create(new CardTrade.Entry(mob, cards, text(settings, "rarity"), text(settings, "head"),
                            text(settings, "egg"), text(settings, "picture")),
                    (type, name) -> type == RewardType.HEAD ? heads.contains(name) : eggs.contains(name + "_SPAWN_EGG"),
                    warnings::add));
        });
        return loaded;
    }

    private static String text(Map<?, ?> settings, String key) {
        Object value = settings.get(key);
        return value == null ? "" : value.toString();
    }

    private static JsonElement json(String file) {
        return JsonParser.parseReader(open(file));
    }

    private static Map<String, Object> yaml(String file, String section) {
        Map<String, Map<String, Object>> content = new Yaml().load(open(file));
        return content.get(section);
    }

    private static Reader open(String file) {
        return new InputStreamReader(CardTradesFileTest.class.getClassLoader().getResourceAsStream(file), StandardCharsets.UTF_8);
    }
}
