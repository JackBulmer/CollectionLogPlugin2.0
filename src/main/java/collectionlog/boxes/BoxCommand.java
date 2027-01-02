package collectionlog.boxes;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * Opens a box, such as /eggbox. Adding "auto" switches automatic storing on or off. A box with more than one
 * switch also needs to know which: /fishcooler auto bait.
 */
class BoxCommand implements TabExecutor {
    static final String AUTO = "auto";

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
        } else {
            AutoStore autoStore = findAutoStore(args);
            if (autoStore != null) {
                boxManager.toggleAutoStore(player, autoStore);
            } else {
                player.sendMessage("§cUsage: /" + box.getCommand() + " [" + AUTO + (hasOneSwitch()
                        ? "" : " <" + String.join("|", getSwitchWords()) + ">") + "]");
            }
        }
        return true;
    }

    /** @return the switch to change, or null if the command is wrong */
    private AutoStore findAutoStore(String[] args) {
        List<AutoStore> switches = AutoStore.of(box);
        if (!args[0].equalsIgnoreCase(AUTO) || args.length != (hasOneSwitch() ? 1 : 2)) {
            return null;
        }
        return hasOneSwitch() ? switches.getFirst() : switches.stream()
                .filter(autoStore -> autoStore.getCommandWord().equalsIgnoreCase(args[1])).findFirst().orElse(null);
    }

    private boolean hasOneSwitch() {
        return AutoStore.of(box).size() == 1;
    }

    private List<String> getSwitchWords() {
        return AutoStore.of(box).stream().map(AutoStore::getCommandWord).toList();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = args.length == 1 ? List.of(AUTO)
                : args.length == 2 && !hasOneSwitch() && args[0].equalsIgnoreCase(AUTO) ? getSwitchWords() : List.of();
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.startsWith(typed)).toList();
    }
}
