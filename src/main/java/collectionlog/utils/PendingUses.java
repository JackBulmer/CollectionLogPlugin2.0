package collectionlog.utils;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Counts item uses that have started but not finished, so one item can't be used twice while the
 * database is still saving the first use. Only call this from the main thread.
 */
public class PendingUses {
    private final Map<UUID, Integer> pending = new HashMap<>();

    /**
     * @param available how many of the item the player is carrying
     * @return false if every one of them is already being used
     */
    public boolean tryStart(UUID playerId, int available) {
        int started = pending.getOrDefault(playerId, 0);
        if (started >= available) {
            return false;
        }
        pending.put(playerId, started + 1);
        return true;
    }

    public void finish(UUID playerId) {
        pending.computeIfPresent(playerId, (id, started) -> started <= 1 ? null : started - 1);
    }
}
