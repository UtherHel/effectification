package dev.utherhel.effectification.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.utherhel.effectification.EffectificationLogger;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Moves the settings of Effectification 2.0 ({@code config/effectification/effectification.toml}, written by Fzzy
 * Config) and 1.x ({@code config/effectification/effect_mappings.json}) to the files of 2.1, once, when the game
 * starts: the static mappings to {@code static_mappings.json}, the dynamic ones to {@code mappings/converted.json} (the
 * old built-in mappings are left out: the mod's data pack has them), the log level to {@code effectification.json}.
 * When one of these files already holds mappings, the converted ones are added to it, without the ones it already has.
 * The old file is renamed to {@code <name>.old} only when everything was written; otherwise it stays, and the
 * conversion is tried again at the next start (it adds nothing twice).
 */
public final class LegacyConfig {

    public static final String TOML = "effectification.toml";
    public static final String OLD_JSON = "effect_mappings.json";
    public static final String CONVERTED = "converted.json";

    /** The built-in dynamic mappings of 2.0 (Forge and NeoForge): source, targets. */
    private static final String[][] OLD_DEFAULTS = {
        {"*:bleeding* !*:bleeding*_immunity !*:bleeding*_resistance", "majruszsdifficulty:bleeding, attributeslib:bleeding, valoria:bleeding"},
        {"*:stun* !*:stun*_resistance !*:stun*_immunity", "relics:stun, alexscaves:stunned"},
        {"*:froz* !*:froz*_resistance !*:froz*_immunity", "mowziesmobs:frozen, more_rpg_classes:frozen_solid"},
        {"*:chill* !*:chill*_resistance !*:chill*_immunity", "irons_spellbooks:chilled"},
        {"*:immolat* !*:immolat*_resistance !*:immolat*_immunity", "irons_spellbooks:immolate"},
        {"*:confusion* !*:confusion*_resistance !*:confusion*_immunity", "relics:confusion"},
        {"*:knowledge* !*:knowledge*_resistance !*:knowledge*_immunity", "attributeslib:knowledge"},
        {"*:sapped* !*:sapped*_resistance !*:sapped*_immunity", "goety:sapped"},
        {"more_rpg_classes:frozen_solid", "mowziesmobs:frozen"},
        {"more_rpg_classes:frosted", "mowziesmobs:frozen, more_rpg_classes:frozen_solid"},
        {"netherdepthsupgrade:lava_vision", "alexsmobs:lava_vision"},
        {"alexscaves:stunned", "relics:stun"},
        {"attributeslib:bleeding", "majruszsdifficulty:bleeding"},
        {"valoria:bleeding", "majruszsdifficulty:bleeding, attributeslib:bleeding"},
    };

    private static final Set<String> OLD_DEFAULT_KEYS = new HashSet<>();

    static {
        for (String[] d : OLD_DEFAULTS) OLD_DEFAULT_KEYS.add(key(new EffectMappingEntry(d[0], d[1])));
    }

    /** A non-empty list of static or dynamic mappings somewhere in the TOML text. */
    private static final Pattern TOML_HAS_MAPPINGS = Pattern.compile(
        "(?m)^\\s*\\[\\[\\s*[\"']?(static|dynamic)Mappings"
            + "|(static|dynamic)Mappings[\"']?\\s*=\\s*\\[\\s*(#[^\\n]*\\s*)*[^\\]\\s#]");

    private LegacyConfig() {
    }

    public static void migrate(Path dir) {
        Path toml = dir.resolve(TOML);
        if (Files.exists(toml)) {
            try {
                migrateToml(dir, toml);
            } catch (Exception e) {
                EffectificationLogger.error("Could not convert config/effectification/" + TOML + " (Effectification 2.0): "
                    + EffectificationConfig.reason(e) + ". Move its mappings to static_mappings.json and mappings/*.json"
                    + " by hand");
            }
        }
        Path json = dir.resolve(OLD_JSON);
        if (Files.exists(json)) {
            try {
                migrateOldJson(dir, json);
            } catch (Exception e) {
                EffectificationLogger.error("Could not convert config/effectification/" + OLD_JSON + " (Effectification"
                    + " 1.x): " + EffectificationConfig.reason(e) + ". Move its mappings to static_mappings.json by hand");
            }
        }
    }

    private static void migrateToml(Path dir, Path toml) throws IOException {
        String text = EffectificationConfig.stripBom(Files.readString(toml, StandardCharsets.UTF_8));
        Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();
        Map<String, Object> debug = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        parseToml(text, tables, debug, problems);
        for (String p : problems) {
            EffectificationLogger.warn("config/effectification/" + TOML + ", " + p);
        }

        List<EffectMappingEntry> statics = entries(tables.get("staticMappings"), "staticMappings");
        List<EffectMappingEntry> dynamics = new ArrayList<>();
        List<EffectMappingEntry> allDynamics = entries(tables.get("dynamicMappings"), "dynamicMappings");
        int defaults = 0;
        for (EffectMappingEntry m : allDynamics) {
            if (isOldDefault(m)) {
                defaults++;
            } else {
                dynamics.add(m);
            }
        }
        if (statics.isEmpty() && allDynamics.isEmpty() && TOML_HAS_MAPPINGS.matcher(text).find()) {
            EffectificationLogger.error("config/effectification/" + TOML + " (Effectification 2.0) has mappings, but"
                + " none of them could be read; it is left as it is. Move its mappings to static_mappings.json and"
                + " mappings/*.json by hand");
            return;
        }

        boolean ok = true;
        if (!statics.isEmpty()) {
            ok &= merge(dir.resolve(EffectificationConfig.STATIC_FILE), statics, toml);
        }
        if (!dynamics.isEmpty()) {
            ok &= merge(dir.resolve(EffectificationConfig.MAPPINGS_DIR).resolve(CONVERTED), dynamics, toml);
        }
        Object level = debug.get("logLevel");
        LogLevel parsed = level == null ? null : LogLevel.parse(level.toString());
        if (parsed != null && !Files.exists(dir.resolve(EffectificationConfig.SETTINGS_FILE))) {
            ok &= EffectificationConfig.writeSettings(dir, parsed);
        }
        if (!ok) {
            EffectificationLogger.error("Could not finish converting config/effectification/" + TOML
                + " (Effectification 2.0), see the warnings above. It is left in place and converted again at the next"
                + " start");
            return;
        }
        Files.move(toml, toml.resolveSibling(TOML + ".old"), StandardCopyOption.REPLACE_EXISTING);
        List<String> parts = new ArrayList<>();
        if (!statics.isEmpty()) parts.add(statics.size() + " static mappings to " + EffectificationConfig.STATIC_FILE);
        if (!dynamics.isEmpty()) parts.add(dynamics.size() + " mappings to " + EffectificationConfig.MAPPINGS_DIR + "/"
            + CONVERTED);
        if (defaults > 0) parts.add(defaults + " old built-in mappings left out (the mod has them)");
        if (!problems.isEmpty()) parts.add(problems.size() + " parts could not be read - see above");
        EffectificationLogger.summary("Converted config/effectification/" + TOML + " (Effectification 2.0)"
            + (parts.isEmpty() ? "" : ": " + String.join(", ", parts)) + ". The old file is now " + TOML + ".old");
    }

    private static void migrateOldJson(Path dir, Path json) throws IOException {
        JsonElement root = EffectificationConfig.readJson(json);
        JsonArray list = root.isJsonArray() ? root.getAsJsonArray()
            : root.isJsonObject() && root.getAsJsonObject().has("mappings") ? root.getAsJsonObject().getAsJsonArray("mappings")
            : new JsonArray();
        List<EffectMappingEntry> statics = new ArrayList<>();
        int defaults = 0;
        int index = 0;
        for (JsonElement e : list) {
            index++;
            if (!e.isJsonObject()) {
                EffectificationLogger.warn("config/effectification/" + OLD_JSON + ", mapping " + index + " is not a JSON"
                    + " object: skipped");
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            Map<String, Object> table = new LinkedHashMap<>();
            for (String key : o.keySet()) {
                JsonElement v = o.get(key);
                if (v.isJsonObject() && v.getAsJsonObject().has("storedValue")) v = v.getAsJsonObject().get("storedValue");
                if (v.isJsonPrimitive()) {
                    table.put(key, v.getAsJsonPrimitive().isBoolean() ? (Object) v.getAsBoolean()
                        : v.getAsJsonPrimitive().isNumber() ? (Object) v.getAsDouble() : v.getAsString());
                }
            }
            EffectMappingEntry entry = entry(table);
            if (entry.getSourceEffect().isEmpty() || entry.getTargetEffect().isEmpty()) {
                EffectificationLogger.warn("config/effectification/" + OLD_JSON + ", mapping " + index + " has no \""
                    + (entry.getSourceEffect().isEmpty() ? "sourceEffect" : "targetEffect") + "\": skipped");
            } else if (entry.isWildcard() && isOldDefault(entry)) {
                defaults++; // a pattern cannot work as a static mapping, and the mod's data pack has it
            } else {
                statics.add(entry);
            }
        }
        boolean ok = statics.isEmpty() || merge(dir.resolve(EffectificationConfig.STATIC_FILE), statics, json);
        if (!ok) {
            EffectificationLogger.error("Could not finish converting config/effectification/" + OLD_JSON
                + " (Effectification 1.x), see the warnings above. It is left in place and converted again at the next"
                + " start");
            return;
        }
        Files.move(json, json.resolveSibling(OLD_JSON + ".old"), StandardCopyOption.REPLACE_EXISTING);
        List<String> parts = new ArrayList<>();
        if (!statics.isEmpty()) parts.add(statics.size() + " static mappings to " + EffectificationConfig.STATIC_FILE);
        if (defaults > 0) parts.add(defaults + " old built-in mappings left out (the mod has them)");
        EffectificationLogger.summary("Converted config/effectification/" + OLD_JSON + " (Effectification 1.x)"
            + (parts.isEmpty() ? "" : ": " + String.join(", ", parts)) + ". The old file is now " + OLD_JSON + ".old");
    }

    /**
     * Writes {@code mappings} to the mapping file {@code file}: as the whole list when it has none yet, otherwise added
     * at the end of its list, without the mappings it already has (compared with {@link #key}). False, with a warning,
     * when the file could not be read or written.
     */
    private static boolean merge(Path file, List<EffectMappingEntry> mappings, Path from) {
        try {
            JsonObject root = null;
            List<EffectMappingEntry> existing = List.of();
            if (Files.exists(file)) {
                JsonElement parsed = EffectificationConfig.readJson(file);
                if (!parsed.isJsonObject()) {
                    throw new IOException("it is not a JSON object like {\"mappings\": [...]}");
                }
                root = parsed.getAsJsonObject();
                JsonElement list = root.get("mappings");
                if (list != null && !list.isJsonArray()) {
                    throw new IOException("its \"mappings\" is not a list");
                }
                existing = MappingFiles.parse(root, file.toString(), message -> {});
            }
            if (root == null) root = new JsonObject();
            Set<String> seen = new HashSet<>();
            for (EffectMappingEntry m : existing) seen.add(key(m));
            List<EffectMappingEntry> added = new ArrayList<>();
            for (EffectMappingEntry m : mappings) {
                if (seen.add(key(m))) added.add(m);
            }
            if (!existing.isEmpty()) {
                int already = mappings.size() - added.size();
                EffectificationLogger.info(file.getFileName() + " already had mappings: added " + added.size()
                    + " from " + from.getFileName() + (already > 0 ? ", " + already + " were already there" : ""));
            }
            if (added.isEmpty()) return true;
            JsonArray list = root.has("mappings") ? root.getAsJsonArray("mappings") : new JsonArray();
            list.addAll(MappingFiles.toJson(added).getAsJsonArray("mappings"));
            root.add("mappings", list);
            EffectificationConfig.writeJson(file, root);
            return true;
        } catch (IOException | RuntimeException e) {
            EffectificationLogger.warn("Could not add the mappings of " + from.getFileName() + " to "
                + EffectificationConfig.display(file) + ": " + EffectificationConfig.reason(e));
            return false;
        }
    }

    /**
     * What makes two mappings the same, whatever the spelling: the main pattern, the exceptions in any order, the
     * targets in their order, the mode, the multiplier and the extra/discard tick effects in any order.
     */
    static String key(EffectMappingEntry m) {
        return norm(m.getMainPattern()) + "|" + sorted(m.getExclusionPatterns()) + "|" + norm(m.getTargetEffects())
            + "|" + m.getMode() + "|" + m.getAmplifierMultiplier() + "|" + sorted(m.getExtraApplyEffectTickList())
            + "|" + sorted(m.getDiscardEffectTickList());
    }

    private static String norm(String s) {
        return s.trim().toLowerCase(Locale.ROOT);
    }

    private static List<String> norm(List<String> values) {
        List<String> out = new ArrayList<>();
        for (String v : values) out.add(norm(v));
        return out;
    }

    private static List<String> sorted(List<String> values) {
        List<String> out = norm(values);
        out.sort(null);
        return out;
    }

    static boolean isOldDefault(EffectMappingEntry m) {
        return OLD_DEFAULT_KEYS.contains(key(m));
    }

    private static List<EffectMappingEntry> entries(List<Map<String, Object>> tables, String name) {
        List<EffectMappingEntry> out = new ArrayList<>();
        if (tables == null) return out;
        int index = 0;
        for (Map<String, Object> t : tables) {
            index++;
            EffectMappingEntry e = entry(t);
            if (e.getSourceEffect().isEmpty() || e.getTargetEffect().isEmpty()) {
                EffectificationLogger.warn("config/effectification/" + TOML + ", " + name + " entry " + index
                    + " has no \"" + (e.getSourceEffect().isEmpty() ? "sourceEffect" : "targetEffect") + "\": skipped");
            } else {
                out.add(e);
            }
        }
        return out;
    }

    private static EffectMappingEntry entry(Map<String, Object> t) {
        Object mult = t.get("amplifierMultiplier");
        return new EffectMappingEntry(str(t.get("sourceEffect")), str(t.get("targetEffect")),
            mult instanceof Number n ? n.doubleValue() : 1.0, Boolean.TRUE.equals(t.get("onlyVisualChange")),
            Boolean.TRUE.equals(t.get("unidirectional")), str(t.get("extraApplyEffectTick")),
            str(t.get("discardEffectTick")), "");
    }

    private static String str(Object o) {
        if (o instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object item : list) parts.add(str(item));
            return String.join(", ", parts);
        }
        return o == null ? "" : o.toString();
    }

    static void parseToml(String text, Map<String, List<Map<String, Object>>> tables, Map<String, Object> debug) {
        parseToml(text, tables, debug, new ArrayList<>());
    }

    /**
     * The part of TOML that Fzzy Config writes, and a little more: {@code [table]}, {@code [[array.of.tables]]},
     * {@code key = value} (also dotted keys) with basic, literal and multi-line strings, numbers, booleans, arrays and
     * inline tables, and {@code #} comments (also after a header or a value). {@code [[staticMappings]]} /
     * {@code [[dynamicMappings]]} (by the last part of the header) and {@code staticMappings = [{...}, ...]} go to
     * {@code tables}; the keys of {@code [debug]} to {@code debug}. Every part that could not be read is described in
     * {@code problems} (with its line) and skipped.
     */
    static void parseToml(String text, Map<String, List<Map<String, Object>>> tables, Map<String, Object> debug,
                          List<String> problems) {
        new Toml(EffectificationConfig.stripBom(text), tables, debug, problems).document();
    }

    private static final class Toml {
        private final String s;
        private final Map<String, List<Map<String, Object>>> tables;
        private final Map<String, Object> debug;
        private final List<String> problems;
        private int i;

        Toml(String s, Map<String, List<Map<String, Object>>> tables, Map<String, Object> debug, List<String> problems) {
            this.s = s;
            this.tables = tables;
            this.debug = debug;
            this.problems = problems;
        }

        void document() {
            Map<String, Object> current = new LinkedHashMap<>();
            while (true) {
                skipBlank(true);
                if (i >= s.length()) return;
                int start = i;
                try {
                    if (s.charAt(i) == '[') {
                        boolean array = s.startsWith("[[", i);
                        i += array ? 2 : 1;
                        List<String> name = key();
                        skipBlank(false);
                        String close = array ? "]]" : "]";
                        if (!s.startsWith(close, i)) throw error("expected " + close);
                        i += close.length();
                        endOfLine();
                        String last = name.get(name.size() - 1);
                        if (array) {
                            current = new LinkedHashMap<>();
                            tables.computeIfAbsent(last, k -> new ArrayList<>()).add(current);
                        } else {
                            current = last.equals("debug") ? debug : new LinkedHashMap<>();
                        }
                    } else {
                        List<String> key = key();
                        skipBlank(false);
                        if (i >= s.length() || s.charAt(i) != '=') throw error("expected =");
                        i++;
                        skipBlank(false);
                        Object value = value();
                        endOfLine();
                        put(current, key, value);
                    }
                } catch (IllegalStateException e) {
                    problems.add("line " + line(start) + ": " + e.getMessage() + ", skipped");
                    i = Math.max(i, start + 1);
                    skipLine();
                }
            }
        }

        private void put(Map<String, Object> current, List<String> key, Object value) {
            String last = key.get(key.size() - 1);
            if ((last.equals("staticMappings") || last.equals("dynamicMappings")) && value instanceof List<?> list) {
                List<Map<String, Object>> rows = tables.computeIfAbsent(last, k -> new ArrayList<>());
                int index = 0;
                for (Object item : list) {
                    index++;
                    if (item instanceof Map<?, ?> map) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        for (Map.Entry<?, ?> e : map.entrySet()) row.put(String.valueOf(e.getKey()), e.getValue());
                        rows.add(row);
                    } else {
                        problems.add(last + " item " + index + " is not a table {...}, skipped");
                    }
                }
            } else if (key.size() > 1 && key.get(0).equals("debug")) {
                debug.put(last, value);
            } else {
                current.put(last, value);
            }
        }

        private List<String> key() {
            List<String> parts = new ArrayList<>();
            while (true) {
                skipBlank(false);
                if (i >= s.length()) throw error("expected a key");
                char c = s.charAt(i);
                if (c == '"') {
                    parts.add(basicString());
                } else if (c == '\'') {
                    parts.add(literalString());
                } else {
                    int start = i;
                    while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_'
                        || s.charAt(i) == '-')) i++;
                    if (i == start) throw error("expected a key, found '" + c + "'");
                    parts.add(s.substring(start, i));
                }
                skipBlank(false);
                if (i < s.length() && s.charAt(i) == '.') {
                    i++;
                } else {
                    return parts;
                }
            }
        }

        private Object value() {
            if (i >= s.length()) throw error("expected a value");
            char c = s.charAt(i);
            if (s.startsWith("\"\"\"", i)) return multilineString(true);
            if (s.startsWith("'''", i)) return multilineString(false);
            if (c == '"') return basicString();
            if (c == '\'') return literalString();
            if (c == '[') {
                i++;
                List<Object> list = new ArrayList<>();
                while (true) {
                    skipBlank(true);
                    if (i >= s.length()) throw error("unclosed [");
                    if (s.charAt(i) == ']') {
                        i++;
                        return list;
                    }
                    list.add(value());
                    skipBlank(true);
                    if (i < s.length() && s.charAt(i) == ',') {
                        i++;
                    } else if (i >= s.length() || s.charAt(i) != ']') {
                        throw error("expected , or ] in a list");
                    }
                }
            }
            if (c == '{') {
                i++;
                Map<String, Object> table = new LinkedHashMap<>();
                while (true) {
                    skipBlank(true);
                    if (i >= s.length()) throw error("unclosed {");
                    if (s.charAt(i) == '}') {
                        i++;
                        return table;
                    }
                    List<String> key = key();
                    skipBlank(false);
                    if (i >= s.length() || s.charAt(i) != '=') throw error("expected = in a table");
                    i++;
                    skipBlank(false);
                    table.put(key.get(key.size() - 1), value());
                    skipBlank(true);
                    if (i < s.length() && s.charAt(i) == ',') {
                        i++;
                    } else if (i >= s.length() || s.charAt(i) != '}') {
                        throw error("expected , or } in a table");
                    }
                }
            }
            int start = i;
            while (i < s.length() && ",]}#\r\n".indexOf(s.charAt(i)) < 0) i++;
            String token = s.substring(start, i).trim();
            if (token.isEmpty()) throw error("expected a value");
            if (token.equals("true")) return Boolean.TRUE;
            if (token.equals("false")) return Boolean.FALSE;
            String number = token.replace("_", "");
            try {
                if (number.startsWith("0x")) return (double) Long.parseLong(number.substring(2), 16);
                return Double.parseDouble(number);
            } catch (NumberFormatException e) {
                return token; // a date or something else: kept as text
            }
        }

        private String basicString() {
            i++; // "
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\n') throw error("unclosed string");
                if (c == '\\') {
                    escape(sb);
                } else {
                    sb.append(c);
                }
            }
            throw error("unclosed string");
        }

        private String literalString() {
            i++; // '
            int end = s.indexOf('\'', i);
            int newline = s.indexOf('\n', i);
            if (end < 0 || (newline >= 0 && newline < end)) throw error("unclosed string");
            String out = s.substring(i, end);
            i = end + 1;
            return out;
        }

        private String multilineString(boolean basic) {
            String quote = basic ? "\"\"\"" : "'''";
            i += 3;
            if (s.startsWith("\r\n", i)) i += 2;
            else if (i < s.length() && s.charAt(i) == '\n') i++;
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                if (s.startsWith(quote, i)) {
                    i += 3;
                    // up to two more quotes right before the closing ones belong to the text
                    for (int k = 0; k < 2 && i < s.length() && s.charAt(i) == quote.charAt(0); k++) {
                        sb.append(s.charAt(i++));
                    }
                    return sb.toString();
                }
                char c = s.charAt(i++);
                if (basic && c == '\\') {
                    int save = i;
                    while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\t')) i++;
                    if (i < s.length() && (s.charAt(i) == '\n' || s.charAt(i) == '\r')) {
                        // a line-ending backslash: the line end and the blanks after it are left out
                        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
                    } else {
                        i = save;
                        escape(sb);
                    }
                } else if (c != '\r') {
                    sb.append(c);
                }
            }
            throw error("unclosed " + quote + " string");
        }

        /** The escape after a backslash (already read). */
        private void escape(StringBuilder sb) {
            if (i >= s.length()) throw error("unclosed string");
            char n = s.charAt(i++);
            switch (n) {
                case 'n' -> sb.append('\n');
                case 't' -> sb.append('\t');
                case 'r' -> sb.append('\r');
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'u', 'U' -> {
                    int length = n == 'u' ? 4 : 8;
                    if (i + length > s.length()) throw error("bad \\" + n + " escape");
                    try {
                        sb.appendCodePoint(Integer.parseInt(s.substring(i, i + length), 16));
                    } catch (IllegalArgumentException e) {
                        throw error("bad \\" + n + " escape");
                    }
                    i += length;
                }
                default -> sb.append(n);
            }
        }

        /** Spaces and tabs; with {@code lines} also line ends and comments. */
        private void skipBlank(boolean lines) {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\t') {
                    i++;
                } else if (lines && (c == '\n' || c == '\r')) {
                    i++;
                } else if (lines && c == '#') {
                    skipLine();
                } else {
                    return;
                }
            }
        }

        /** Only blanks and a comment may follow a header or a value on its line. */
        private void endOfLine() {
            skipBlank(false);
            if (i < s.length() && s.charAt(i) == '#') skipLine();
            if (i < s.length() && s.charAt(i) != '\n' && s.charAt(i) != '\r') {
                throw error("unexpected text '" + s.substring(i, Math.min(s.length(), i + 20)).trim() + "'");
            }
        }

        private void skipLine() {
            while (i < s.length() && s.charAt(i) != '\n') i++;
        }

        private int line(int index) {
            int line = 1;
            for (int k = 0; k < index && k < s.length(); k++) {
                if (s.charAt(k) == '\n') line++;
            }
            return line;
        }

        private IllegalStateException error(String message) {
            return new IllegalStateException(message);
        }
    }
}
