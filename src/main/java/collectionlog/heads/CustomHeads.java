package collectionlog.heads;

import java.util.HashMap;
import java.util.Map;

/**
 * What custom_mob_heads.yml says.
 *
 * @param mobs  MythicMobs names to head IDs: either a HeadDatabase ID or one from skins
 * @param skins head IDs to heads made from a skin
 */
public record CustomHeads(Map<String, String> mobs, Map<String, SkinHead> skins) {
    /**
     * Adds the plugin's own skin heads, and the mobs that drop them, for servers whose file is older than
     * those heads. Anything the server has set itself is kept, and older heads it removed stay removed.
     */
    public CustomHeads withMissingSkins(CustomHeads plugin) {
        Map<String, SkinHead> allSkins = new HashMap<>(plugin.skins);
        allSkins.putAll(skins);

        Map<String, String> allMobs = new HashMap<>(mobs);
        plugin.mobs.forEach((mob, headId) -> {
            if (plugin.skins.containsKey(headId)) {
                allMobs.putIfAbsent(mob, headId);
            }
        });
        return new CustomHeads(Map.copyOf(allMobs), Map.copyOf(allSkins));
    }
}
