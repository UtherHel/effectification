package dev.utherhel.effectification.network;

import dev.utherhel.effectification.Effectification;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//? if >=1.20.5 {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/**
 * Server → Client: the JSON content of a requested mapping file.
 *
 * @param fileName    the file name
 * @param jsonContent the raw JSON content
 */
//? if >=1.20.5 {
public record MappingFileContentPayload(String fileName, String jsonContent) implements CustomPacketPayload {
//?} else {
/*public record MappingFileContentPayload(String fileName, String jsonContent) {
*///?}

    //? if >=1.20.5 {
    public static final Type<MappingFileContentPayload> ID = new Type<>(
        //? if >=1.21 {
        ResourceLocation.fromNamespaceAndPath(Effectification.MOD_ID, "mapping_file_content")
        //?} else {
        /*new ResourceLocation(Effectification.MOD_ID, "mapping_file_content")
        *///?}
    );

    public static final StreamCodec<FriendlyByteBuf, MappingFileContentPayload> CODEC =
        StreamCodec.of((buf, payload) -> payload.encode(buf), MappingFileContentPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
    //?} else {
    /*public static final ResourceLocation ID = new ResourceLocation(Effectification.MOD_ID, "mapping_file_content");
    *///?}

    public static MappingFileContentPayload decode(FriendlyByteBuf buf) {
        return new MappingFileContentPayload(buf.readUtf(PayloadLimits.MAX_FILE_ID), JsonText.read(buf));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(this.fileName);
        JsonText.write(buf, this.jsonContent);
    }
}
