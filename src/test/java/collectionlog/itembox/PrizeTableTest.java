package collectionlog.itembox;

import collectionlog.itembox.PrizeTable.Prize;
import collectionlog.itembox.PrizeTable.TierSettings;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PrizeTableTest {
    private static final List<String> ITEMS =
            List.of("DIAMOND", "DIAMOND_SWORD", "IRON_SWORD", "RAW_IRON", "STONE", "DIRT");

    private final List<String> warnings = new ArrayList<>();

    @Test
    public void itemsGoInTheFirstTierThatMatches() {
        PrizeTable table = create(
                tier("Rare", 10, "DIAMOND*"),
                tier("Uncommon", 20, "*_SWORD", "raw_*"),
                tier("Common", 70));
        assertEquals(List.of("DIAMOND", "DIAMOND_SWORD"), items(table, 0));
        assertEquals(List.of("IRON_SWORD", "RAW_IRON"), items(table, 1));
        assertEquals(List.of("STONE", "DIRT"), items(table, 2));
        assertEquals(List.of(), warnings);
    }

    @Test
    public void aNameWithoutAStarMatchesOnlyThatItem() {
        assertEquals(List.of("DIAMOND"), items(create(tier("Rare", 10, "DIAMOND"), tier("Common", 90)), 0));
    }

    @Test
    public void everythingElseLeavesOutLowerTiersToo() {
        PrizeTable table = create(tier("Common", 90), tier("Rare", 10, "DIAMOND*"));
        assertEquals(List.of("IRON_SWORD", "RAW_IRON", "STONE", "DIRT"), items(table, 0));
        assertEquals(List.of("DIAMOND", "DIAMOND_SWORD"), items(table, 1));
    }

    @Test
    public void warnsAboutLinesThatDoNothing() {
        create(tier("Rare", 10, "DIAMOND", "DIAMNOD"), tier("Uncommon", 20, "DIAMOND"), tier("Common", 70));
        assertEquals(List.of(
                "'DIAMNOD' in Rare matches nothing",
                "'DIAMOND' in Uncommon only matches items that are already in a tier",
                "Uncommon has no items, so it can't be won"), warnings);
    }

    @Test
    public void picksTiersByTheirChance() {
        PrizeTable table = create(tier("Rare", 10, "DIAMOND"), tier("Nothing", 50, "MISSING"), tier("Common", 30));
        Map<String, Integer> wins = new HashMap<>();
        Random random = new Random(1);
        for (int i = 0; i < 100_000; i++) {
            wins.merge(table.pick(random).tier().name(), 1, Integer::sum);
        }
        // 10 and 30 out of 40, as the empty tier can't be won
        assertEquals(25_000, wins.get("Rare"), 1_000);
        assertEquals(75_000, wins.get("Common"), 1_000);
        assertEquals(2, wins.size());
    }

    @Test
    public void everyItemInATierIsEquallyLikely() {
        PrizeTable table = create(tier("Common", 100));
        Map<String, Integer> wins = new HashMap<>();
        Random random = new Random(1);
        for (int i = 0; i < 60_000; i++) {
            wins.merge(table.pick(random).item(), 1, Integer::sum);
        }
        assertEquals(ITEMS.size(), wins.size());
        wins.values().forEach(count -> assertEquals(10_000, count, 500));
    }

    @Test
    public void amountsStayBetweenMinAndMax() {
        PrizeTable table = create(new TierSettings("uncommon", "Uncommon", 1, 2, 4, false, List.of()));
        boolean[] seen = new boolean[5];
        Random random = new Random(1);
        for (int i = 0; i < 1_000; i++) {
            Prize prize = table.pick(random);
            assertTrue(prize.amount() >= 2 && prize.amount() <= 4);
            seen[prize.amount()] = true;
        }
        assertTrue(seen[2] && seen[3] && seen[4]);
    }

    @Test
    public void climbsFromTheBottomUpToTheWonTier() {
        PrizeTable table = create(
                tier("Jackpot", 1, "DIAMOND"),
                tier("Empty", 5, "MISSING"),
                tier("Rare", 10, "DIAMOND_SWORD"),
                tier("Off", 0, "STONE"),
                tier("Common", 70));
        assertEquals(List.of("Common"), climb(table, 4));
        assertEquals(List.of("Common", "Rare"), climb(table, 2));
        assertEquals(List.of("Common", "Rare", "Jackpot"), climb(table, 0));
    }

    @Test
    public void isEmptyWhenNothingCanBeWon() {
        assertTrue(create().isEmpty());
        assertTrue(create(tier("Common", 0)).isEmpty());
        assertFalse(create(tier("Common", 1)).isEmpty());
    }

    private PrizeTable create(TierSettings... tiers) {
        return PrizeTable.create(List.of(tiers), ITEMS, warnings::add);
    }

    private static TierSettings tier(String name, double chance, String... patterns) {
        return new TierSettings(name.toLowerCase(), name, chance, 1, 1, false, List.of(patterns));
    }

    private static List<String> climb(PrizeTable table, int tier) {
        return table.getClimbTo(table.getTiers().get(tier).settings()).stream().map(TierSettings::name).toList();
    }

    private static List<String> items(PrizeTable table, int tier) {
        return table.getTiers().get(tier).items();
    }
}
