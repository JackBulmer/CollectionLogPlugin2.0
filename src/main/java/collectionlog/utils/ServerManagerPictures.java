package collectionlog.utils;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.Map;

/**
 * Asks ServerManager for its items and menu pictures, by calling its methods by name. Every method gives
 * null or nothing when ServerManager is missing, too old or doesn't know the item.
 */
public final class ServerManagerPictures {
    public static final String PLUGIN = "ServerManager";

    private static final String MENU_PICTURES = "Server.Manager.serverManager.CustomItemManager.MenuPictures";

    private ServerManagerPictures() {
    }

    /** @param fullId such as mctcg:card_cow */
    public static ItemStack createItem(String fullId) {
        return call("createItem", String.class, fullId, ItemStack.class);
    }

    /** A dark shape of a fish or card, for something the player doesn't have. */
    public static NamespacedKey shadowPicture(String fullId) {
        return call("shadowPicture", String.class, fullId, NamespacedKey.class);
    }

    public static NamespacedKey bigPicture(ItemStack item) {
        return call("bigPicture", ItemStack.class, item, NamespacedKey.class);
    }

    /** @return the full IDs of all items in a folder, such as fish, by their custom model data */
    public static Map<Integer, String> findIds(String folder) {
        Map<Integer, String> ids = new HashMap<>();
        Plugin serverManager = getServerManager();
        if (serverManager == null) {
            return ids;
        }
        try {
            Object items = get(get(serverManager, "getCustomItemManager"), "getItemRegistry");
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) get(items, "getAllItems")).entrySet()) {
                String id = (String) entry.getKey();
                if (id.startsWith(folder + ":")) {
                    ids.put((Integer) get(entry.getValue(), "getCustomModelData"), id);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            serverManager.getLogger().warning("CollectionLogPlugin could not read the list of items: " + e);
        }
        return ids;
    }

    private static Object get(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static Plugin getServerManager() {
        Plugin serverManager = Bukkit.getPluginManager().getPlugin(PLUGIN);
        return serverManager != null && serverManager.isEnabled() ? serverManager : null;
    }

    private static <A, R> R call(String method, Class<A> argumentType, A argument, Class<R> resultType) {
        Plugin serverManager = getServerManager();
        if (serverManager == null) {
            return null;
        }
        try {
            Class<?> pictures = Class.forName(MENU_PICTURES, true, serverManager.getClass().getClassLoader());
            return resultType.cast(pictures.getMethod(method, argumentType).invoke(null, argument));
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException e) {
            return null; // An older ServerManager
        } catch (InvocationTargetException e) {
            serverManager.getLogger().warning("MenuPictures." + method + " failed: " + e.getCause());
            return null;
        }
    }
}
