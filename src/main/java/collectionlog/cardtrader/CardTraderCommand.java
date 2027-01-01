package collectionlog.cardtrader;

import collectionlog.CollectionLogPlugin;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** /cl cardtrader: spawns the card trader where you stand, or removes it. */
public class CardTraderCommand {
    private static final List<String> ACTIONS = List.of("spawn", "despawn");

    private final CollectionLogPlugin plugin;

    public CardTraderCommand(CollectionLogPlugin plugin) {
        this.plugin = plugin;
    }

    /** args[0] = "cardtrader", args[1] = action */
    public boolean handle(CommandSender sender, String[] args) {
        String action = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (!ACTIONS.contains(action)) {
            sender.sendMessage("§cUsage: /cl cardtrader <spawn|despawn>");
            return true;
        }
        if (!plugin.isMythicMobsAvailable()) {
            sender.sendMessage("§cMythicMobs is not installed.");
            return true;
        }
        if (action.equals("despawn")) {
            sender.sendMessage("§aRemoved §e" + CardTraderNpc.despawn(plugin) + " §acard trader(s).");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cOnly players can use /cl cardtrader spawn.");
            return true;
        }
        sender.sendMessage(CardTraderNpc.spawn(plugin, player.getLocation())
                ? "§aSpawned the card trader."
                : "§cCould not spawn the MythicMobs mob '" + CardTraderNpc.getMobName(plugin) + "'. Check the server log.");
        return true;
    }

    public List<String> onTabComplete(String[] args) {
        if (args.length != 2) {
            return List.of();
        }
        return ACTIONS.stream().filter(action -> action.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
    }
}
