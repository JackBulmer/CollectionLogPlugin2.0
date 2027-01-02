package collectionlog.boxes;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BoxTabTest {
    @Test
    public void onlyTheNewBoxesHaveTabs() {
        assertEquals(BoxLayout.WITHOUT_TABS, BoxLayout.of(BoxType.EGG));
        assertEquals(BoxLayout.WITHOUT_TABS, BoxLayout.of(BoxType.HEAD));
        assertEquals(6, BoxTab.of(BoxType.FISH).size());
        assertEquals(4, BoxTab.of(BoxType.TCG).size());
    }

    @Test
    public void slotsWithTabs() {
        BoxLayout layout = BoxLayout.WITH_TABS;
        assertEquals(40, layout.getItemsPerPage());
        assertEquals(1, layout.getItemSlot(0));
        assertEquals(10, layout.getItemSlot(8));
        assertEquals(44, layout.getItemSlot(39));
        assertEquals(52, layout.getPreviousSlot());
        assertEquals(List.of(0, 9, 18, 27, 36, 45), IntStream.range(0, 6).mapToObj(BoxLayout::getTabSlot).toList());
        assertEquals(5, layout.getTab(45));
        assertEquals(-1, layout.getTab(1));
    }

    @Test
    public void slotsWithoutTabs() {
        BoxLayout layout = BoxLayout.WITHOUT_TABS;
        assertEquals(45, layout.getItemsPerPage());
        assertEquals(0, layout.getItemSlot(0));
        assertEquals(44, layout.getItemSlot(44));
        assertEquals(45, layout.getPreviousSlot());
        assertEquals(-1, layout.getTab(0));
    }

    @Test
    public void everySlotLeadsBackToItsPlace() {
        for (BoxLayout layout : BoxLayout.values()) {
            for (int place = 0; place < layout.getItemsPerPage(); place++) {
                assertEquals(place, layout.getPlace(layout.getItemSlot(place)));
            }
            for (int slot = 45; slot < BoxLayout.SIZE; slot++) {
                assertEquals(-1, layout.getPlace(slot));
            }
        }
        assertEquals(-1, BoxLayout.WITH_TABS.getPlace(9));
    }

    @Test
    public void pages() {
        assertEquals(1, BoxLayout.WITH_TABS.getPageCount(0));
        assertEquals(1, BoxLayout.WITH_TABS.getPageCount(40));
        assertEquals(2, BoxLayout.WITH_TABS.getPageCount(41));
    }

    @Test
    public void typesGoOnTheTabOfTheirRarity() {
        assertEquals(BoxTab.FISH_MYTHICAL, BoxTab.find(BoxType.FISH, "Sus Fish:1035", "MYTHICAL"));
        assertEquals(BoxTab.CARDS_ULTRA_RARE, BoxTab.find(BoxType.TCG, "Wither Card:635205", "ULTRA_RARE"));
        assertEquals(BoxTab.BAIT, BoxTab.find(BoxType.FISH, "guild_shop:rare_bait", null));
        assertEquals(BoxTab.PACKS, BoxTab.find(BoxType.TCG, "mctcg:card_pack#servermanager", null));
        assertEquals(BoxTab.EGGS, BoxTab.find(BoxType.EGG, "COW_SPAWN_EGG", null));
        // So nothing can get lost
        assertEquals(BoxTab.FISH_COMMON, BoxTab.find(BoxType.FISH, "Old Fish:1", null));
    }

    @Test
    public void everyFishAndCardHasATab() {
        checkRarities("jb_fishing_plus", Set.of("COMMON", "UNCOMMON", "RARE", "LEGENDARY", "MYTHICAL"));
        Set<String> cards = checkRarities("tcg", Set.of("COMMON", "RARE", "ULTRA_RARE"));
        assertTrue(cards.containsAll(List.of("Tadpole Card:635006", "Tadpole Card:635059")));
    }

    @Test
    public void savedKeys() {
        String key = StoredKey.withMaker("Eel:1029", "servermanager");
        assertEquals("Eel:1029", StoredKey.getType(key));
        assertEquals("Eel:1029", StoredKey.getType("Eel:1029"));
        assertEquals(1029, StoredKey.getModelData(key));
        assertEquals(-1, StoredKey.getModelData("COW_SPAWN_EGG"));
    }

    @Test
    public void switches() {
        assertEquals(List.of(AutoStore.FISH, AutoStore.BAIT), AutoStore.of(BoxType.FISH));
        for (BoxType box : BoxType.values()) {
            assertEquals(1, AutoStore.of(box).getFirst().getValue());
        }
        assertTrue(AutoStore.PACKS.isOnIn(3) && AutoStore.PACKS.isOnIn(2) && !AutoStore.PACKS.isOnIn(1));
        assertEquals("/eggbox auto", AutoStore.EGGS.getCommand());
        assertEquals("/tcgbinder auto packs", AutoStore.PACKS.getCommand());
        assertEquals("Bait you pick up goes into your inventory.", AutoStore.BAIT.describe(false));
    }

    @Test
    public void extraItemsAddedToACollectionLaterAreNotShownTwice() {
        assertTrue(ExtraItem.COMMON_BAIT.isEntry("Common Bait:770908"));
        assertNull(ExtraItem.find(BoxType.TCG, "guild_shop:common_bait"));
    }

    private static Set<String> checkRarities(String collection, Set<String> known) {
        Set<String> entries = new HashSet<>();
        JsonElement file = JsonParser.parseReader(new InputStreamReader(BoxTabTest.class.getResourceAsStream(
                "/special_collections/" + collection + ".json"), StandardCharsets.UTF_8));
        for (JsonElement element : file.getAsJsonArray()) {
            JsonObject entry = element.getAsJsonObject();
            assertTrue(entry.toString(), known.contains(entry.get("rarity").getAsString()));
            String signature = entry.get("name").getAsString() + ":" + entry.get("customModelData").getAsInt();
            assertTrue(signature, entries.add(signature));
        }
        return entries;
    }
}
