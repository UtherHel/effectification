package dev.utherhel.effectification.network;

import dev.utherhel.effectification.Effectification;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//? if >=1.20.5 {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/**
 * Server → Client: the list of all registered effect IDs.
 * Used by the GUI for effect suggestion dropdown.
 *
 * @param effects list of attribute string IDs (e.g., "minecraft:poison")
 */
//? if >=1.20.5 {
public record EffectsListPayload(List<String> effects) implements CustomPacketPayload {
//?} else {
/*public record EffectsListPayload(List<String> effects) {
*///?}

    //? if >=1.20.5 {
    public static final Type<EffectsListPayload> ID = new Type<>(
        //? if >=1.21 {
        ResourceLocation.fromNamespaceAndPath(Effectification.MOD_ID, "effects_list")
        //?} else {
        /*new ResourceLocation(Effectification.MOD_ID, "effects_list")
        *///?}
    );

    public static final StreamCodec<FriendlyByteBuf, EffectsListPayload> CODEC =
        StreamCodec.of((buf, payload) -> payload.encode(buf), EffectsListPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
    //?} else {
    /*public static final ResourceLocation ID = new ResourceLocation(Effectification.MOD_ID, "effects_list");
    *///?}

    public static EffectsListPayload decode(FriendlyByteBuf buf) {
        int size = PayloadLimits.readListSize(buf, PayloadLimits.MAX_EFFECTS, 1);
        List<String> effectIds = new ArrayList<>(PayloadLimits.initialCapacity(size));
        for (int i = 0; i < size; i++) {
            effectIds.add(buf.readUtf(PayloadLimits.MAX_EFFECT_ID));
        }
        return new EffectsListPayload(effectIds);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.effects.size());
        for (String effect : this.effects) {
            buf.writeUtf(effect);
        }
    }
}
