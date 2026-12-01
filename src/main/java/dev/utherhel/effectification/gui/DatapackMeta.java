package dev.utherhel.effectification.gui;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.utherhel.effectification.config.EffectificationConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.server.packs.PackType;

/** The {@code pack} object of {@code pack.mcmeta} for the world datapack the editor writes into. */
public final class DatapackMeta {

    private DatapackMeta() {}

    /** The data pack format of this game version (the major one from 1.21.9 on). */
    public static int currentFormat() {
        //? if >=1.21.9 {
        /*return SharedConstants.getCurrentVersion().packVersion(PackType.SERVER_DATA).major();
        *///?} else if >=1.21.6 {
        /*return SharedConstants.getCurrentVersion().packVersion(PackType.SERVER_DATA);
        *///?} else {
        return SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
        //?}
    }

    public static JsonObject worldPack(String description) {
        JsonObject pack = new JsonObject();
        pack.addProperty("description", description);
        setFormat(pack);
        return pack;
    }

    /** Puts the format of this game version into a {@code pack} object. */
    private static void setFormat(JsonObject pack) {
        int format = currentFormat();
        //? if >=1.21.9 {
        /*// 1.21.9+ packs declare a supported range instead of a single pack_format
        pack.remove("pack_format");
        pack.remove("supported_formats");
        pack.addProperty("min_format", format);
        pack.addProperty("max_format", format);
        *///?} else {
        pack.addProperty("pack_format", format);
        //?}
    }

    /** Whether a {@code pack} object declares an older format than this game version's. */
    private static boolean isOutdated(JsonObject pack) {
        int format = currentFormat();
        //? if >=1.21.9 {
        /*return number(pack.get("max_format")) < format || number(pack.get("min_format")) > format;
        *///?} else {
        return number(pack.get("pack_format")) < format;
        //?}
    }

    /** The first number of a format value ({@code 48}, {@code [82, 0]}), or -1. */
    private static int number(JsonElement e) {
        try {
            if (e == null || e.isJsonNull()) return -1;
            if (e.isJsonArray()) return e.getAsJsonArray().isEmpty() ? -1 : e.getAsJsonArray().get(0).getAsInt();
            return e.getAsInt();
        } catch (RuntimeException ex) {
            return -1;
        }
    }

    /**
     * Makes {@code meta} (the world datapack's {@code pack.mcmeta}) usable by this game version: written when it is
     * missing; when it declares an older format (the world was made with an older Minecraft), the format is updated
     * and everything else in it is kept. A file that is not valid JSON is left as it is.
     *
     * @return true when the file was written
     * @throws IOException when it could not be written
     */
    public static boolean ensureWorldPack(Path meta, String description) throws IOException {
        JsonObject root;
        if (Files.exists(meta)) {
            try {
                JsonElement parsed = EffectificationConfig.readJson(meta);
                if (!parsed.isJsonObject()) return false;
                root = parsed.getAsJsonObject();
            } catch (RuntimeException e) {
                return false;
            }
            JsonElement packElement = root.get("pack");
            if (packElement != null && packElement.isJsonObject()) {
                JsonObject pack = packElement.getAsJsonObject();
                if (!isOutdated(pack)) return false;
                setFormat(pack);
            } else {
                root.add("pack", worldPack(description));
            }
        } else {
            root = new JsonObject();
            root.add("pack", worldPack(description));
        }
        EffectificationConfig.writeAtomically(meta,
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n");
        return true;
    }
}
