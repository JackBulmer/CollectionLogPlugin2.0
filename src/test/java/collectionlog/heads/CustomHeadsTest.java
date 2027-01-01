package collectionlog.heads;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;

public class CustomHeadsTest {
    private static final SkinHead ENDERLING = new SkinHead("Enderling Head", "a".repeat(64));
    private static final SkinHead OTHER = new SkinHead("My Enderling", "b".repeat(64));

    private static final CustomHeads PLUGIN = new CustomHeads(
            Map.of("nm_bison", "127453", "enderling", "jb_enderling", "empowered_enderling", "jb_enderling"),
            Map.of("jb_enderling", ENDERLING));

    @Test
    public void olderFileGetsTheNewHeads() {
        CustomHeads heads = new CustomHeads(Map.of("nm_lion", "57286"), Map.of()).withMissingSkins(PLUGIN);
        assertEquals(Map.of("nm_lion", "57286", "enderling", "jb_enderling", "empowered_enderling", "jb_enderling"), heads.mobs());
        assertEquals(Map.of("jb_enderling", ENDERLING), heads.skins());
    }

    @Test
    public void theServersOwnSettingsAreKept() {
        CustomHeads heads = new CustomHeads(Map.of("enderling", "123"), Map.of("jb_enderling", OTHER)).withMissingSkins(PLUGIN);
        assertEquals("123", heads.mobs().get("enderling"));
        assertEquals("jb_enderling", heads.mobs().get("empowered_enderling"));
        assertEquals(OTHER, heads.skins().get("jb_enderling"));
    }
}
