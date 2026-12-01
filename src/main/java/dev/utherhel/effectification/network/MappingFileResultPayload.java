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

    /** Saved ({@code ok}); no detail. */
    public static final String SAVED = "effectification.gui.result.saved";
    /** Deleted ({@code ok}); no detail. */
    public static final String DELETED = "effectification.gui.result.deleted";
    /** Saved ({@code ok}), but the loader skips part of the file; the detail is the first problem. */
    public static final String SAVED_WITH_WARNINGS = "effectification.gui.result.saved_with_warnings";
    /** The player is not an operator (level 2). */
    public static final String NO_PERMISSION = "effectification.gui.result.no_permission";
    /** The file name is not {@code namespace/name.json}. */
    public static final String INVALID_NAME = "effectification.gui.result.invalid_name";
    /** Not JSON, nested too deeply, or not a JSON object. */
    public static final String INVALID_JSON = "effectification.gui.result.invalid_json";
    /** Valid JSON whose mappings cannot be saved. Not sent yet: such problems only give {@link #SAVED_WITH_WARNINGS}. */
    public static final String INVALID_CONTENT = "effectification.gui.result.invalid_content";
    /** Writing failed, or another unexpected error while saving. */
    public static final String IO_ERROR = "effectification.gui.result.io_error";
    /** Deleting failed. */
    public static final String DELETE_ERROR = "effectification.gui.result.delete_error";
    /** The file is larger than {@code MappingFileService.MAX_FILE_BYTES}. */
    public static final String TOO_LARGE = "effectification.gui.result.too_large";
    /** The world datapack already holds {@code MappingFileService.MAX_FILES} files. */
    public static final String TOO_MANY_FILES = "effectification.gui.result.too_many_files";
    /** All files together would be larger than {@code MappingFileService.MAX_TOTAL_BYTES}. */
    public static final String TOTAL_TOO_LARGE = "effectification.gui.result.total_too_large";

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
