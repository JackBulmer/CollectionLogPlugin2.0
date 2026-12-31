package collectionlog.boxes;

import collectionlog.CollectionLogPlugin;
import collectionlog.listeners.MobHeadDropListener;
import collectionlog.utils.CollectedItemTracker;
import org.bukkit.command.PluginCommand;

/** Sets up the Egg Box and Head Box. */
public final class Boxes {
    private Boxes() {
    }

    public static BoxManager register(CollectionLogPlugin plugin, MobHeadDropListener mobHeads) {
        BoxManager boxManager = new BoxManager(plugin);
        CollectedItemTracker itemTracker = new CollectedItemTracker(plugin);
        BoxItemChecker itemChecker = new BoxItemChecker(plugin, itemTracker, mobHeads);

        plugin.getServer().getPluginManager().registerEvents(new BoxGUI(boxManager, itemChecker), plugin);
        plugin.getServer().getPluginManager().registerEvents(new BoxTicketListener(plugin, boxManager), plugin);
        new BoxPickupListener(plugin, boxManager, itemChecker, itemTracker).register();

        for (BoxType box : BoxType.values()) {
            PluginCommand command = plugin.getCommand(box.getCommand());
            if (command != null) {
                command.setExecutor(new BoxCommand(boxManager, box));
            } else {
                plugin.getLogger().warning("Command '" + box.getCommand() + "' not found in plugin.yml!");
            }
        }
        return boxManager;
    }
}
