package dev.utherhel.effectification.network;

import dev.utherhel.effectification.Effectification;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//? if >=1.20.5 {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/**
 * Client → Server: requests the list of all registered effect IDs
 * for the effect suggestion dropdown in the GUI.
 */
//? if >=1.20.5 {
public record RequestEffectsListPayload() implements CustomPacketPayload {
//?} else {
/*public record RequestEffectsListPayload() {
*///?}

    //? if >=1.20.5 {
    public static final Type<RequestEffectsListPayload> ID = new Type<>(
        //? if >=1.21 {
        ResourceLocation.fromNamespaceAndPath(Effectification.MOD_ID, "request_effects_list")
        //?} else {
        /*new ResourceLocation(Effectification.MOD_ID, "request_effects_list")
        *///?}
    );

    public static final StreamCodec<FriendlyByteBuf, RequestEffectsListPayload> CODEC =
        StreamCodec.of((buf, payload) -> payload.encode(buf), RequestEffectsListPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
    //?} else {
    /*public static final ResourceLocation ID = new ResourceLocation(Effectification.MOD_ID, "request_effects_list");
    *///?}

    public static RequestEffectsListPayload decode(FriendlyByteBuf buf) {
        return new RequestEffectsListPayload();
    }

    public void encode(FriendlyByteBuf buf) {
    }
}
