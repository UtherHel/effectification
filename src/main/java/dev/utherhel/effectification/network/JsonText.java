package dev.utherhel.effectification.network;

import dev.utherhel.effectification.EffectificationLogger;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import net.minecraft.network.FriendlyByteBuf;

/**
 * The JSON of a mapping file inside a packet, deflate-compressed.
 * <p>
 * A plain string is limited to 32767 characters, and a packet from the client to the server to
 * 32767 bytes in all, so a large mapping file could neither be opened nor saved (the client was
 * disconnected). Compressed, a file of a few hundred kilobytes fits.
 */
public final class JsonText {

    /** What a client-to-server packet may hold, less room for the file name and the packet's own bytes. */
    public static final int MAX_COMPRESSED_TO_SERVER = 30000;
    /** Never inflate more than this: a malformed or hostile packet cannot make the receiver run out of memory. */
    private static final int MAX_INFLATED = 8 * 1024 * 1024;
    private static final int MAX_COMPRESSED = 2 * 1024 * 1024;
    /** The server inflates at most this from a client: no legitimate mapping file the editor sends is this large. */
    public static final int MAX_INFLATED_FROM_CLIENT = 1024 * 1024;
    /**
     * What a server-to-client packet may hold in all is 1 MiB (vanilla); keep the compressed text below it with room
     * for the rest of the packet, or the client is disconnected.
     */
    public static final int MAX_COMPRESSED_TO_CLIENT = 1000 * 1000;

    private JsonText() {
    }

    public static byte[] compress(String json) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(out)) {
            deflater.write(json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    /** Whether {@code json} fits into a packet to the server. */
    public static boolean fitsToServer(String json) {
        return compress(json).length <= MAX_COMPRESSED_TO_SERVER;
    }

    public static void write(FriendlyByteBuf buf, String json) {
        buf.writeByteArray(compress(json));
    }

    /** Whether {@code json} fits into a packet to a client. */
    public static boolean fitsToClient(String json) {
        return compress(json).length <= MAX_COMPRESSED_TO_CLIENT;
    }

    /** Reads a text sent by the server (to the client). */
    public static String read(FriendlyByteBuf buf) {
        return read(buf, MAX_COMPRESSED, MAX_INFLATED, "server");
    }

    /** Reads a text sent by a client (to the server), with the tighter limits of a client-to-server packet. */
    public static String readFromClient(FriendlyByteBuf buf) {
        return read(buf, MAX_COMPRESSED_TO_SERVER + 1024, MAX_INFLATED_FROM_CLIENT, "client");
    }

    // the message may become a player's disconnect reason: plain words, no Java exception text (that goes to the log)
    private static String read(FriendlyByteBuf buf, int maxCompressed, int maxInflated, String from) {
        byte[] compressed = buf.readByteArray(maxCompressed);
        try (InputStream in = new InflaterInputStream(new ByteArrayInputStream(compressed))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int total = 0;
            for (int n; (n = in.read(chunk)) > 0; ) {
                total += n;
                if (total > maxInflated) {
                    throw new IllegalArgumentException("Effectification: the data from the " + from
                        + " is too large (over the limit of " + maxInflated / 1024 + " KB)");
                }
                out.write(chunk, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            EffectificationLogger.warn("Could not read the data from the " + from + ": " + e);
            throw new IllegalArgumentException("Effectification: broken data from the " + from, e);
        }
    }
}
