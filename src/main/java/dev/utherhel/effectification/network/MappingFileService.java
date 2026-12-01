package dev.utherhel.effectification.network;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.config.MappingFiles;
import dev.utherhel.effectification.data.MappingLoader;
import dev.utherhel.effectification.gui.DatapackMeta;
import dev.utherhel.effectification.gui.MappingFileNames;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The server side of the mapping editor's save and delete requests, shared by every loader.
 * <p>
 * Each request is answered with a {@link MappingFileResultPayload}, also when it is refused. Files are written into
 * the world datapack {@code <world>/datapacks/effectification_gui}; a write goes to a temporary file first and is
 * moved over the old one, so a crash never leaves half a file behind.
 */
public final class MappingFileService {

    public static final String GUI_DATAPACK = "effectification_gui";
    /** The id of the world datapack in the pack repository. */
    public static final String GUI_PACK_ID = "file/" + GUI_DATAPACK;

    public static final int MAX_NAMESPACE_LENGTH = 64;
    public static final int MAX_FILES = 256;
    /** All mapping files of the world datapack together. */
    public static final long MAX_TOTAL_BYTES = 16L * 1024 * 1024;
    /** One saved file, after pretty-printing. */
    public static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    /** Arrays and objects nested deeper than this are refused (Gson parses recursively). */
    public static final int MAX_JSON_DEPTH = 64;

    private static final String EMPTY_FILE = "{\n  \"mappings\": []\n}";

    private MappingFileService() {
    }

    // ── Requests ─────────────────────────────────────────────────────────

    public static MappingFileResultPayload save(MinecraftServer server, ServerPlayer player, String rawName, String json) {
        String shown = PayloadLimits.sanitize(rawName);
        try {
            if (!AdminGate.isAllowed(player)) {
                return MappingFileResultPayload.failure(shown, false, MappingFileResultPayload.NO_PERMISSION, "");
            }
            String id = validId(rawName);
            if (server == null || id == null) {
                EffectificationLogger.warn("Rejected mapping file id: " + shown);
                return MappingFileResultPayload.failure(shown, false, MappingFileResultPayload.INVALID_NAME, "");
            }

            // Parse with a depth limit, then check the content the way the loader reads it
            JsonObject root;
            List<String> problems = new ArrayList<>();
            try {
                checkDepth(json, MAX_JSON_DEPTH);
                JsonElement parsed = JsonParser.parseString(json);
                if (!parsed.isJsonObject()) {
                    throw new IllegalArgumentException("the file must be a JSON object");
                }
                root = parsed.getAsJsonObject();
                MappingFiles.parse(root, id, problems::add);
            } catch (Exception | StackOverflowError e) {
                EffectificationLogger.warn("Refused to save mapping file " + id + ": " + e.getMessage());
                return MappingFileResultPayload.failure(id, false, MappingFileResultPayload.INVALID_JSON,
                    String.valueOf(e.getMessage()));
            }

            String text = new GsonBuilder().setPrettyPrinting().create().toJson(root);
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            Path file = worldFilePath(server, id);
            String tooLarge = checkLimits(server, id, file, bytes.length);
            if (tooLarge != null) {
                EffectificationLogger.warn("Refused to save mapping file " + id + ": " + tooLarge);
                return MappingFileResultPayload.failure(id, false, MappingFileResultPayload.TOO_LARGE, tooLarge);
            }

            boolean newPack = !Files.exists(worldDatapackRoot(server).resolve("pack.mcmeta"));
            ensureWorldDatapackMeta(server);
            writeAtomically(file, bytes);
            EffectificationLogger.info("Saved mapping file: " + id);
            apply(server, newPack, MappingFileNames.namespaceOf(id));
            return new MappingFileResultPayload(id, false, true, MappingFileResultPayload.SAVED,
                problems.isEmpty() ? "" : problems.get(0));
        } catch (IOException e) {
            EffectificationLogger.error("Failed to save mapping file " + shown + ": " + e.getMessage());
            return MappingFileResultPayload.failure(shown, false, MappingFileResultPayload.IO_ERROR, String.valueOf(e.getMessage()));
        } catch (Exception | StackOverflowError e) {
            EffectificationLogger.error("Failed to save mapping file " + shown + ": " + e);
            return MappingFileResultPayload.failure(shown, false, MappingFileResultPayload.IO_ERROR, String.valueOf(e.getMessage()));
        }
    }

    public static MappingFileResultPayload delete(MinecraftServer server, ServerPlayer player, String rawName) {
        String shown = PayloadLimits.sanitize(rawName);
        try {
            if (!AdminGate.isAllowed(player)) {
                return MappingFileResultPayload.failure(shown, true, MappingFileResultPayload.NO_PERMISSION, "");
            }
            String id = validId(rawName);
            if (server == null || id == null) {
                EffectificationLogger.warn("Rejected mapping file id: " + shown);
                return MappingFileResultPayload.failure(shown, true, MappingFileResultPayload.INVALID_NAME, "");
            }
            if (Files.deleteIfExists(worldFilePath(server, id))) {
                EffectificationLogger.info("Deleted mapping file: " + id);
                // the file is gone from the pack's listing, so the loaded resources are enough
                reloadMappings(server);
            }
            return MappingFileResultPayload.success(id, true);
        } catch (Exception | StackOverflowError e) {
            EffectificationLogger.error("Failed to delete mapping file " + shown + ": " + e);
            return MappingFileResultPayload.failure(shown, true, MappingFileResultPayload.IO_ERROR, String.valueOf(e.getMessage()));
        }
    }

    /** The content of a world datapack file, or {@code null} when the world has none with that id. */
    public static String readWorldFile(MinecraftServer server, String id) {
        if (server == null || id == null) return null;
        Path file = worldFilePath(server, id);
        if (!Files.isRegularFile(file)) return null;
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            EffectificationLogger.warn("Failed to read " + id + ": " + e.getMessage());
            return null;
        }
    }

    public static String emptyFile() {
        return EMPTY_FILE;
    }

    /** A valid id from a packet's name, or {@code null}; the namespace may be at most {@link #MAX_NAMESPACE_LENGTH}. */
    public static String validId(String rawName) {
        if (rawName == null || rawName.length() > PayloadLimits.MAX_FILE_ID) return null;
        String id = MappingFileNames.toValidId(rawName);
        if (id == null || MappingFileNames.namespaceOf(id).length() > MAX_NAMESPACE_LENGTH) return null;
        return id;
    }

    // ── Applying a change ────────────────────────────────────────────────

    /**
     * Makes a saved file take effect. Files of a namespace the world datapack already provides are picked up by
     * reloading the mappings from the server's resources. The first file of the pack, or of a new namespace, is not
     * part of those resources yet: then the data packs are reloaded like {@code /reload} does, with newly found packs
     * enabled, which brings the GUI pack in.
     */
    private static void apply(MinecraftServer server, boolean newPack, String namespace) {
        ResourceManager resources = server.getResourceManager();
        PackRepository packs = server.getPackRepository();
        boolean known = !newPack
            && packs.getSelectedIds().contains(GUI_PACK_ID)
            && resources != null
            && resources.getNamespaces().contains(namespace);
        if (known) {
            reloadMappings(server);
            return;
        }
        try {
            Collection<String> selected = new ArrayList<>(packs.getSelectedIds());
            packs.reload();
            Collection<String> disabled = server.getWorldData().getDataConfiguration().dataPacks().getDisabled();
            for (String pack : packs.getAvailableIds()) {
                if (!disabled.contains(pack) && !selected.contains(pack)) {
                    selected.add(pack);
                }
            }
            EffectificationLogger.info("Reloading data packs so the new mapping file takes effect");
            server.reloadResources(selected).exceptionally(error -> {
                EffectificationLogger.error("Reloading the data packs failed: " + error);
                return null;
            });
        } catch (RuntimeException e) {
            EffectificationLogger.error("Could not reload the data packs (run /reload): " + e);
            reloadMappings(server);
        }
    }

    private static void reloadMappings(MinecraftServer server) {
        ResourceManager resources = server.getResourceManager();
        if (resources == null) {
            EffectificationLogger.warn("No server resources to reload the mappings from; run /reload");
            return;
        }
        MappingLoader.load(resources);
    }

    // ── Checks ───────────────────────────────────────────────────────────

    /** Walks the JSON without building it and fails if arrays/objects nest deeper than {@code maxDepth}. */
    static void checkDepth(String json, int maxDepth) throws IOException {
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            int depth = 0;
            while (true) {
                JsonToken token = reader.peek();
                switch (token) {
                    case BEGIN_ARRAY -> {
                        if (++depth > maxDepth) throw new IllegalArgumentException("JSON nested deeper than " + maxDepth);
                        reader.beginArray();
                    }
                    case BEGIN_OBJECT -> {
                        if (++depth > maxDepth) throw new IllegalArgumentException("JSON nested deeper than " + maxDepth);
                        reader.beginObject();
                    }
                    case END_ARRAY -> {
                        depth--;
                        reader.endArray();
                    }
                    case END_OBJECT -> {
                        depth--;
                        reader.endObject();
                    }
                    case NAME -> reader.nextName();
                    case END_DOCUMENT -> {
                        return;
                    }
                    default -> reader.skipValue();
                }
            }
        }
    }

    /** {@code null} when the file may be written, otherwise why not. */
    private static String checkLimits(MinecraftServer server, String id, Path file, int newSize) throws IOException {
        if (newSize > MAX_FILE_BYTES) {
            return "file of " + newSize + " bytes, at most " + MAX_FILE_BYTES;
        }
        List<String> ids = listWorldFileIds(server);
        if (!ids.contains(id) && ids.size() >= MAX_FILES) {
            return "the world datapack already holds " + ids.size() + " mapping files, at most " + MAX_FILES;
        }
        long total = newSize;
        for (String other : ids) {
            if (other.equals(id)) continue;
            Path path = worldFilePath(server, other);
            if (Files.isRegularFile(path)) total += Files.size(path);
        }
        if (total > MAX_TOTAL_BYTES) {
            return "mapping files of " + total + " bytes in all, at most " + MAX_TOTAL_BYTES;
        }
        return null;
    }

    // ── Files ────────────────────────────────────────────────────────────

    /** {@code <world>/datapacks/effectification_gui/} */
    public static Path worldDatapackRoot(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("datapacks").resolve(GUI_DATAPACK);
    }

    /**
     * {@code data/<ns>/effectification/mappings/<name>.json} inside the world datapack: under the id's own namespace,
     * so it shadows a built-in file with the same id (world datapacks load after mod-provided ones).
     */
    public static Path worldFilePath(MinecraftServer server, String id) {
        return worldDatapackRoot(server)
            .resolve("data")
            .resolve(MappingFileNames.namespaceOf(id))
            .resolve(MappingFileNames.MAPPINGS_DIR)
            .resolve(MappingFileNames.fileNameOf(id));
    }

    /** The mapping file ids in the world datapack; folders that are not a valid namespace are skipped. */
    public static List<String> listWorldFileIds(MinecraftServer server) {
        if (server == null) return List.of();
        Path dataDir = worldDatapackRoot(server).resolve("data");
        if (!Files.isDirectory(dataDir)) return List.of();

        List<String> ids = new ArrayList<>();
        try (Stream<Path> namespaces = Files.list(dataDir)) {
            for (Path nsDir : namespaces.toList()) {
                if (!Files.isDirectory(nsDir)) continue;
                String namespace = nsDir.getFileName().toString();
                if (!MappingFileNames.isValidNamespace(namespace) || namespace.length() > MAX_NAMESPACE_LENGTH) continue;
                Path mappingsDir = nsDir.resolve(MappingFileNames.MAPPINGS_DIR);
                if (!Files.isDirectory(mappingsDir)) continue;

                try (Stream<Path> stream = Files.list(mappingsDir)) {
                    stream.filter(Files::isRegularFile)
                        .map(p -> p.getFileName().toString())
                        .filter(MappingFileNames::isValidFileName)
                        .forEach(name -> ids.add(MappingFileNames.id(namespace, name)));
                }
            }
        } catch (IOException e) {
            EffectificationLogger.warn("Failed to list world datapack mappings: " + e.getMessage());
        }
        return ids;
    }

    /**
     * Writes {@code pack.mcmeta} for the world datapack if it is missing: without it the folder is not a datapack and
     * nothing the editor saves would be loaded.
     */
    private static void ensureWorldDatapackMeta(MinecraftServer server) throws IOException {
        Path meta = worldDatapackRoot(server).resolve("pack.mcmeta");
        if (Files.exists(meta)) return;
        JsonObject root = new JsonObject();
        root.add("pack", DatapackMeta.worldPack("Effectification GUI mappings"));
        writeAtomically(meta, new GsonBuilder().setPrettyPrinting().create().toJson(root).getBytes(StandardCharsets.UTF_8));
    }

    /** Writes to a temporary file in the same folder, then moves it over {@code target}. */
    static void writeAtomically(Path target, byte[] bytes) throws IOException {
        Path dir = target.getParent();
        Files.createDirectories(dir);
        Path temp = dir.resolve(target.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
