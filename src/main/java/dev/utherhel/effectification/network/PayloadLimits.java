package dev.utherhel.effectification.network;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Size limits for the editor's packets, checked while decoding so that a malformed or hostile packet cannot make the
 * receiver allocate huge lists or strings.
 */
public final class PayloadLimits {

    /** A mapping file id: namespace (at most 64) + "/" + name + ".json". */
    public static final int MAX_FILE_ID = 256;
    /** An effect id, "namespace:path". */
    public static final int MAX_EFFECT_ID = 512;
    /** A mapping load token (a UUID). */
    public static final int MAX_TOKEN = 64;
    /** Entries in the file list. */
    public static final int MAX_FILES = 4096;
    /** Entries in the effect list. */
    public static final int MAX_EFFECTS = 16384;
    /** Initial capacity of a decoded list: the real size grows it, a claimed size does not. */
    private static final int INITIAL_CAPACITY = 256;

    private PayloadLimits() {
    }

    /**
     * Reads a list size and checks it against {@code max} and against the bytes left in the buffer, each entry taking
     * at least {@code minEntryBytes}.
     */
    public static int readListSize(FriendlyByteBuf buf, int max, int minEntryBytes) {
        int size = buf.readVarInt();
        if (size < 0 || size > max) {
            throw new IllegalArgumentException("Effectification: the data is too large (a list of " + size
                + " entries, at most " + max + " allowed)");
        }
        if ((long) size * Math.max(1, minEntryBytes) > buf.readableBytes()) {
            throw new IllegalArgumentException("Effectification: broken data (a list of " + size + " entries in only "
                + buf.readableBytes() + " bytes)");
        }
        return size;
    }

    public static int initialCapacity(int size) {
        return Math.min(size, INITIAL_CAPACITY);
    }

    /** Cuts {@code value} to {@code max} characters (writeUtf would throw on a longer string). */
    public static String clip(String value, int max) {
        if (value == null) return "";
        return value.length() > max ? value.substring(0, max) : value;
    }

    /**
     * A name from a packet, fit for a log line or a chat message: at most 64 characters, control characters escaped.
     */
    public static String sanitize(String value) {
        if (value == null) return "<null>";
        StringBuilder out = new StringBuilder(Math.min(value.length(), 64) + 8);
        int limit = Math.min(value.length(), 64);
        for (int i = 0; i < limit; i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT
                || c == '\u00a7' || Character.isSurrogate(c)) {
                out.append(String.format("\\u%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        if (value.length() > limit) out.append("...");
        return out.toString();
    }
}
