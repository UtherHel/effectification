package dev.utherhel.effectification.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.utherhel.effectification.EffectificationLogger;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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

    private EffectificationConfig() {
    }

    /** The log level of {@code effectification.json}; the file is written with the default when it is missing. */
    public static LogLevel loadLogLevel(Path dir) {
        Path file = dir.resolve(SETTINGS_FILE);
        if (!Files.exists(file)) {
            writeSettings(dir, LogLevel.WARNINGS);
            return LogLevel.WARNINGS;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            JsonElement level = root.isJsonObject() ? root.getAsJsonObject().get("logLevel") : null;
            if (level == null || level.isJsonNull()) {
                return LogLevel.WARNINGS;
            }
            LogLevel parsed = LogLevel.parse(level.getAsString());
            if (parsed == null) {
                EffectificationLogger.warn("Unknown logLevel '" + level.getAsString() + "' in " + file
                    + " (use NONE, ERRORS, WARNINGS or ALL), using WARNINGS");
                return LogLevel.WARNINGS;
            }
            return parsed;
        } catch (Exception e) {
            EffectificationLogger.warn("Could not read " + file + " (is it valid JSON?): " + e.getMessage()
                + "; using logLevel WARNINGS");
            return LogLevel.WARNINGS;
        }
    }

    static void writeSettings(Path dir, LogLevel level) {
        JsonObject root = new JsonObject();
        root.addProperty("_comment", "logLevel: NONE, ERRORS, WARNINGS (also mistakes in mapping files) or ALL"
            + " (also every conversion, for troubleshooting). The mappings themselves are data-pack files, see the"
            + " mod page.");
        root.addProperty("logLevel", level.name());
        write(dir.resolve(SETTINGS_FILE), root);
    }

    /** The static mappings; an empty file is written when there is none. */
    public static List<EffectMappingEntry> loadStatic(Path dir) {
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
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return MappingFiles.parse(JsonParser.parseReader(reader), name, EffectificationLogger::warn);
        } catch (Exception e) {
            EffectificationLogger.warn("Could not read " + name + " (is it valid JSON?): " + e.getMessage());
            return List.of();
        }
    }

    /** The mappings of {@code mappings/*.json}, file by file in name order. */
    public static List<EffectMappingEntry> loadGlobal(Path dir, Consumer<String> problems) {
        Path folder = dir.resolve(MAPPINGS_DIR);
        List<EffectMappingEntry> out = new ArrayList<>();
        if (!Files.isDirectory(folder)) {
            return out;
        }
        List<Path> files;
        try (Stream<Path> list = Files.list(folder)) {
            files = list.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        } catch (IOException e) {
            problems.accept("Could not list " + folder + ": " + e.getMessage());
            return out;
        }
        for (Path file : files) {
            String name = "config/effectification/" + MAPPINGS_DIR + "/" + file.getFileName();
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                out.addAll(MappingFiles.parse(JsonParser.parseReader(reader), name, problems));
            } catch (Exception e) {
                problems.accept("Could not read " + name + " (is it valid JSON?): " + e.getMessage());
            }
        }
        return out;
    }

    /** Whether {@code file} holds no mappings (the empty file written at the first start). */
    static boolean hasNoMappings(Path file) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            JsonElement list = root.isJsonObject() ? root.getAsJsonObject().get("mappings") : null;
            return list == null || !list.isJsonArray() || list.getAsJsonArray().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    static void write(Path file, JsonObject root) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            EffectificationLogger.warn("Could not write " + file + ": " + e.getMessage());
        }
    }
}
