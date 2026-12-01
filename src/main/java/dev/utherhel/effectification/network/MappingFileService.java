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
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.Resource;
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
        String who = playerName(player);
        try {
            if (!AdminGate.isAllowed(player)) {
                return MappingFileResultPayload.failure(shown, false, MappingFileResultPayload.NO_PERMISSION, "");
            }
            if (server == null) {
                EffectificationLogger.warn("Editor: refused to save \"" + shown + "\" for " + who + ": " + NO_SERVER);
                return MappingFileResultPayload.failure(shown, false, MappingFileResultPayload.IO_ERROR, NO_SERVER);
            }
            String id = validId(rawName);
            if (id == null) {
                logRefusedName("save", player, rawName);
                return MappingFileResultPayload.failure(shown, false, MappingFileResultPayload.INVALID_NAME, NAME_RULE);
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
                String why = e instanceof StackOverflowError
                    ? "JSON nested deeper than " + MAX_JSON_DEPTH
                    : describe(server, e);
                EffectificationLogger.warn("Editor: refused to save " + id + " for " + who + ": " + why);
                return MappingFileResultPayload.failure(id, false, MappingFileResultPayload.INVALID_JSON, why);
            }

            String text = new GsonBuilder().setPrettyPrinting().create().toJson(root);
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            Path file = worldFilePath(server, id);
            Refusal refusal = checkLimits(server, id, file, bytes.length);
            if (refusal != null) {
                EffectificationLogger.warn("Editor: refused to save " + id + " for " + who + ": " + refusal.reason());
                return MappingFileResultPayload.failure(id, false, refusal.key(), refusal.reason());
            }

            boolean newFile = !Files.exists(worldDatapackRoot(server).resolve("pack.mcmeta")) || !Files.isRegularFile(file);
            try {
                ensureWorldDatapackMeta(server);
            } catch (DatapackMeta.InvalidMetaException e) {
                // DatapackMeta has logged it; the file would have no effect, so it is not written
                return MappingFileResultPayload.failure(id, false, MappingFileResultPayload.IO_ERROR, e.getMessage());
            }
            writeAtomically(file, bytes);
            EffectificationLogger.summary(who + " saved mapping file " + id);
            apply(server, newFile);
            if (problems.isEmpty()) {
                return MappingFileResultPayload.success(id, false);
            }
            return new MappingFileResultPayload(id, false, true, MappingFileResultPayload.SAVED_WITH_WARNINGS,
                PayloadLimits.clip(problems.get(0), MAX_DETAIL));
        } catch (Exception | StackOverflowError e) {
            String why = describe(server, e);
            EffectificationLogger.error("Editor: could not save " + shown + " for " + who + ": " + why);
            return MappingFileResultPayload.failure(shown, false, MappingFileResultPayload.IO_ERROR, why);
        }
    }

    public static MappingFileResultPayload delete(MinecraftServer server, ServerPlayer player, String rawName) {
        String shown = PayloadLimits.sanitize(rawName);
        String who = playerName(player);
        try {
            if (!AdminGate.isAllowed(player)) {
                return MappingFileResultPayload.failure(shown, true, MappingFileResultPayload.NO_PERMISSION, "");
            }
            if (server == null) {
                EffectificationLogger.warn("Editor: refused to delete \"" + shown + "\" for " + who + ": " + NO_SERVER);
                return MappingFileResultPayload.failure(shown, true, MappingFileResultPayload.DELETE_ERROR, NO_SERVER);
            }
            String id = validId(rawName);
            if (id == null) {
                logRefusedName("delete", player, rawName);
                return MappingFileResultPayload.failure(shown, true, MappingFileResultPayload.INVALID_NAME, NAME_RULE);
            }
            if (Files.deleteIfExists(worldFilePath(server, id))) {
                EffectificationLogger.summary(who + " deleted mapping file " + id);
                // the file is gone from the pack's listing, so the loaded resources are enough
                reloadMappings(server);
            }
            return MappingFileResultPayload.success(id, true);
        } catch (Exception | StackOverflowError e) {
            String why = describe(server, e);
            EffectificationLogger.error("Editor: could not delete " + shown + " for " + who + ": " + why);
            return MappingFileResultPayload.failure(shown, true, MappingFileResultPayload.DELETE_ERROR, why);
        }
    }

    /**
     * What the editor shows for a mapping file: the world datapack's copy (it shadows a built-in file with the same
     * id), else the built-in resource, else an empty file. A file that cannot be read is logged and shown empty.
     */
    public static String readForEditor(MinecraftServer server, String id) {
        if (server == null) return EMPTY_FILE;
        Path file = worldFilePath(server, id);
        if (Files.isRegularFile(file)) {
            try {
                return Files.readString(file, StandardCharsets.UTF_8);
            } catch (IOException e) {
                logReadFailure(server, id, e);
                return EMPTY_FILE;
            }
        }
        ResourceManager resources = server.getResourceManager();
        if (resources == null) return EMPTY_FILE;
        //? if >=1.21 {
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath(
        //?} else {
        /*ResourceLocation location = new ResourceLocation(
        *///?}
            MappingFileNames.namespaceOf(id),
            MappingFileNames.MAPPINGS_DIR + "/" + MappingFileNames.fileNameOf(id));
        Resource resource = resources.getResource(location).orElse(null);
        if (resource == null) return EMPTY_FILE;
        try (Reader reader = new InputStreamReader(resource.open(), StandardCharsets.UTF_8)) {
            StringBuilder content = new StringBuilder();
            char[] buffer = new char[4096];
            for (int n; (n = reader.read(buffer)) > 0; ) {
                content.append(buffer, 0, n);
            }
            return content.toString();
        } catch (IOException e) {
            logReadFailure(server, id, e);
            return EMPTY_FILE;
        }
    }

    public static String emptyFile() {
        return EMPTY_FILE;
    }

    // ── Log lines and details ────────────────────────────────────────────

    private static final String NO_SERVER = "the server is not running";
    private static final String NAME_RULE = "not a valid file name (namespace/name.json, a-z 0-9 _ - .)";
    /** The longest detail sent to the editor. */
    private static final int MAX_DETAIL = 200;

    /** Logs a request whose file name is not valid; {@code action} is "save", "delete" or "open". */
    public static void logRefusedName(String action, ServerPlayer player, String rawName) {
        EffectificationLogger.warn("Editor: refused to " + action + " \"" + PayloadLimits.sanitize(rawName) + "\" for "
            + playerName(player) + ": " + NAME_RULE);
    }

    private static void logReadFailure(MinecraftServer server, String id, Exception e) {
        EffectificationLogger.warn("Could not read mapping file " + id + ": " + describe(server, e)
            + "; the editor shows it empty");
    }

    private static String playerName(ServerPlayer player) {
        return player == null ? "an unknown player" : PayloadLimits.sanitize(player.getName().getString());
    }

    /**
     * A short description of an error for the log and the editor: the message of the innermost cause without Java
     * class names, paths inside the world shown as {@code <world>/...}, at most {@link #MAX_DETAIL} characters.
     */
    public static String describe(MinecraftServer server, Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        if (message == null || message.isBlank()) message = error.getMessage();
        if (message == null || message.isBlank()) {
            message = cause instanceof StackOverflowError ? "nested too deeply" : "unexpected error";
        }
        // Gson's "See https://github.com/google/gson/..." hint, then "com.example.SomeException: " prefixes
        int hint = message.indexOf("\nSee ");
        if (hint >= 0) message = message.substring(0, hint);
        message = message.replaceAll("(?:[a-zA-Z_$][\\w$]*\\.)+[A-Z][\\w$]*(?:Exception|Error): ", "").trim();
        if (cause instanceof NoSuchFileException) message = "not found: " + message;
        else if (cause instanceof AccessDeniedException) message = "access denied: " + message;
        else if (cause instanceof FileAlreadyExistsException) message = "already exists: " + message;
        else if (cause instanceof DirectoryNotEmptyException) message = "folder not empty: " + message;
        if (server != null) {
            try {
                String world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toString();
                message = message.replace(world, "<world>");
            } catch (RuntimeException ignored) {
                // no world path: keep the message as it is
            }
        }
        message = message.replace('\\', '/').replace('\n', ' ');
        return message.length() > MAX_DETAIL ? message.substring(0, MAX_DETAIL - 3) + "..." : message;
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
     * Makes a saved file take effect. A file that already existed is an edit: reloading the mappings from the server's
     * resources picks it up. A new file may be the first of the pack, or of a namespace the pack did not have when the
     * resources were built (the resource manager binds each pack to the namespaces it had then, whatever other packs
     * provide): then the data packs are reloaded like {@code /reload} does, with newly found packs enabled, which also
     * brings the GUI pack in.
     */
    private static void apply(MinecraftServer server, boolean newFile) {
        ResourceManager resources = server.getResourceManager();
        PackRepository packs = server.getPackRepository();
        boolean known = !newFile
            && packs.getSelectedIds().contains(GUI_PACK_ID)
            && resources != null;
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
                EffectificationLogger.error("Reloading the data packs failed: " + describe(server, error) + ". Run /reload");
                return null;
            });
        } catch (RuntimeException e) {
            EffectificationLogger.error("Reloading the data packs failed: " + describe(server, e) + ". Run /reload");
            reloadMappings(server);
        }
    }

    private static void reloadMappings(MinecraftServer server) {
        ResourceManager resources = server.getResourceManager();
        if (resources == null) {
            EffectificationLogger.warn("The change is saved but not applied yet: the data packs are not loaded. Run /reload");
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

    /** Why a file may not be written: the editor's message key and a short reason. */
    private record Refusal(String key, String reason) {
    }

    /** Sizes for people: kilobytes, rounded up. */
    private static long kb(long bytes) {
        return (bytes + 1023) / 1024;
    }

    /** {@code null} when the file may be written, otherwise why not. */
    private static Refusal checkLimits(MinecraftServer server, String id, Path file, int newSize) throws IOException {
        if (newSize > MAX_FILE_BYTES) {
            return new Refusal(MappingFileResultPayload.TOO_LARGE,
                "the file is " + kb(newSize) + " KB, at most " + kb(MAX_FILE_BYTES) + " KB");
        }
        List<String> ids = listWorldFileIds(server);
        if (!ids.contains(id) && ids.size() >= MAX_FILES) {
            return new Refusal(MappingFileResultPayload.TOO_MANY_FILES,
                "the world's data pack already holds " + ids.size() + " mapping files, at most " + MAX_FILES);
        }
        long total = newSize;
        for (String other : ids) {
            if (other.equals(id)) continue;
            Path path = worldFilePath(server, other);
            if (Files.isRegularFile(path)) total += Files.size(path);
        }
        if (total > MAX_TOTAL_BYTES) {
            return new Refusal(MappingFileResultPayload.TOTAL_TOO_LARGE,
                "all mapping files together would be " + kb(total) + " KB, at most " + kb(MAX_TOTAL_BYTES) + " KB");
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
            EffectificationLogger.warn("Could not list the mapping files of the world's data pack: " + describe(server, e));
        }
        return ids;
    }

    /**
     * Writes {@code pack.mcmeta} for the world datapack if it is missing: without it the folder is not a datapack and
     * nothing the editor saves would be loaded.
     *
     * @throws DatapackMeta.InvalidMetaException when the file is there but broken, so a saved file would have no effect
     */
    private static void ensureWorldDatapackMeta(MinecraftServer server) throws IOException {
        DatapackMeta.ensureWorldPack(worldDatapackRoot(server).resolve("pack.mcmeta"), "Effectification GUI mappings");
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
