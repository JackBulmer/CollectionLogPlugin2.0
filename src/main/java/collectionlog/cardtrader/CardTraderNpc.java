package collectionlog.cardtrader;

import collectionlog.CollectionLogPlugin;
import io.lumine.mythic.bukkit.BukkitAPIHelper;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;

import java.util.logging.Level;

/** The MythicMobs mob that players click to trade. Only works when MythicMobs is installed. */
final class CardTraderNpc {
    private static final String DEFAULT_MOB = "fantasy_npc_librarian";

    private CardTraderNpc() {
    }

    static String getMobName(CollectionLogPlugin plugin) {
        return plugin.getConfig().getString("card_trader.mob", DEFAULT_MOB);
    }

    static boolean is(CollectionLogPlugin plugin, Entity entity) {
        if (!plugin.isMythicMobsAvailable()) {
            return false;
        }
        try {
            BukkitAPIHelper mythicMobs = MythicBukkit.inst().getAPIHelper();
            if (!mythicMobs.isMythicMob(entity)) {
                return false;
            }
            ActiveMob mob = (ActiveMob) mythicMobs.getMythicMobInstance(entity);
            return mob != null && mob.getType().getInternalName().equals(getMobName(plugin));
        } catch (Exception e) {
            return false; // MythicMobs is still starting or already stopping
        }
    }

    /** @return false if MythicMobs could not spawn it */
    static boolean spawn(CollectionLogPlugin plugin, Location location) {
        Entity spawned;
        try {
            spawned = MythicBukkit.inst().getAPIHelper().spawnMythicMob(getMobName(plugin), location);
        } catch (Exception e) {
            // An unknown name ends here too
            plugin.getLogger().log(Level.WARNING, "Could not spawn the card trader " + getMobName(plugin), e);
            return false;
        }
        if (spawned == null) {
            return false;
        }
        spawned.setInvulnerable(true);
        spawned.setPersistent(true);
        if (spawned instanceof Mob mob) {
            mob.setRemoveWhenFarAway(false);
        }
        return true;
    }

    /** @return how many were removed. Only finds them in parts of the world that are loaded */
    static int despawn(CollectionLogPlugin plugin) {
        int removed = 0;
        for (World world : plugin.getServer().getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (is(plugin, entity)) {
                    entity.remove();
                    removed++;
                }
            }
        }
        return removed;
    }
}
