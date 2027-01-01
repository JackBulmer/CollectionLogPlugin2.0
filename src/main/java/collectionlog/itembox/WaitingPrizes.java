package collectionlog.itembox;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * The prize each player has won but not been given yet, at most one each.
 *
 * <p>It is kept on the player, which the server saves in the same file as their inventory. So
 * whatever happens, even a crash, the saved player has either the box, the waiting prize or the item:
 * never two of them, and never none. It also survives dying and leaving.</p>
 */
final class WaitingPrizes {
    private final NamespacedKey key;

    WaitingPrizes(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "waiting_item_box_prize");
    }

    void set(Player player, WonPrize prize) {
        player.getPersistentDataContainer().set(key, PersistentDataType.STRING, prize.toText());
    }

    /** @return the waiting prize, or null if there isn't one */
    WonPrize get(Player player) {
        String text = player.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return text == null ? null : WonPrize.fromText(text);
    }

    void remove(Player player) {
        player.getPersistentDataContainer().remove(key);
    }
}
