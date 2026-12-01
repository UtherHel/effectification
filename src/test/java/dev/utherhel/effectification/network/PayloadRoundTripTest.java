package dev.utherhel.effectification.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Every payload decodes to what was encoded and consumes exactly its own bytes. */
class PayloadRoundTripTest {

    private static <T> void check(T payload, BiConsumer<T, FriendlyByteBuf> encode, Function<FriendlyByteBuf, T> decode) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        encode.accept(payload, buf);
        buf.writeByte(42); // a following field must stay unread
        T back = decode.apply(buf);
        assertEquals(payload, back);
        assertEquals(1, buf.readableBytes());
        assertEquals(42, buf.readByte());
    }

    private static final String JSON = "{\"mappings\": [{\"source\": \"a:b\", \"targets\": [\"\u00fc:x\"]}]}";

    @Test
    void clientToServer() {
        check(new SaveMappingFilePayload("effectification/a.json", JSON), SaveMappingFilePayload::encode, SaveMappingFilePayload::decode);
        check(new SaveMappingFilePayload("", ""), SaveMappingFilePayload::encode, SaveMappingFilePayload::decode);
        check(new DeleteMappingFilePayload("ns/x.json"), DeleteMappingFilePayload::encode, DeleteMappingFilePayload::decode);
        check(new RequestMappingFileContentPayload("ns/x.json"), RequestMappingFileContentPayload::encode,
            RequestMappingFileContentPayload::decode);
        check(new RequestMappingFilesPayload(), RequestMappingFilesPayload::encode, RequestMappingFilesPayload::decode);
        check(new RequestEffectsListPayload(), RequestEffectsListPayload::encode, RequestEffectsListPayload::decode);
    }

    @Test
    void serverToClient() {
        check(new MappingFileContentPayload("ns/x.json", JSON), MappingFileContentPayload::encode, MappingFileContentPayload::decode);
        check(new SyncMappingsPayload("token-1", JSON), SyncMappingsPayload::encode, SyncMappingsPayload::decode);
        check(new EffectsListPayload(List.of("minecraft:speed", "mod:x")), EffectsListPayload::encode, EffectsListPayload::decode);
        check(new EffectsListPayload(List.of()), EffectsListPayload::encode, EffectsListPayload::decode);
        check(new MappingFilesListPayload(List.of(new MappingFileEntry("effectification/defaults.json", false),
            new MappingFileEntry("ns/x.json", true))), MappingFilesListPayload::encode, MappingFilesListPayload::decode);
        check(new OpenGuiPayload(), OpenGuiPayload::encode, OpenGuiPayload::decode);
    }
}
