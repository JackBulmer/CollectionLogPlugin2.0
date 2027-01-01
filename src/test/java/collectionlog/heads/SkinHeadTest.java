package collectionlog.heads;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class SkinHeadTest {
    @Test
    public void aHeadAlwaysHasTheSameProfile() {
        // Must never change, or new heads stop stacking with the ones players already have
        assertEquals(UUID.fromString("1d8e0fb0-82d5-3cf0-9886-a9a1ef36bc92"), SkinHead.getProfileId("jb_enderling"));
        assertNotEquals(SkinHead.getProfileId("jb_sculk_crabby"), SkinHead.getProfileId("jb_sculked_crustacean"));
    }

    @Test
    public void checksTheNameAndTexture() {
        assertTrue(new SkinHead("Head", "a".repeat(62)).isValid());
        assertFalse(new SkinHead("", "a".repeat(64)).isValid());
        assertFalse(new SkinHead("Head", "").isValid());
        assertFalse(new SkinHead("Head", "https://textures.minecraft.net/texture/" + "a".repeat(64)).isValid());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void everyBundledSkinIsValidDropsAndCountsForTheCollection() throws IOException {
        Map<String, Map<String, ?>> heads;
        JsonObject collection;
        try (InputStream yml = getClass().getResourceAsStream("/custom_mob_heads.yml");
             InputStream json = getClass().getResourceAsStream("/special_collections/mob_heads.json")) {
            heads = new Yaml().load(yml);
            collection = new Gson().fromJson(new InputStreamReader(json, StandardCharsets.UTF_8), JsonObject.class)
                    .getAsJsonObject("custom");
        }

        assertFalse(heads.get("skins").isEmpty());
        heads.get("skins").forEach((id, value) -> {
            Map<String, String> skin = (Map<String, String>) value;
            assertTrue(id, new SkinHead(skin.get("name"), skin.get("texture")).isValid());
            assertTrue(id + " has no mob", heads.get("custom_mobs").containsValue(id));
            assertEquals(skin.get("name"), collection.get("MYTHIC:" + id).getAsString());
        });
    }
}
