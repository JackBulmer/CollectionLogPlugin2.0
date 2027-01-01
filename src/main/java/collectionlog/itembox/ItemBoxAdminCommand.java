package collectionlog.itembox;

import collectionlog.CollectionLogPlugin;
import collectionlog.utils.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.sql.Connection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /cl randbox: lets a player open Random Item Boxes again before their 24 hours are over. */
public class ItemBoxAdminCommand {
    private static final String RESET = "reset";

    private final CollectionLogPlugin plugin;

    public ItemBoxAdminCommand(CollectionLogPlugin plugin) {
        this.plugin = plugin;
    }

    /** args[0] = "randbox", args[1] = "reset", args[2] = player */
    public boolean handle(CommandSender sender, String[] args) {
        if (args.length != 3 || !args[1].equalsIgnoreCase(RESET)) {
            sender.sendMessage("§cUsage: /cl randbox reset <player>");
            return true;
        }

        OfflinePlayer target = PlayerLookup.find(args[2]);
        if (target == null) {
            sender.sendMessage(PlayerLookup.notFoundMessage(args[2]));
            return true;
        }

        UUID playerId = target.getUniqueId();
        String name = target.getName() != null ? target.getName() : args[2];
        plugin.getAsyncTaskManager().runAsync(() -> {
            try (Connection conn = plugin.getDatabaseManager().getConnection()) {
                DailyLimitDAO.reset(conn, playerId);
                return true;
            }
        }).whenComplete((done, error) -> plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (error != null) {
                sender.sendMessage("§cSomething went wrong. The daily limit of " + name + " was not reset.");
                return;
            }
            sender.sendMessage("§aReset the Random Item Box daily limit of " + name + ".");
            Player online = plugin.getServer().getPlayer(playerId);
            if (online != null) {
                online.sendMessage("§aYour Random Item Box daily limit was reset. You can open more now!");
            }
        }));
        return true;
    }

    public List<String> onTabComplete(String[] args) {
        return switch (args.length) {
            case 2 -> filter(args[1], List.of(RESET));
            case 3 -> filter(args[2], Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
            default -> List.of();
        };
    }

    private static List<String> filter(String typed, List<String> options) {
        String start = typed.toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(start)).toList();
    }
}
