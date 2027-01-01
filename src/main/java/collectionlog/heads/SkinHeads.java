package collectionlog.heads;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.net.MalformedURLException;
import java.net.URI;
import java.util.Map;

/** Every head made from a skin, by head ID, for the drops as well as the menus. */
public final class SkinHeads {
    /** Not shown anywhere, but part of the item, so it must never change either. */
    private static final String PROFILE_NAME = "CollectionLog";

    private static volatile Map<String, SkinHead> heads = Map.of();

    private SkinHeads() {
    }

    public static void setAll(Map<String, SkinHead> newHeads) {
        heads = Map.copyOf(newHeads);
    }

    /** @return the head, or null if this isn't the ID of a head made from a skin */
    public static SkinHead get(String headId) {
        return heads.get(headId);
    }

    /** @return the item without a name or tags, or null if this isn't the ID of a head made from a skin */
    public static ItemStack createItem(String headId) {
        SkinHead head = get(headId);
        if (head == null) {
            return null;
        }

        PlayerProfile profile = Bukkit.createPlayerProfile(SkinHead.getProfileId(headId), PROFILE_NAME);
        PlayerTextures textures = profile.getTextures();
        try {
            textures.setSkin(URI.create(head.getTextureAddress()).toURL());
        } catch (MalformedURLException e) {
            throw new IllegalStateException("Invalid skin for " + headId, e);
        }
        profile.setTextures(textures);

        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        if (item.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwnerProfile(profile);
            item.setItemMeta(meta);
        }
        return item;
    }
}
