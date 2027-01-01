package collectionlog.cardtrader;

import collectionlog.listeners.MobHeadDropListener;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;

/** Makes the heads and eggs, exactly like the ones mobs drop. */
class TradeRewards {
    private final MobHeadDropListener drops;

    TradeRewards(MobHeadDropListener drops) {
        this.drops = drops;
    }

    boolean exists(RewardType type, String name) {
        EntityType mob = findMob(name);
        if (type == RewardType.EGG) {
            return mob != null && MobHeadDropListener.SPAWN_EGG_MATERIALS.containsKey(mob);
        }
        return hasNormalHead(mob) || drops.hasCustomMobHead(name);
    }

    /** @return the head or egg, or null if HeadDatabase doesn't have the head (yet) */
    ItemStack create(CardTrade trade, RewardType type) {
        String name = trade.reward(type);
        if (name == null) {
            return null;
        }
        EntityType mob = findMob(name);
        if (type == RewardType.EGG) {
            return mob == null ? null : drops.getSpawnEgg(mob);
        }
        return hasNormalHead(mob) ? drops.getMobHead(mob) : drops.getCustomMobHead(name);
    }

    private static boolean hasNormalHead(EntityType mob) {
        return mob != null && MobHeadDropListener.MOB_HEAD_IDS.containsKey(mob);
    }

    private static EntityType findMob(String name) {
        try {
            return EntityType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
