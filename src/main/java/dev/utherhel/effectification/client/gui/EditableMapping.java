package dev.utherhel.effectification.client.gui;

//? if >=1.20.5 {
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.utherhel.effectification.config.MappingCheck;
import dev.utherhel.effectification.config.MappingFiles;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
//? if fabric {
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
//?}
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Mutable client-side model of a single mapping entry, plus (de)serialization
 * of the whole {@code {"mappings": [...]}} datapack file.
 * <p>
 * Mirrors the fields understood by {@link MappingFiles}. Everything the editor
 * does not show (comments, unknown fields, unknown top-level keys, a mode it
 * does not know) is kept from the original JSON and written back unchanged.
 */
//? if fabric {
@Environment(EnvType.CLIENT)
//?}
final class EditableMapping {

    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .disableHtmlEscaping()
        .create();

    /** Fields the editor rewrites; every other field of an entry is copied through. */
    private static final Set<String> MANAGED = Set.of(
        "source", "sources", "target", "targets", "exclude",
        "amplifierMultiplier", "mode", "extraApplyEffectTick", "discardEffectTick"
    );

    /** Highest level multiplier the editor accepts. */
    static final double MAX_MULTIPLIER = 255.0;


    enum Mode {
        BIDIRECTIONAL("bidirectional"),
        UNIDIRECTIONAL("unidirectional"),
        ONLY_VISUAL_CHANGE("onlyVisualChange");

        final String id;

        Mode(String id) {
            this.id = id;
        }

        Component label() {
            return Component.translatable(
                "gui.effectification.mappings.mode." + id
            );
        }

        Component description() {
            return Component.translatable(
                "gui.effectification.mappings.mode." + id + ".desc"
            );
        }

        /** The mode for a canonical id, or null when the id is none of them. */
        static Mode byId(String id) {
            String canonical = id == null ? null : MappingFiles.canonicalMode(id);
            if (canonical == null) return null;
            for (Mode m : values()) {
                if (m.id.equals(canonical)) return m;
            }
            return null;
        }
    }

    /** A parsed file: its entries and the original root object (for unknown top-level keys). */
    record FileData(List<EditableMapping> entries, JsonObject root) {}

    final List<String> sources = new ArrayList<>();
    final List<String> targets = new ArrayList<>();
    final List<String> exclude = new ArrayList<>();

    final List<String> extraApplyEffectTick = new ArrayList<>();
    final List<String> discardEffectTick = new ArrayList<>();

    double amplifierMultiplier = 1.0;
    Mode mode = Mode.BIDIRECTIONAL;
    /** The original "mode" string when it is not a known mode; kept until the user picks one. */
    String unknownMode;

    /** The entry as it was read (comments and unknown fields), or an empty object. */
    private JsonObject original = new JsonObject();

    EditableMapping() {
        sources.add("");
        targets.add("");
    }

    /** A deep copy, so a sub-screen can edit it and the change can be cancelled. */
    EditableMapping copy() {
        EditableMapping m = new EditableMapping();
        m.copyFrom(this);
        return m;
    }

    void copyFrom(EditableMapping other) {
        replace(sources, other.sources);
        replace(targets, other.targets);
        replace(exclude, other.exclude);
        replace(extraApplyEffectTick, other.extraApplyEffectTick);
        replace(discardEffectTick, other.discardEffectTick);
        amplifierMultiplier = other.amplifierMultiplier;
        mode = other.mode;
        unknownMode = other.unknownMode;
        original = other.original.deepCopy();
    }

    private static void replace(List<String> into, List<String> from) {
        into.clear();
        into.addAll(from);
    }

    /** Everything the entry holds, incomplete slots included: used to detect unsaved changes. */
    String snapshot() {
        JsonObject obj = toJson();
        JsonArray raw = new JsonArray();
        for (List<String> list : List.of(sources, targets, exclude, extraApplyEffectTick, discardEffectTick)) {
            JsonArray part = new JsonArray();
            list.forEach(part::add);
            raw.add(part);
        }
        obj.add("\u0000raw", raw);
        return GSON.toJson(obj);
    }

    // ── Display ───────────────────────────────────────────────────────────

    /** {@code source → target}, with placeholders for not-yet-filled slots. */
    Component summary() {
        Component src = describe(sources);
        Component dst = describe(targets);
        return Component.empty()
            .append(src)
            .append(Component.literal(" \u2192 ").withStyle(ChatFormatting.DARK_GRAY))
            .append(dst);
    }

    private static Component describe(List<String> values) {
        List<String> filled = clean(values);
        if (filled.isEmpty()) {
            return Component.translatable(
                "gui.effectification.mappings.unset"
            ).withStyle(ChatFormatting.RED);
        }
        Component first = Component.literal(shortId(filled.get(0)));
        if (filled.size() == 1) return first;
        return first.copy()
            .append(
                Component.literal(" +" + (filled.size() - 1)).withStyle(
                    ChatFormatting.GRAY
                )
            );
    }

    /** Drops the {@code minecraft:} namespace for compactness. */
    private static String shortId(String id) {
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    boolean isComplete() {
        return !clean(sources).isEmpty() && !clean(targets).isEmpty();
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    static List<String> clean(List<String> values) {
        List<String> out = new ArrayList<>();
        for (String v : values) {
            if (v == null) continue;
            String trimmed = v.trim();
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return out;
    }

    /** Human-friendly double rendering: {@code 1.0}, {@code 0.25}, {@code 12.5}. */
    static String format(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1.0E7) {
            return String.format(java.util.Locale.ROOT, "%.1f", value);
        }
        return Double.toString(value);
    }

    /** A level multiplier typed by the user, or null when it is not a number from 0 to 255. */
    static Double parseMultiplier(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) return null;
        try {
            double v = Double.parseDouble(trimmed);
            return Double.isFinite(v) && v >= 0 && v <= MAX_MULTIPLIER ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Whether text is an effect id or pattern the loader accepts ({@link MappingCheck#syntaxError}): an optional
     * '!', then {@code namespace:path} where '*' is a wildcard, then optional " !exclusion" ids. Empty is allowed.
     */
    static boolean isValidIdPattern(String text) {
        String v = text == null ? "" : text.trim();
        if (v.isEmpty()) return true;
        if (v.startsWith("!")) v = v.substring(1);
        for (String part : v.split("!", -1)) {
            String id = part.trim();
            if (id.isEmpty() || MappingCheck.syntaxError("id", id, true) != null) return false;
        }
        return true;
    }

    // ── Parsing ───────────────────────────────────────────────────────────

    /**
     * Parses a mappings file. Returns at least one (blank) entry so the editor
     * always has something to show.
     *
     * @throws com.google.gson.JsonParseException on malformed JSON
     */
    static FileData parseFile(String json) {
        List<EditableMapping> result = new ArrayList<>();
        JsonObject root = GSON.fromJson(json, JsonObject.class);
        if (root != null && root.get("mappings") instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (element instanceof JsonObject obj) {
                    result.add(parseEntry(obj));
                }
            }
        }
        if (result.isEmpty()) result.add(new EditableMapping());
        return new FileData(result, root == null ? new JsonObject() : root);
    }

    private static EditableMapping parseEntry(JsonObject obj) {
        EditableMapping m = new EditableMapping();
        m.original = obj.deepCopy();
        m.sources.clear();
        m.targets.clear();

        // Same splitting rules as MappingFiles: a "source" string is one id (it may carry
        // " !exclusions"), targets and tick lists may hold several ids separated by commas.
        readIds(obj, "sources", false, m.sources);
        readIds(obj, "source", false, m.sources);
        readIds(obj, "targets", true, m.targets);
        readIds(obj, "target", true, m.targets);
        readIds(obj, "exclude", false, m.exclude);

        if (m.sources.isEmpty()) m.sources.add("");
        if (m.targets.isEmpty()) m.targets.add("");

        readIds(obj, "extraApplyEffectTick", true, m.extraApplyEffectTick);
        readIds(obj, "discardEffectTick", true, m.discardEffectTick);
        m.amplifierMultiplier = readDouble(obj, "amplifierMultiplier", 1.0);
        String rawMode = readString(obj, "mode", null);
        if (rawMode != null) {
            Mode known = Mode.byId(rawMode);
            if (known != null) {
                m.mode = known;
            } else {
                m.unknownMode = rawMode;
            }
        }
        return m;
    }

    /** A string or a list of strings; {@code commas}: a string may hold several ids. */
    private static void readIds(JsonObject obj, String key, boolean commas, List<String> out) {
        JsonElement e = obj.get(key);
        if (e == null || e.isJsonNull()) return;
        if (e instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (element.isJsonPrimitive()) add(out, element.getAsString(), commas);
            }
        } else if (e.isJsonPrimitive()) {
            add(out, e.getAsString(), commas);
        }
    }

    private static void add(List<String> out, String value, boolean commas) {
        if (commas) {
            for (String part : value.split(",")) {
                if (!part.trim().isEmpty()) out.add(part.trim());
            }
        } else if (!value.trim().isEmpty()) {
            out.add(value.trim());
        }
    }

    private static String readString(JsonObject obj, String key, String def) {
        JsonElement e = obj.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    private static double readDouble(JsonObject obj, String key, double def) {
        JsonElement e = obj.get(key);
        if (e == null || !e.isJsonPrimitive()) return def;
        try {
            return e.getAsDouble();
        } catch (NumberFormatException ignored) {
            return def;
        }
    }

    // ── Serialization ─────────────────────────────────────────────────────

    static int countIncomplete(List<EditableMapping> entries) {
        int n = 0;
        for (EditableMapping m : entries) {
            if (!m.isComplete()) n++;
        }
        return n;
    }

    /**
     * Serializes entries, skipping incomplete ones the loader would reject.
     * Top-level keys of {@code root} other than "mappings" are kept.
     */
    static String serializeFile(List<EditableMapping> entries, JsonObject root) {
        JsonArray array = new JsonArray();
        for (EditableMapping m : entries) {
            if (m.isComplete()) array.add(m.toJson());
        }
        JsonObject out = new JsonObject();
        boolean placed = false;
        if (root != null) {
            for (var e : root.entrySet()) {
                if (e.getKey().equals("mappings")) {
                    out.add("mappings", array);
                    placed = true;
                } else {
                    out.add(e.getKey(), e.getValue().deepCopy());
                }
            }
        }
        if (!placed) out.add("mappings", array);
        return GSON.toJson(out);
    }

    /** Everything in the file, incomplete entries included: used to detect unsaved changes. */
    static String snapshotFile(List<EditableMapping> entries) {
        StringBuilder sb = new StringBuilder();
        for (EditableMapping m : entries) sb.append(m.snapshot()).append('\n');
        return sb.toString();
    }

    private JsonObject toJson() {
        // Comments and unknown fields first, in their original order; then the edited ones.
        JsonObject obj = new JsonObject();
        for (var e : original.entrySet()) {
            if (!MANAGED.contains(e.getKey())) obj.add(e.getKey(), e.getValue().deepCopy());
        }
        writeIds(obj, "source", "sources", clean(sources));
        writeIds(obj, "target", "targets", clean(targets));
        writeList(obj, "exclude", clean(exclude));

        if (amplifierMultiplier != 1.0 || original.has("amplifierMultiplier")) {
            obj.addProperty("amplifierMultiplier", amplifierMultiplier);
        }
        if (unknownMode != null) {
            obj.addProperty("mode", unknownMode);
        } else if (mode != Mode.BIDIRECTIONAL || original.has("mode")) {
            obj.addProperty("mode", mode.id);
        }
        writeList(obj, "extraApplyEffectTick", clean(extraApplyEffectTick));
        writeList(obj, "discardEffectTick", clean(discardEffectTick));
        return obj;
    }

    /** Writes a list as an array, nothing when it is empty. */
    private static void writeList(JsonObject obj, String key, List<String> values) {
        if (values.isEmpty()) return;
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        obj.add(key, array);
    }

    /** Writes a single value as a string, multiple values as an array. */
    private static void writeIds(
        JsonObject obj,
        String singleKey,
        String arrayKey,
        List<String> values
    ) {
        if (values.size() == 1) {
            obj.addProperty(singleKey, values.get(0));
        } else {
            JsonArray array = new JsonArray();
            values.forEach(array::add);
            obj.add(arrayKey, array);
        }
    }
}
//?} else {
/*import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.utherhel.effectification.config.MappingCheck;
import dev.utherhel.effectification.config.MappingFiles;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/^*
 * Mutable client-side model of a single mapping entry, plus (de)serialization
 * of the whole {@code {"mappings": [...]}} datapack file.
 * <p>
 * Mirrors the fields understood by {@link MappingFiles}. Everything the editor
 * does not show (comments, unknown fields, unknown top-level keys, a mode it
 * does not know) is kept from the original JSON and written back unchanged.
 ^/
final class EditableMapping {

    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .disableHtmlEscaping()
        .create();

    /^* Fields the editor rewrites; every other field of an entry is copied through. ^/
    private static final Set<String> MANAGED = Set.of(
        "source", "sources", "target", "targets", "exclude",
        "amplifierMultiplier", "mode", "extraApplyEffectTick", "discardEffectTick"
    );

    /^* Highest level multiplier the editor accepts. ^/
    static final double MAX_MULTIPLIER = 255.0;


    enum Mode {
        BIDIRECTIONAL("bidirectional"),
        UNIDIRECTIONAL("unidirectional"),
        ONLY_VISUAL_CHANGE("onlyVisualChange");

        final String id;

        Mode(String id) {
            this.id = id;
        }

        Component label() {
            return Component.translatable(
                "gui.effectification.mappings.mode." + id
            );
        }

        Component description() {
            return Component.translatable(
                "gui.effectification.mappings.mode." + id + ".desc"
            );
        }

        /^* The mode for a canonical id, or null when the id is none of them. ^/
        static Mode byId(String id) {
            String canonical = id == null ? null : MappingFiles.canonicalMode(id);
            if (canonical == null) return null;
            for (Mode m : values()) {
                if (m.id.equals(canonical)) return m;
            }
            return null;
        }
    }

    /^* A parsed file: its entries and the original root object (for unknown top-level keys). ^/
    record FileData(List<EditableMapping> entries, JsonObject root) {}

    final List<String> sources = new ArrayList<>();
    final List<String> targets = new ArrayList<>();
    final List<String> exclude = new ArrayList<>();

    final List<String> extraApplyEffectTick = new ArrayList<>();
    final List<String> discardEffectTick = new ArrayList<>();

    double amplifierMultiplier = 1.0;
    Mode mode = Mode.BIDIRECTIONAL;
    /^* The original "mode" string when it is not a known mode; kept until the user picks one. ^/
    String unknownMode;

    /^* The entry as it was read (comments and unknown fields), or an empty object. ^/
    private JsonObject original = new JsonObject();

    EditableMapping() {
        sources.add("");
        targets.add("");
    }

    /^* A deep copy, so a sub-screen can edit it and the change can be cancelled. ^/
    EditableMapping copy() {
        EditableMapping m = new EditableMapping();
        m.copyFrom(this);
        return m;
    }

    void copyFrom(EditableMapping other) {
        replace(sources, other.sources);
        replace(targets, other.targets);
        replace(exclude, other.exclude);
        replace(extraApplyEffectTick, other.extraApplyEffectTick);
        replace(discardEffectTick, other.discardEffectTick);
        amplifierMultiplier = other.amplifierMultiplier;
        mode = other.mode;
        unknownMode = other.unknownMode;
        original = other.original.deepCopy();
    }

    private static void replace(List<String> into, List<String> from) {
        into.clear();
        into.addAll(from);
    }

    /^* Everything the entry holds, incomplete slots included: used to detect unsaved changes. ^/
    String snapshot() {
        JsonObject obj = toJson();
        JsonArray raw = new JsonArray();
        for (List<String> list : List.of(sources, targets, exclude, extraApplyEffectTick, discardEffectTick)) {
            JsonArray part = new JsonArray();
            list.forEach(part::add);
            raw.add(part);
        }
        obj.add("\u0000raw", raw);
        return GSON.toJson(obj);
    }

    // ── Display ───────────────────────────────────────────────────────────

    /^* {@code source → target}, with placeholders for not-yet-filled slots. ^/
    Component summary() {
        Component src = describe(sources);
        Component dst = describe(targets);
        return Component.empty()
            .append(src)
            .append(Component.literal(" \u2192 ").withStyle(ChatFormatting.DARK_GRAY))
            .append(dst);
    }

    private static Component describe(List<String> values) {
        List<String> filled = clean(values);
        if (filled.isEmpty()) {
            return Component.translatable(
                "gui.effectification.mappings.unset"
            ).withStyle(ChatFormatting.RED);
        }
        Component first = Component.literal(shortId(filled.get(0)));
        if (filled.size() == 1) return first;
        return first.copy()
            .append(
                Component.literal(" +" + (filled.size() - 1)).withStyle(
                    ChatFormatting.GRAY
                )
            );
    }

    /^* Drops the {@code minecraft:} namespace for compactness. ^/
    private static String shortId(String id) {
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    boolean isComplete() {
        return !clean(sources).isEmpty() && !clean(targets).isEmpty();
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    static List<String> clean(List<String> values) {
        List<String> out = new ArrayList<>();
        for (String v : values) {
            if (v == null) continue;
            String trimmed = v.trim();
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return out;
    }

    /^* Human-friendly double rendering: {@code 1.0}, {@code 0.25}, {@code 12.5}. ^/
    static String format(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1.0E7) {
            return String.format(java.util.Locale.ROOT, "%.1f", value);
        }
        return Double.toString(value);
    }

    /^* A level multiplier typed by the user, or null when it is not a number from 0 to 255. ^/
    static Double parseMultiplier(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) return null;
        try {
            double v = Double.parseDouble(trimmed);
            return Double.isFinite(v) && v >= 0 && v <= MAX_MULTIPLIER ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /^*
     * Whether text is an effect id or pattern the loader accepts ({@link MappingCheck#syntaxError}): an optional
     * '!', then {@code namespace:path} where '*' is a wildcard, then optional " !exclusion" ids. Empty is allowed.
     ^/
    static boolean isValidIdPattern(String text) {
        String v = text == null ? "" : text.trim();
        if (v.isEmpty()) return true;
        if (v.startsWith("!")) v = v.substring(1);
        for (String part : v.split("!", -1)) {
            String id = part.trim();
            if (id.isEmpty() || MappingCheck.syntaxError("id", id, true) != null) return false;
        }
        return true;
    }

    // ── Parsing ───────────────────────────────────────────────────────────

    /^*
     * Parses a mappings file. Returns at least one (blank) entry so the editor
     * always has something to show.
     *
     * @throws com.google.gson.JsonParseException on malformed JSON
     ^/
    static FileData parseFile(String json) {
        List<EditableMapping> result = new ArrayList<>();
        JsonObject root = GSON.fromJson(json, JsonObject.class);
        if (root != null && root.get("mappings") instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (element instanceof JsonObject obj) {
                    result.add(parseEntry(obj));
                }
            }
        }
        if (result.isEmpty()) result.add(new EditableMapping());
        return new FileData(result, root == null ? new JsonObject() : root);
    }

    private static EditableMapping parseEntry(JsonObject obj) {
        EditableMapping m = new EditableMapping();
        m.original = obj.deepCopy();
        m.sources.clear();
        m.targets.clear();

        // Same splitting rules as MappingFiles: a "source" string is one id (it may carry
        // " !exclusions"), targets and tick lists may hold several ids separated by commas.
        readIds(obj, "sources", false, m.sources);
        readIds(obj, "source", false, m.sources);
        readIds(obj, "targets", true, m.targets);
        readIds(obj, "target", true, m.targets);
        readIds(obj, "exclude", false, m.exclude);

        if (m.sources.isEmpty()) m.sources.add("");
        if (m.targets.isEmpty()) m.targets.add("");

        readIds(obj, "extraApplyEffectTick", true, m.extraApplyEffectTick);
        readIds(obj, "discardEffectTick", true, m.discardEffectTick);
        m.amplifierMultiplier = readDouble(obj, "amplifierMultiplier", 1.0);
        String rawMode = readString(obj, "mode", null);
        if (rawMode != null) {
            Mode known = Mode.byId(rawMode);
            if (known != null) {
                m.mode = known;
            } else {
                m.unknownMode = rawMode;
            }
        }
        return m;
    }

    /^* A string or a list of strings; {@code commas}: a string may hold several ids. ^/
    private static void readIds(JsonObject obj, String key, boolean commas, List<String> out) {
        JsonElement e = obj.get(key);
        if (e == null || e.isJsonNull()) return;
        if (e instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (element.isJsonPrimitive()) add(out, element.getAsString(), commas);
            }
        } else if (e.isJsonPrimitive()) {
            add(out, e.getAsString(), commas);
        }
    }

    private static void add(List<String> out, String value, boolean commas) {
        if (commas) {
            for (String part : value.split(",")) {
                if (!part.trim().isEmpty()) out.add(part.trim());
            }
        } else if (!value.trim().isEmpty()) {
            out.add(value.trim());
        }
    }

    private static String readString(JsonObject obj, String key, String def) {
        JsonElement e = obj.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    private static double readDouble(JsonObject obj, String key, double def) {
        JsonElement e = obj.get(key);
        if (e == null || !e.isJsonPrimitive()) return def;
        try {
            return e.getAsDouble();
        } catch (NumberFormatException ignored) {
            return def;
        }
    }

    // ── Serialization ─────────────────────────────────────────────────────

    static int countIncomplete(List<EditableMapping> entries) {
        int n = 0;
        for (EditableMapping m : entries) {
            if (!m.isComplete()) n++;
        }
        return n;
    }

    /^*
     * Serializes entries, skipping incomplete ones the loader would reject.
     * Top-level keys of {@code root} other than "mappings" are kept.
     ^/
    static String serializeFile(List<EditableMapping> entries, JsonObject root) {
        JsonArray array = new JsonArray();
        for (EditableMapping m : entries) {
            if (m.isComplete()) array.add(m.toJson());
        }
        JsonObject out = new JsonObject();
        boolean placed = false;
        if (root != null) {
            for (var e : root.entrySet()) {
                if (e.getKey().equals("mappings")) {
                    out.add("mappings", array);
                    placed = true;
                } else {
                    out.add(e.getKey(), e.getValue().deepCopy());
                }
            }
        }
        if (!placed) out.add("mappings", array);
        return GSON.toJson(out);
    }

    /^* Everything in the file, incomplete entries included: used to detect unsaved changes. ^/
    static String snapshotFile(List<EditableMapping> entries) {
        StringBuilder sb = new StringBuilder();
        for (EditableMapping m : entries) sb.append(m.snapshot()).append('\n');
        return sb.toString();
    }

    private JsonObject toJson() {
        // Comments and unknown fields first, in their original order; then the edited ones.
        JsonObject obj = new JsonObject();
        for (var e : original.entrySet()) {
            if (!MANAGED.contains(e.getKey())) obj.add(e.getKey(), e.getValue().deepCopy());
        }
        writeIds(obj, "source", "sources", clean(sources));
        writeIds(obj, "target", "targets", clean(targets));
        writeList(obj, "exclude", clean(exclude));

        if (amplifierMultiplier != 1.0 || original.has("amplifierMultiplier")) {
            obj.addProperty("amplifierMultiplier", amplifierMultiplier);
        }
        if (unknownMode != null) {
            obj.addProperty("mode", unknownMode);
        } else if (mode != Mode.BIDIRECTIONAL || original.has("mode")) {
            obj.addProperty("mode", mode.id);
        }
        writeList(obj, "extraApplyEffectTick", clean(extraApplyEffectTick));
        writeList(obj, "discardEffectTick", clean(discardEffectTick));
        return obj;
    }

    /^* Writes a list as an array, nothing when it is empty. ^/
    private static void writeList(JsonObject obj, String key, List<String> values) {
        if (values.isEmpty()) return;
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        obj.add(key, array);
    }

    /^* Writes a single value as a string, multiple values as an array. ^/
    private static void writeIds(
        JsonObject obj,
        String singleKey,
        String arrayKey,
        List<String> values
    ) {
        if (values.size() == 1) {
            obj.addProperty(singleKey, values.get(0));
        } else {
            JsonArray array = new JsonArray();
            values.forEach(array::add);
            obj.add(arrayKey, array);
        }
    }
}
*///?}
