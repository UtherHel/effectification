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
        return new SyncMappingsPayload(buf.readUtf(PayloadLimits.MAX_TOKEN), JsonText.read(buf));
    }

    private static volatile String checkedToken;
    private static volatile boolean checkedFits = true;

    /**
     * Whether this payload fits into one packet to a client (see {@link JsonText#MAX_COMPRESSED_TO_CLIENT}). Checked
     * once per load of the mappings; a payload that does not fit is logged once and must not be sent, since the client
     * would be disconnected.
     */
    public boolean fitsInPacket() {
        String key = this.token + ":" + this.jsonContent.length();
        if (key.equals(checkedToken)) {
            return checkedFits;
        }
        int size = JsonText.compress(this.jsonContent).length;
        boolean fits = size <= JsonText.MAX_COMPRESSED_TO_CLIENT;
        if (!fits) {
            dev.utherhel.effectification.EffectificationLogger.error("Mappings are too large to send to players ("
                + (size + 1023) / 1024 + " KB compressed, limit " + JsonText.MAX_COMPRESSED_TO_CLIENT / 1024
                + " KB): players see unconverted effect names and icons. Use patterns with * instead of many IDs");
        }
        checkedFits = fits;
        checkedToken = key;
        return fits;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.token);
        JsonText.write(buf, this.jsonContent);
    }
}
