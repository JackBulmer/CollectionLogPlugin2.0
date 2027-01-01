package collectionlog.boxes;

import collectionlog.utils.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** /cl itembox: gives a player the Egg Box or Head Box without a ticket, or removes it. */
public class BoxAdminCommand {
    private static final String USAGE = "§cUsage: /cl itembox <head|egg> <add|remove> <player>";

    private final BoxManager boxManager;

    public BoxAdminCommand(BoxManager boxManager) {
        this.boxManager = boxManager;
    }

    /** args[0] = "itembox", args[1] = box, args[2] = action, args[3] = player */
    public boolean handle(CommandSender sender, String[] args) {
        BoxType box = args.length == 4 ? findBox(args[1]) : null;
        String action = args.length == 4 ? args[2].toLowerCase(Locale.ROOT) : "";
        if (box == null || !(action.equals("add") || action.equals("remove"))) {
            sender.sendMessage(USAGE);
            return true;
        }

        OfflinePlayer target = PlayerLookup.find(args[3]);
        if (target == null) {
            sender.sendMessage(PlayerLookup.notFoundMessage(args[3]));
            return true;
        }

        String name = target.getName() != null ? target.getName() : args[3];
        if (action.equals("add")) {
            boxManager.addByAdmin(sender, target.getUniqueId(), name, box);
        } else {
            boxManager.removeByAdmin(sender, target.getUniqueId(), name, box);
        }
        return true;
    }

    public List<String> onTabComplete(String[] args) {
        return switch (args.length) {
            case 2 -> filter(args[1], Arrays.stream(BoxType.values()).map(BoxType::getId).toList());
            case 3 -> filter(args[2], List.of("add", "remove"));
            case 4 -> filter(args[3], Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
            default -> List.of();
        };
    }

    private static List<String> filter(String typed, List<String> options) {
        String start = typed.toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(start)).toList();
    }

    private static BoxType findBox(String id) {
        return Arrays.stream(BoxType.values()).filter(box -> box.getId().equalsIgnoreCase(id)).findFirst().orElse(null);
    }
}
