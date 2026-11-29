package dev.utherhel.effectification.network;

import dev.utherhel.effectification.Effectification;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//? if >=1.20.5 {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/**
 * Server to client: the server's mappings (see {@link dev.utherhel.effectification.data.MappingSync}). Sent when a
 * player joins and after every reload of the mappings.
 *
 * @param token       identifies the server's load of the mappings; a client in the same game (single player, the host
 *                    of a LAN world) already has them and ignores the packet
 * @param jsonContent the mappings, in the format of a mapping file
 */
//? if >=1.20.5 {
public record SyncMappingsPayload(String token, String jsonContent) implements CustomPacketPayload {
//?} else {
/*public record SyncMappingsPayload(String token, String jsonContent) {
*///?}

    //? if >=1.20.5 {
    public static final Type<SyncMappingsPayload> ID = new Type<>(
        //? if >=1.21 {
        ResourceLocation.fromNamespaceAndPath(Effectification.MOD_ID, "sync_mappings")
        //?} else {
        /*new ResourceLocation(Effectification.MOD_ID, "sync_mappings")
        *///?}
    );

    public static final StreamCodec<FriendlyByteBuf, SyncMappingsPayload> CODEC =
        StreamCodec.of((buf, payload) -> payload.encode(buf), SyncMappingsPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
    //?} else {
    /*public static final ResourceLocation ID = new ResourceLocation(Effectification.MOD_ID, "sync_mappings");
    *///?}

    public static SyncMappingsPayload decode(FriendlyByteBuf buf) {
        return new SyncMappingsPayload(buf.readUtf(), JsonText.read(buf));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.token);
        JsonText.write(buf, this.jsonContent);
    }
}
