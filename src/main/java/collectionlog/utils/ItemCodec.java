package collectionlog.utils;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

/** Turns items into text for the database and back. Fails loudly, so an item is never silently lost. */
public final class ItemCodec {
    private ItemCodec() {
    }

    public static String toText(ItemStack item) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (BukkitObjectOutputStream out = new BukkitObjectOutputStream(bytes)) {
            out.writeObject(item);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    public static ItemStack fromText(String text) throws IOException {
        try (BukkitObjectInputStream in = new BukkitObjectInputStream(
                new ByteArrayInputStream(Base64.getDecoder().decode(text)))) {
            return (ItemStack) in.readObject();
        } catch (ClassNotFoundException | RuntimeException e) {
            throw new IOException("Saved item could not be read", e);
        }
    }
}
