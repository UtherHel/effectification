package dev.utherhel.effectification.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.utherhel.effectification.EffectificationLogger;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The files in {@code config/effectification/}:
 * <ul>
 *   <li>{@code effectification.json}: {@code logLevel};</li>
 *   <li>{@code static_mappings.json}: mappings read when the game starts (they give ids that no mod registers to
 *   their target in the effect registry, so they cannot come from a data pack, which loads later);</li>
 *   <li>{@code mappings/*.json}: mappings for every world, next to those of the data packs.</li>
 * </ul>
 */
public final class EffectificationConfig {

    public static final String SETTINGS_FILE = "effectification.json";
    public static final String STATIC_FILE = "static_mappings.json";
    public static final String MAPPINGS_DIR = "mappings";

    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().setLenient().create();

    /**
     * The order of the files of {@code mappings/}: by file name in lower case (the same on every system), then by the
     * exact name.
     */
    public static final Comparator<Path> FILE_ORDER = Comparator
        .comparing((Path p) -> p.getFileName().toString().toLowerCase(Locale.ROOT))
        .thenComparing(p -> p.getFileName().toString());

    private EffectificationConfig() {
    }

    /** The log level of {@code effectification.json}; the file is written with the default when it is missing. */
    public static LogLevel loadLogLevel(Path dir) {
        Path file = dir.resolve(SETTINGS_FILE);
        if (!Files.exists(file)) {
            writeSettings(dir, LogLevel.WARNINGS);
            return LogLevel.WARNINGS;
        }
        try {
            JsonElement root = readJson(file);
            JsonElement level = root.isJsonObject() ? root.getAsJsonObject().get("logLevel") : null;
            if (level == null || level.isJsonNull()) {
                return LogLevel.WARNINGS;
            }
            LogLevel parsed = LogLevel.parse(level.getAsString());
            if (parsed == null) {
                EffectificationLogger.warn("config/effectification/" + SETTINGS_FILE + ": unknown logLevel \""
                    + level.getAsString() + "\"; use NONE, ERRORS, WARNINGS or ALL. WARNINGS is used until it is fixed");
                return LogLevel.WARNINGS;
            }
            return parsed;
        } catch (Exception e) {
            EffectificationLogger.warn("Could not read config/effectification/" + SETTINGS_FILE + ": " + reason(e)
                + ". logLevel WARNINGS is used until it is fixed; restart after fixing");
            return LogLevel.WARNINGS;
        }
    }

    /** Writes {@code effectification.json}; false (and a warning) when it could not be written. */
    static boolean writeSettings(Path dir, LogLevel level) {
        JsonObject root = new JsonObject();
        root.addProperty("_comment", "logLevel: NONE, ERRORS, WARNINGS (also mistakes in mapping files) or ALL"
            + " (also every conversion, for troubleshooting). The mappings themselves are data-pack files, see the"
            + " mod page.");
        root.addProperty("logLevel", level.name());
        return write(dir.resolve(SETTINGS_FILE), root);
    }

    /** {@link #loadStatic(Path, Consumer, Consumer, Consumer)} with every problem logged as a warning. */
    public static List<EffectMappingEntry> loadStatic(Path dir) {
        return loadStatic(dir, EffectificationLogger::warn, EffectificationLogger::warn, EffectificationLogger::error);
    }

    /**
     * The static mappings; an empty file is written when there is none. {@code skipped}: a mapping that could not be
     * used; {@code warnings}: the rest (an unknown field); {@code unreadable}: the whole file could not be read, so no
     * static mapping is used.
     */
    public static List<EffectMappingEntry> loadStatic(Path dir, Consumer<String> skipped, Consumer<String> warnings,
                                                      Consumer<String> unreadable) {
        Path file = dir.resolve(STATIC_FILE);
        if (!Files.exists(file)) {
            JsonObject root = new JsonObject();
            root.addProperty("_comment", "Static mappings, read when the game starts (restart after a change): an id"
                + " that no installed mod registers is given to the target effect, so saved effects and commands of a"
                + " removed mod keep working. Same format as the mapping files of data packs. Put them on the server"
                + " and on every client.");
            root.add("mappings", new JsonArray());
            write(file, root);
            return List.of();
        }
        String name = "config/effectification/" + STATIC_FILE;
        try {
            return MappingFiles.parse(readJson(file), name, skipped, warnings);
        } catch (Exception e) {
            unreadable.accept("Could not read " + name + ": " + reason(e) + ". No static mappings are used until it is"
                + " fixed; restart after fixing");
            return List.of();
        }
    }

    /** The mappings of {@code mappings/*.json}, file by file in {@link #FILE_ORDER}. */
    public static List<EffectMappingEntry> loadGlobal(Path dir, Consumer<String> problems) {
        return loadGlobal(dir, problems, problems);
    }

    /**
     * The mappings of {@code mappings/*.json}, file by file in {@link #FILE_ORDER}. {@code skipped}: a mapping or a
     * whole file that could not be used; {@code warnings}: everything else worth telling (an unknown field, a file
     * ending in {@code .JSON}, which is not read).
     */
    public static List<EffectMappingEntry> loadGlobal(Path dir, Consumer<String> skipped, Consumer<String> warnings) {
        Path folder = dir.resolve(MAPPINGS_DIR);
        List<EffectMappingEntry> out = new ArrayList<>();
        if (!Files.isDirectory(folder)) {
            return out;
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> list = Files.list(folder)) {
            for (Path p : (Iterable<Path>) list::iterator) {
                String fileName = p.getFileName().toString();
                if (fileName.endsWith(".json")) {
                    files.add(p);
                } else if (fileName.toLowerCase(Locale.ROOT).endsWith(".json")) {
                    warnings.accept("config/effectification/" + MAPPINGS_DIR + "/" + fileName
                        + " is not read: rename it to end in .json (lower case)");
                }
            }
        } catch (IOException | RuntimeException e) {
            skipped.accept("Could not read the folder config/effectification/" + MAPPINGS_DIR + ": " + reason(e)
                + ". Its mappings are skipped");
            return out;
        }
        files.sort(FILE_ORDER);
        for (Path file : files) {
            String name = "config/effectification/" + MAPPINGS_DIR + "/" + file.getFileName();
            try {
                out.addAll(MappingFiles.parse(readJson(file), name, skipped, warnings));
            } catch (Exception e) {
                skipped.accept("Could not read " + name + ": " + reason(e) + ". Its mappings are skipped; fix it and"
                    + " run /reload");
            }
        }
        return out;
    }

    /** Whether {@code file} holds no mappings (the empty file written at the first start). */
    static boolean hasNoMappings(Path file) {
        try {
            JsonElement root = readJson(file);
            JsonElement list = root.isJsonObject() ? root.getAsJsonObject().get("mappings") : null;
            return list == null || !list.isJsonArray() || list.getAsJsonArray().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /** {@code text} without a leading byte order mark (U+FEFF), which some editors put at the start of a file. */
    public static String stripBom(String text) {
        return text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF' ? text.substring(1) : text;
    }

    /** Reads a UTF-8 JSON file, with or without a byte order mark. */
    public static JsonElement readJson(Path file) throws IOException {
        return JsonParser.parseString(stripBom(Files.readString(file, StandardCharsets.UTF_8)));
    }

    /**
     * Writes {@code content} to {@code file} as UTF-8 with {@code \n} line ends, atomically where the file system
     * allows it: into a temporary file in the same folder, then moved over {@code file}, so a crash or a full disk
     * never leaves half a file. The folder is created when missing.
     *
     * @throws IOException when the file could not be written; {@code file} is then left as it was
     */
    public static void writeAtomically(Path file, String content) throws IOException {
        Path target = file.toAbsolutePath();
        Path parent = target.getParent();
        Files.createDirectories(parent);
        String text = content.replace("\r\n", "\n").replace('\r', '\n');
        Path temp = Files.createTempFile(parent, "." + target.getFileName(), ".tmp");
        try {
            Files.writeString(temp, text, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** {@code root} as pretty JSON ending in a line end, written with {@link #writeAtomically}. */
    public static void writeJson(Path file, JsonElement root) throws IOException {
        writeAtomically(file, GSON.toJson(root) + "\n");
    }

    /** {@link #writeJson}, logging a warning instead of throwing; false when the file could not be written. */
    static boolean write(Path file, JsonObject root) {
        try {
            writeJson(file, root);
            return true;
        } catch (IOException | RuntimeException e) {
            EffectificationLogger.warn("Could not write " + display(file) + ": " + reason(e));
            return false;
        }
    }

    /**
     * {@code file} as the player sees it: {@code config/effectification/...} for a file in the mod's config folder,
     * otherwise its name.
     */
    public static String display(Path file) {
        Path p = file.toAbsolutePath().normalize();
        for (int i = p.getNameCount() - 1; i >= 0; i--) {
            if (p.getName(i).toString().equals("effectification") && i > 0
                && p.getName(i - 1).toString().equals("config")) {
                String rest = i + 1 < p.getNameCount() ? p.subpath(i + 1, p.getNameCount()).toString() : "";
                return "config/effectification" + (rest.isEmpty() ? "" : "/" + rest.replace('\\', '/'));
            }
        }
        return p.getFileName() == null ? p.toString() : p.getFileName().toString();
    }

    /**
     * Why reading or writing failed, in words: the message of {@code e} without the Java class names in front of it
     * ("com.google.gson.stream.MalformedJsonException: ..."), "invalid JSON" for a JSON syntax error.
     */
    public static String reason(Throwable e) {
        String message = e.getMessage();
        if (e instanceof java.nio.file.NoSuchFileException) return "the file does not exist";
        if (e instanceof java.nio.file.AccessDeniedException) return "access denied";
        if (e instanceof java.nio.charset.CharacterCodingException) return "it is not UTF-8 text";
        if (message == null || message.isBlank()) {
            return e instanceof com.google.gson.JsonParseException ? "invalid JSON" : "unknown error";
        }
        // Gson's "See https://github.com/google/gson/..." hint
        int hint = message.indexOf("\nSee ");
        if (hint >= 0) message = message.substring(0, hint);
        message = message.replaceAll("^(?:[a-zA-Z_$][\\w$]*\\.)+[A-Z][\\w$]*(?:Exception|Error): ", "").trim();
        return e instanceof com.google.gson.JsonParseException ? "invalid JSON (" + message + ")" : message;
    }
}
