package dev.utherhel.effectification.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.utherhel.effectification.EffectificationLogger;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Moves the settings of Effectification 2.0 ({@code config/effectification/effectification.toml}, written by Fzzy
 * Config) and 1.x ({@code config/effectification/effect_mappings.json}) to the files of 2.1, once, when the game
 * starts: the static mappings to {@code static_mappings.json}, the dynamic ones to {@code mappings/converted.json} (the
 * old built-in mappings are left out: the mod's data pack has them), the log level to {@code effectification.json}.
 * The old file is renamed to {@code <name>.old}.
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

    private LegacyConfig() {
    }

    public static void migrate(Path dir) {
        Path toml = dir.resolve(TOML);
        if (Files.exists(toml)) {
            try {
                migrateToml(dir, toml);
            } catch (Exception e) {
                EffectificationLogger.error("Could not convert " + toml + " to the 2.1 files: " + e.getMessage()
                    + ". Move its mappings to config/effectification/ by hand (see the mod page).", e);
            }
        }
        Path json = dir.resolve(OLD_JSON);
        if (Files.exists(json)) {
            try {
                migrateOldJson(dir, json);
            } catch (Exception e) {
                EffectificationLogger.error("Could not convert " + json + ": " + e.getMessage(), e);
            }
        }
    }

    private static void migrateToml(Path dir, Path toml) throws IOException {
        Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();
        Map<String, Object> debug = new LinkedHashMap<>();
        parseToml(Files.readString(toml, StandardCharsets.UTF_8), tables, debug);

        List<EffectMappingEntry> statics = entries(tables.get("staticMappings"));
        List<EffectMappingEntry> dynamics = new ArrayList<>();
        int defaults = 0;
        for (EffectMappingEntry m : entries(tables.get("dynamicMappings"))) {
            if (isOldDefault(m)) {
                defaults++;
            } else {
                dynamics.add(m);
            }
        }
        if (!statics.isEmpty()) {
            Path file = dir.resolve(EffectificationConfig.STATIC_FILE);
            if (Files.exists(file) && !EffectificationConfig.hasNoMappings(file)) {
                EffectificationLogger.warn("Not converting the static mappings of " + toml + ": " + file + " exists");
            } else {
                EffectificationConfig.write(file, MappingFiles.toJson(statics));
            }
        }
        if (!dynamics.isEmpty()) {
            Path file = dir.resolve(EffectificationConfig.MAPPINGS_DIR).resolve(CONVERTED);
            if (Files.exists(file)) {
                EffectificationLogger.warn("Not converting the dynamic mappings of " + toml + ": " + file + " exists");
            } else {
                EffectificationConfig.write(file, MappingFiles.toJson(dynamics));
            }
        }
        Object level = debug.get("logLevel");
        LogLevel parsed = level == null ? null : LogLevel.parse(level.toString());
        if (parsed != null && !Files.exists(dir.resolve(EffectificationConfig.SETTINGS_FILE))) {
            EffectificationConfig.writeSettings(dir, parsed);
        }
        Files.move(toml, toml.resolveSibling(TOML + ".old"), StandardCopyOption.REPLACE_EXISTING);
        EffectificationLogger.summary("Converted " + toml.getFileName() + " (Effectification 2.0): " + statics.size()
            + " static mappings to " + EffectificationConfig.STATIC_FILE + ", " + dynamics.size()
            + " dynamic mappings to " + EffectificationConfig.MAPPINGS_DIR + "/" + CONVERTED + " (" + defaults
            + " old built-in ones left out: the mod's data pack has them). The old file is now " + TOML + ".old.");
    }

    private static void migrateOldJson(Path dir, Path json) throws IOException {
        JsonElement root = JsonParser.parseString(Files.readString(json, StandardCharsets.UTF_8));
        JsonArray list = root.isJsonArray() ? root.getAsJsonArray()
            : root.isJsonObject() && root.getAsJsonObject().has("mappings") ? root.getAsJsonObject().getAsJsonArray("mappings")
            : new JsonArray();
        List<EffectMappingEntry> statics = new ArrayList<>();
        for (JsonElement e : list) {
            if (!e.isJsonObject()) continue;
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
            if (!entry.getSourceEffect().isEmpty() && !entry.getTargetEffect().isEmpty()) statics.add(entry);
        }
        Path file = dir.resolve(EffectificationConfig.STATIC_FILE);
        if (!statics.isEmpty() && (!Files.exists(file) || EffectificationConfig.hasNoMappings(file))) {
            EffectificationConfig.write(file, MappingFiles.toJson(statics));
        }
        Files.move(json, json.resolveSibling(OLD_JSON + ".old"), StandardCopyOption.REPLACE_EXISTING);
        EffectificationLogger.summary("Converted " + OLD_JSON + " (Effectification 1.x): " + statics.size()
            + " mappings to " + EffectificationConfig.STATIC_FILE + ".");
    }

    private static boolean isOldDefault(EffectMappingEntry m) {
        for (String[] d : OLD_DEFAULTS) {
            if (m.sameAs(new EffectMappingEntry(d[0], d[1]))) return true;
        }
        return false;
    }

    private static List<EffectMappingEntry> entries(List<Map<String, Object>> tables) {
        List<EffectMappingEntry> out = new ArrayList<>();
        if (tables == null) return out;
        for (Map<String, Object> t : tables) {
            EffectMappingEntry e = entry(t);
            if (!e.getSourceEffect().isEmpty() && !e.getTargetEffect().isEmpty()) out.add(e);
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
        return o == null ? "" : o.toString();
    }

    /**
     * The part of TOML that Fzzy Config writes: {@code [table]}, {@code [[array.of.tables]]}, {@code key = value} with
     * strings, numbers and booleans. Everything else (inline arrays such as {@code dynamicMappings = []}) is skipped.
     */
    static void parseToml(String text, Map<String, List<Map<String, Object>>> tables, Map<String, Object> debug) {
        Map<String, Object> current = null;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("[[") && line.endsWith("]]")) {
                String name = line.substring(2, line.length() - 2).trim();
                current = new LinkedHashMap<>();
                tables.computeIfAbsent(name, k -> new ArrayList<>()).add(current);
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                String name = line.substring(1, line.length() - 1).trim();
                current = name.equals("debug") ? debug : null;
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0 || current == null) continue;
            String key = line.substring(0, eq).trim();
            if (key.length() > 1 && (key.startsWith("\"") || key.startsWith("'"))) key = key.substring(1, key.length() - 1);
            Object value = value(line.substring(eq + 1).trim());
            if (value != null) current.put(key, value);
        }
    }

    private static Object value(String v) {
        if (v.startsWith("\"")) {
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < v.length(); i++) {
                char c = v.charAt(i);
                if (c == '"') return sb.toString();
                if (c == '\\' && i + 1 < v.length()) {
                    char n = v.charAt(++i);
                    switch (n) {
                        case 'n' -> sb.append('\n');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (i + 4 < v.length()) {
                                sb.append((char) Integer.parseInt(v.substring(i + 1, i + 5), 16));
                                i += 4;
                            }
                        }
                        default -> sb.append(n);
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
        if (v.startsWith("'")) {
            int end = v.indexOf('\'', 1);
            return end > 0 ? v.substring(1, end) : v.substring(1);
        }
        String plain = v.contains("#") ? v.substring(0, v.indexOf('#')).trim() : v;
        if (plain.equals("true")) return Boolean.TRUE;
        if (plain.equals("false")) return Boolean.FALSE;
        try {
            return Double.parseDouble(plain.replace("_", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
