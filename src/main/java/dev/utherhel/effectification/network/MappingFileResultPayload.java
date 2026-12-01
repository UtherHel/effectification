package dev.utherhel.effectification.network;

import dev.utherhel.effectification.Effectification;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//? if >=1.20.5 {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/**
 * Server → Client: the outcome of a save or delete request from the mapping editor.
 *
 * @param fileId     the mapping file id the request named (sanitized, at most 64 characters)
 * @param delete     {@code true} for a delete request, {@code false} for a save
 * @param ok         whether the request succeeded
 * @param messageKey translation key of the message to show, {@code effectification.gui.result.*}
 * @param detail     extra text for the message (an error message or a problem in the file), may be empty
 */
//? if >=1.20.5 {
public record MappingFileResultPayload(String fileId, boolean delete, boolean ok, String messageKey, String detail)
    implements CustomPacketPayload {
//?} else {
/*public record MappingFileResultPayload(String fileId, boolean delete, boolean ok, String messageKey, String detail) {
*///?}

    public static final String SAVED = "effectification.gui.result.saved";
    public static final String DELETED = "effectification.gui.result.deleted";
    public static final String NO_PERMISSION = "effectification.gui.result.no_permission";
    public static final String INVALID_NAME = "effectification.gui.result.invalid_name";
    public static final String INVALID_JSON = "effectification.gui.result.invalid_json";
    public static final String IO_ERROR = "effectification.gui.result.io_error";
    public static final String TOO_LARGE = "effectification.gui.result.too_large";

    private static final int MAX_ID = 256;
    private static final int MAX_KEY = 128;
    private static final int MAX_DETAIL = 1024;

    public MappingFileResultPayload {
        fileId = fileId == null ? "" : fileId;
        messageKey = messageKey == null ? "" : messageKey;
        detail = detail == null ? "" : (detail.length() > MAX_DETAIL ? detail.substring(0, MAX_DETAIL) : detail);
    }

    public static MappingFileResultPayload success(String fileId, boolean delete) {
        return new MappingFileResultPayload(fileId, delete, true, delete ? DELETED : SAVED, "");
    }

    public static MappingFileResultPayload failure(String fileId, boolean delete, String messageKey, String detail) {
        return new MappingFileResultPayload(fileId, delete, false, messageKey, detail);
    }

    //? if >=1.20.5 {
    public static final Type<MappingFileResultPayload> ID = new Type<>(
        //? if >=1.21 {
        ResourceLocation.fromNamespaceAndPath(Effectification.MOD_ID, "mapping_file_result")
        //?} else {
        /*new ResourceLocation(Effectification.MOD_ID, "mapping_file_result")
        *///?}
    );

    public static final StreamCodec<FriendlyByteBuf, MappingFileResultPayload> CODEC =
        StreamCodec.of((buf, payload) -> payload.encode(buf), MappingFileResultPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
    //?} else {
    /*public static final ResourceLocation ID = new ResourceLocation(Effectification.MOD_ID, "mapping_file_result");
    *///?}

    public static MappingFileResultPayload decode(FriendlyByteBuf buf) {
        String fileId = buf.readUtf(MAX_ID);
        boolean delete = buf.readBoolean();
        boolean ok = buf.readBoolean();
        String key = buf.readUtf(MAX_KEY);
        String detail = buf.readUtf(MAX_DETAIL);
        return new MappingFileResultPayload(fileId, delete, ok, key, detail);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(PayloadLimits.clip(this.fileId, MAX_ID), MAX_ID);
        buf.writeBoolean(this.delete);
        buf.writeBoolean(this.ok);
        buf.writeUtf(PayloadLimits.clip(this.messageKey, MAX_KEY), MAX_KEY);
        buf.writeUtf(PayloadLimits.clip(this.detail, MAX_DETAIL), MAX_DETAIL);
    }
}
