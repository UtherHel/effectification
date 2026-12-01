package dev.utherhel.effectification.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Random;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class JsonTextTest {

    private static FriendlyByteBuf buf() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    private static String roundTrip(String json) {
        FriendlyByteBuf buf = buf();
        JsonText.write(buf, json);
        String back = JsonText.read(buf);
        assertEquals(0, buf.readableBytes(), "reads exactly what was written");
        return back;
    }

    @Test
    void roundTrips() {
        for (String s : new String[] {"", "{}", "{\"mappings\": []}", "\u00fc\u4e2d\ud83d\ude00 \"quoted\" \\ \n"}) {
            assertEquals(s, roundTrip(s));
        }
    }

    @Test
    void largeFileFitsCompressed() {
        StringBuilder b = new StringBuilder("{\"mappings\": [");
        for (int i = 0; i < 4000; i++) b.append("{\"source\": \"mod:effect_").append(i).append("\", \"targets\": [\"x:y\"]},");
        b.append("{}]}");
        String json = b.toString();
        assertTrue(json.length() > 32767, "larger than a plain string packet");
        assertTrue(JsonText.fitsToServer(json));
        assertEquals(json, roundTrip(json));
    }

    @Test
    void incompressibleFileDoesNotFit() {
        Random r = new Random(1);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 200_000; i++) b.append((char) ('!' + r.nextInt(90)));
        assertFalse(JsonText.fitsToServer(b.toString()));
    }

    @Test
    void refusesADecompressionBomb() {
        FriendlyByteBuf buf = buf();
        buf.writeByteArray(JsonText.compress(" ".repeat(9 * 1024 * 1024)));
        assertThrows(IllegalArgumentException.class, () -> JsonText.read(buf));
    }

    @Test
    void refusesGarbage() {
        FriendlyByteBuf buf = buf();
        buf.writeByteArray(new byte[] {1, 2, 3, 4, 5, 6, 7, 8});
        assertThrows(IllegalArgumentException.class, () -> JsonText.read(buf));
    }

    @Test
    void refusesAnOversizedArray() {
        FriendlyByteBuf buf = buf();
        buf.writeVarInt(64 * 1024 * 1024); // claims a 64 MB array
        assertThrows(RuntimeException.class, () -> JsonText.read(buf));
    }
}
