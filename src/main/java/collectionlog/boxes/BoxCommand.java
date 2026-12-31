package collectionlog.boxes;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** /eggbox and /headbox open the box; adding "auto" switches automatic storing on or off. */
class BoxCommand implements TabExecutor {
    private static final String AUTO = "auto";

    private final BoxManager boxManager;
    private final BoxType box;

    BoxCommand(BoxManager boxManager, BoxType box) {
        this.boxManager = boxManager;
        this.box = box;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cThis command can only be used by players.");
        } else if (args.length == 0) {
            boxManager.open(player, box);
        } else if (args.length == 1 && args[0].equalsIgnoreCase(AUTO)) {
            boxManager.toggleAutoStore(player, box);
        } else {
            player.sendMessage("§cUsage: /" + box.getCommand() + " [" + AUTO + "]");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 && AUTO.startsWith(args[0].toLowerCase(Locale.ROOT)) ? List.of(AUTO) : List.of();
    }
}
