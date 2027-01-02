package collectionlog.boxes;

import collectionlog.CollectionLogPlugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Lets other plugins use what players have in their boxes. They may call this by name, so keep the names and
 * parameters the same.
 *
 * <p>Call it on the main thread. The database has its own thread, so the answer comes later, also on the main
 * thread. If something goes wrong the answer is an exception, and nothing was changed.</p>
 *
 * <p>A box is "egg", "head", "fish" or "tcg". An item is its name and custom model data, such as
 * "Pond Minnow:1001", or its ServerManager ID for bait and card packs. The same item made by another plugin
 * doesn't stack with it, so it is counted apart, with # and the maker at the end: "Pond Minnow:1001#servermanager".</p>
 *
 * <p>A box removed by an admin still counts, because players may take their items out.</p>
 */
public final class BoxAccess {
    private BoxAccess() {
    }

    /** How many of each item the player has in the box. Items they have none of are left out. */
    public static CompletableFuture<Map<String, Long>> getAmounts(UUID playerId, String boxId) {
        return use(boxId, (boxes, box) -> boxes.getAmounts(playerId, box));
    }

    /** Takes up to this many of one item. Only use as many as the answer says: that many were really taken. */
    public static CompletableFuture<Integer> take(UUID playerId, String boxId, String item, int amount) {
        return use(boxId, (boxes, box) -> amount < 1
                ? CompletableFuture.completedFuture(0)
                : boxes.takeForPlugin(playerId, box, item, amount));
    }

    /** Puts back items that were taken with {@link #take}. Also works when the player has left. */
    public static CompletableFuture<Void> putBack(UUID playerId, String boxId, String item, int amount) {
        return use(boxId, (boxes, box) -> amount < 1
                ? CompletableFuture.completedFuture(null)
                : boxes.putBackForPlugin(playerId, box, item, amount));
    }

    @FunctionalInterface
    private interface Request<T> {
        CompletableFuture<T> send(BoxManager boxes, BoxType box);
    }

    private static <T> CompletableFuture<T> use(String boxId, Request<T> request) {
        BoxType box = BoxType.find(boxId);
        if (box == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("There is no box called " + boxId));
        }
        CollectionLogPlugin plugin = JavaPlugin.getPlugin(CollectionLogPlugin.class);
        if (!plugin.isEnabled() || plugin.getBoxManager() == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("The boxes are not available"));
        }
        return request.send(plugin.getBoxManager(), box);
    }
}
