package collectionlog.utils;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** Finds players by name for admin commands, whether or not they are online. */
public final class PlayerLookup {
    private PlayerLookup() {
    }

    /**
     * Only finds names the server already knows: looking up any other name would make the server wait
     * on the web.
     *
     * @return the player, or null if the server doesn't know the name
     */
    public static OfflinePlayer find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        return online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
    }

    public static String notFoundMessage(String name) {
        return "§cPlayer not found: " + name + ". Offline players must have joined recently.";
    }
}
