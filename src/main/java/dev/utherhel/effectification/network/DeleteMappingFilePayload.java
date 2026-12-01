package dev.utherhel.effectification.network;

import dev.utherhel.effectification.Effectification;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//? if >=1.20.5 {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/**
 * Client → Server: requests deletion of a mapping file.
 *
 * @param fileName the file name to delete
 */
//? if >=1.20.5 {
public record DeleteMappingFilePayload(String fileName) implements CustomPacketPayload {
//?} else {
/*public record DeleteMappingFilePayload(String fileName) {
*///?}

    //? if >=1.20.5 {
    public static final Type<DeleteMappingFilePayload> ID = new Type<>(
        //? if >=1.21 {
        ResourceLocation.fromNamespaceAndPath(Effectification.MOD_ID, "delete_mapping_file")
        //?} else {
        /*new ResourceLocation(Effectification.MOD_ID, "delete_mapping_file")
        *///?}
    );

    public static final StreamCodec<FriendlyByteBuf, DeleteMappingFilePayload> CODEC =
        StreamCodec.of((buf, payload) -> payload.encode(buf), DeleteMappingFilePayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
    //?} else {
    /*public static final ResourceLocation ID = new ResourceLocation(Effectification.MOD_ID, "delete_mapping_file");
    *///?}

    public static DeleteMappingFilePayload decode(FriendlyByteBuf buf) {
        return new DeleteMappingFilePayload(buf.readUtf(PayloadLimits.MAX_FILE_ID));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.fileName);
    }
}
