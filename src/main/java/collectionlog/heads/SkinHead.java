package collectionlog.heads;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * A head made from a skin instead of from HeadDatabase.
 *
 * @param name    shown to players, such as "Enderling Head"
 * @param texture the code at the end of a textures.minecraft.net address
 */
public record SkinHead(String name, String texture) {
    private static final Pattern TEXTURE = Pattern.compile("[0-9a-f]{32,64}");
    private static final String TEXTURE_ADDRESS = "https://textures.minecraft.net/texture/";

    public boolean isValid() {
        return !name.isBlank() && TEXTURE.matcher(texture).matches();
    }

    String getTextureAddress() {
        return TEXTURE_ADDRESS + texture;
    }

    /** Always the same for a head ID, or identical heads wouldn't stack. */
    static UUID getProfileId(String headId) {
        return UUID.nameUUIDFromBytes(("CollectionLog:" + headId).getBytes(StandardCharsets.UTF_8));
    }
}
