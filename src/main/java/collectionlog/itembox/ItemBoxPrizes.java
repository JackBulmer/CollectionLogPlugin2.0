package collectionlog.itembox;

import collectionlog.CollectionLogPlugin;
import collectionlog.itembox.PrizeTable.Tier;
import collectionlog.itembox.PrizeTable.TierSettings;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

/** Loads the Random Item Box prizes from item_box.yml. */
public class ItemBoxPrizes {
    private static final String FILE_NAME = "item_box.yml";
    private static final int MAX_AMOUNT = 64;

    private final CollectionLogPlugin plugin;
    private PrizeTable table;

    public ItemBoxPrizes(CollectionLogPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    /** @return the prizes, or null if the file has never loaded properly */
    PrizeTable getTable() {
        return table;
    }

    /** @return false if the file has a mistake that stops it loading. The prizes from before are then kept */
    public boolean load() {
        File file = new File(plugin.getDataFolder(), FILE_NAME);
        if (!file.exists()) {
            plugin.saveResource(FILE_NAME, false);
        }

        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not read " + FILE_NAME, e);
            return false;
        }

        PrizeTable loaded = PrizeTable.create(readTiers(config.getConfigurationSection("tiers")), getPossiblePrizes(), this::warn);
        if (loaded.isEmpty()) {
            plugin.getLogger().severe(FILE_NAME + " has no prizes that can be won");
            return false;
        }
        table = loaded;
        for (Tier tier : table.getTiers()) {
            plugin.getLogger().info("Random Item Box: " + tier.settings().name() + " has " + tier.items().size() + " items");
        }
        return true;
    }

    private List<TierSettings> readTiers(ConfigurationSection tiers) {
        List<TierSettings> settings = new ArrayList<>();
        if (tiers == null) {
            return settings;
        }
        for (String key : tiers.getKeys(false)) {
            ConfigurationSection tier = tiers.getConfigurationSection(key);
            if (tier == null) {
                warn("'" + key + "' is not a tier");
                continue;
            }
            int min = tier.getInt("min", 1);
            int max = tier.getInt("max", min);
            if (min < 1 || max < min || max > MAX_AMOUNT) {
                warn("the amounts of '" + key + "' must be between 1 and " + MAX_AMOUNT + ", with min no higher than max");
                min = Math.clamp(min, 1, MAX_AMOUNT);
                max = Math.clamp(max, min, MAX_AMOUNT);
            }
            settings.add(new TierSettings(key, tier.getString("name", key), tier.getDouble("chance"), min, max,
                    tier.getBoolean("announce"), readPatterns(tier)));
        }
        return settings;
    }

    private static List<String> readPatterns(ConfigurationSection tier) {
        String items = tier.isList("items")
                ? String.join(" ", tier.getStringList("items"))
                : tier.getString("items", "");
        return items.isBlank() ? List.of() : List.of(items.trim().split("\\s+"));
    }

    private List<String> getPossiblePrizes() {
        List<String> prizes = new ArrayList<>();
        for (String name : plugin.getCollectionLoader().getCollectionsJsonItems()) {
            Material material = Material.getMaterial(name);
            if (material != null && material.isItem() && !material.isAir()) {
                prizes.add(name);
            } else {
                plugin.getLogger().warning("Random Item Box: " + name + " in collections.json is not an item, so it can't be won");
            }
        }
        return prizes;
    }

    private void warn(String problem) {
        plugin.getLogger().warning(FILE_NAME + ": " + problem);
    }
}
