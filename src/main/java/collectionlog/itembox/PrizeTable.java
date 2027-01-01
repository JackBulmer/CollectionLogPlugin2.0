package collectionlog.itembox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/** Sorts items into tiers, and picks random prizes from them. */
final class PrizeTable {
    /**
     * @param key      the tier's name in item_box.yml, which also names its pictures
     * @param chance   compared with the other tiers' chances, so they don't have to add up to 100
     * @param patterns item names, where a star means "anything". Empty means every item no other tier has
     */
    record TierSettings(String key, String name, double chance, int min, int max, boolean announce, List<String> patterns) {
        boolean takesEverythingElse() {
            return patterns.isEmpty();
        }
    }

    record Tier(TierSettings settings, List<String> items) {
    }

    /** @param amount may be more than the item's normal stack size */
    record Prize(TierSettings tier, String item, int amount) {
    }

    private final List<Tier> tiers;

    private PrizeTable(List<Tier> tiers) {
        this.tiers = tiers;
    }

    /**
     * Each item goes in the first tier that matches it, from the top down.
     *
     * @param warn told about anything that looks like a mistake
     */
    static PrizeTable create(List<TierSettings> settings, Collection<String> allItems, Consumer<String> warn) {
        Set<String> unused = new LinkedHashSet<>(allItems);
        List<List<String>> itemsByTier = new ArrayList<>();
        for (TierSettings tier : settings) {
            List<String> items = new ArrayList<>();
            for (String pattern : tier.patterns()) {
                Pattern regex = toRegex(pattern);
                List<String> matches = allItems.stream().filter(item -> regex.matcher(item).matches()).toList();
                List<String> free = matches.stream().filter(unused::contains).distinct().toList();
                if (matches.isEmpty()) {
                    warn.accept("'" + pattern + "' in " + tier.name() + " matches nothing");
                } else if (free.isEmpty()) {
                    warn.accept("'" + pattern + "' in " + tier.name() + " only matches items that are already in a tier");
                }
                items.addAll(free);
                free.forEach(unused::remove);
            }
            itemsByTier.add(items);
        }

        List<Tier> tiers = new ArrayList<>();
        for (int i = 0; i < settings.size(); i++) {
            TierSettings tier = settings.get(i);
            List<String> items = itemsByTier.get(i);
            if (tier.takesEverythingElse()) {
                items.addAll(unused);
                unused.clear();
            }
            if (items.isEmpty()) {
                warn.accept(tier.name() + " has no items, so it can't be won");
            }
            tiers.add(new Tier(tier, List.copyOf(items)));
        }
        return new PrizeTable(List.copyOf(tiers));
    }

    private static Pattern toRegex(String pattern) {
        return Pattern.compile(Pattern.quote(pattern).replace("*", "\\E.*\\Q"), Pattern.CASE_INSENSITIVE);
    }

    List<Tier> getTiers() {
        return tiers;
    }

    boolean isEmpty() {
        return getTotalChance() <= 0;
    }

    /** Picks a tier by its chance, then any item in it. Don't call this when {@link #isEmpty()}. */
    Prize pick(RandomGenerator random) {
        List<Tier> winnable = tiers.stream().filter(PrizeTable::canBeWon).toList();
        double roll = random.nextDouble() * getTotalChance();
        Tier picked = winnable.getLast();
        for (Tier tier : winnable) {
            roll -= tier.settings().chance();
            if (roll < 0) {
                picked = tier;
                break;
            }
        }
        TierSettings settings = picked.settings();
        String item = picked.items().get(random.nextInt(picked.items().size()));
        return new Prize(settings, item, random.nextInt(settings.min(), settings.max() + 1));
    }

    /** @return the tiers that can be won, from the bottom of the file up to this one */
    List<TierSettings> getClimbTo(TierSettings tier) {
        List<TierSettings> climb = new ArrayList<>();
        for (Tier next : tiers.reversed()) {
            if (canBeWon(next)) {
                climb.add(next.settings());
            }
            if (next.settings().equals(tier)) {
                break;
            }
        }
        return climb;
    }

    private double getTotalChance() {
        return tiers.stream().filter(PrizeTable::canBeWon).mapToDouble(tier -> tier.settings().chance()).sum();
    }

    private static boolean canBeWon(Tier tier) {
        return tier.settings().chance() > 0 && !tier.items().isEmpty();
    }
}
