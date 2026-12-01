package dev.utherhel.effectification.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The format of a mapping file: {@code {"mappings": [ {...}, ... ]}}, the same for data packs
 * ({@code data/<namespace>/effectification/mappings/*.json}), {@code config/effectification/mappings/*.json},
 * {@code config/effectification/static_mappings.json} and the copy the server sends to its players.
 *
 * <pre>
 * {
 *   "source": "*:stun*",                        an id, or a pattern with *; or "sources": [...]
 *   "exclude": ["*:stun*_immunity"],             ids/patterns the source skips (also "!x" after the source)
 *   "targets": ["relics:stun", "goety:stunned"], the first installed one is used; or "target": "a, b"
 *   "amplifierMultiplier": 1.0,                  the level is multiplied by it (0 - 255)
 *   "mode": "bidirectional",                     or "unidirectional", "onlyVisualChange"
 *   "extraApplyEffectTick": ["..."],             effects that also tick while the converted effect is active
 *   "discardEffectTick": ["..."]                 effects whose tick is blocked
 * }
 * </pre>
 */
public final class MappingFiles {

    public static final Set<String> FIELDS = Set.of(
        "source", "sources", "exclude", "target", "targets", "amplifierMultiplier", "mode",
        "extraApplyEffectTick", "discardEffectTick", "comment", "_comment"
    );
    public static final List<String> MODES = List.of("bidirectional", "unidirectional", "onlyVisualChange");

    private MappingFiles() {
    }

    /**
     * The mappings of one file. Every problem is passed to {@code problems} (one sentence that names the file and the
     * mapping); a mapping with a problem is skipped, an unknown field is only reported.
     */
    public static List<EffectMappingEntry> parse(JsonElement root, String file, Consumer<String> problems) {
        return parse(root, file, problems, problems);
    }

    /**
     * {@link #parse(JsonElement, String, Consumer)} with the two kinds of problems apart: {@code skipped} gets the
     * mappings (or the whole file) that could not be used, {@code warnings} the rest (an unknown field).
     */
    public static List<EffectMappingEntry> parse(JsonElement root, String file, Consumer<String> skipped,
                                                 Consumer<String> warnings) {
        Consumer<String> problems = skipped;
        List<EffectMappingEntry> out = new ArrayList<>();
        if (root == null || !root.isJsonObject()) {
            problems.accept(file + " is not a JSON object like {\"mappings\": [...]}: skipped");
            return out;
        }
        JsonElement list = root.getAsJsonObject().get("mappings");
        if (list == null || !list.isJsonArray()) {
            problems.accept(file + " has no \"mappings\" list: skipped");
            return out;
        }
        int index = 0;
        for (JsonElement element : list.getAsJsonArray()) {
            index++;
            String where = file + ", mapping " + index;
            if (!element.isJsonObject()) {
                problems.accept(where + " is not a JSON object: skipped");
                continue;
            }
            try {
                parseMapping(element.getAsJsonObject(), where, problems, warnings, out);
            } catch (WrongType e) {
                problems.accept(where + ": " + e.getMessage() + ": skipped");
            } catch (RuntimeException e) {
                problems.accept(where + " could not be read: skipped");
            }
        }
        return out;
    }

    private static void parseMapping(JsonObject obj, String where, Consumer<String> problems,
                                     Consumer<String> warnings, List<EffectMappingEntry> out) {
        for (String key : obj.keySet()) {
            if (!FIELDS.contains(key)) {
                warnings.accept(where + ": unknown field \"" + key + "\" is ignored" + suggest(key));
            }
        }
        List<String> sources = strings(obj, "sources", false);
        sources.addAll(strings(obj, "source", false));
        if (sources.isEmpty()) {
            problems.accept(where + " has no \"source\" or \"sources\": skipped");
            return;
        }
        List<String> targets = strings(obj, "targets", true);
        targets.addAll(strings(obj, "target", true));
        if (targets.isEmpty()) {
            problems.accept(where + " (" + sources.get(0) + ") has no \"target\" or \"targets\": skipped");
            return;
        }
        double multiplier = 1.0;
        JsonElement m = obj.get("amplifierMultiplier");
        if (m != null && !m.isJsonNull()) {
            Double number = number(m);
            if (number == null) {
                problems.accept(where + " (" + sources.get(0) + "): amplifierMultiplier must be a number, not "
                    + shown(m) + ": skipped");
                return;
            }
            multiplier = number;
        }
        if (!Double.isFinite(multiplier) || multiplier < 0) {
            problems.accept(where + " (" + sources.get(0) + "): amplifierMultiplier must be 0 or more, not "
                + shown(m) + ": skipped");
            return;
        }
        String mode = "bidirectional";
        JsonElement modeElement = obj.get("mode");
        if (modeElement != null && !modeElement.isJsonNull()) {
            if (!modeElement.isJsonPrimitive() || !modeElement.getAsJsonPrimitive().isString()) {
                problems.accept(where + " (" + sources.get(0) + "): \"mode\" must be text, one of "
                    + String.join(", ", MODES) + ", not " + shown(modeElement) + ": skipped");
                return;
            }
            mode = canonicalMode(modeElement.getAsString());
            if (mode == null) {
                problems.accept(where + " (" + sources.get(0) + "): unknown mode \"" + modeElement.getAsString()
                    + "\"; use one of " + String.join(", ", MODES) + ": skipped");
                return;
            }
        }
        StringBuilder exclusions = new StringBuilder();
        for (String exclude : strings(obj, "exclude", false)) {
            exclusions.append(" !").append(exclude.startsWith("!") ? exclude.substring(1).trim() : exclude);
        }
        String extra = String.join(", ", strings(obj, "extraApplyEffectTick", true));
        String discard = String.join(", ", strings(obj, "discardEffectTick", true));
        for (String source : sources) {
            out.add(new EffectMappingEntry(source + exclusions, String.join(", ", targets), multiplier,
                mode.equals("onlyVisualChange"), mode.equals("unidirectional"), extra, discard, where));
        }
    }

    /** A string or a list of strings; {@code commas}: a string may hold several, separated by commas. */
    private static List<String> strings(JsonObject obj, String key, boolean commas) {
        List<String> out = new ArrayList<>();
        JsonElement e = obj.get(key);
        if (e == null || e.isJsonNull()) {
            return out;
        }
        if (e.isJsonArray()) {
            for (JsonElement item : e.getAsJsonArray()) {
                if (item.isJsonNull()) continue;
                if (!isText(item)) {
                    throw new WrongType("\"" + key + "\" must be effect IDs (text), not " + shown(item));
                }
                add(out, item.getAsString(), commas);
            }
        } else if (isText(e)) {
            add(out, e.getAsString(), commas);
        } else {
            throw new WrongType("\"" + key + "\" must be an effect ID (text) or a list of them, not " + shown(e));
        }
        return out;
    }

    /** A field of the wrong JSON type: the message says which field and what it holds, in words. */
    private static final class WrongType extends RuntimeException {
        WrongType(String message) {
            super(message);
        }
    }

    /** Text or a number (an ID written without quotes is not possible, but "1" and 1 read the same). */
    private static boolean isText(JsonElement e) {
        return e.isJsonPrimitive() && !e.getAsJsonPrimitive().isBoolean();
    }

    /** A number, or text that holds one; null otherwise. */
    private static Double number(JsonElement e) {
        if (!e.isJsonPrimitive() || e.getAsJsonPrimitive().isBoolean()) return null;
        try {
            return e.getAsDouble();
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** A JSON value as a person reads it: "abc" for text, a list, an object, or the number / true / false itself. */
    static String shown(JsonElement e) {
        if (e == null || e.isJsonNull()) return "empty";
        if (e.isJsonArray()) return "a list";
        if (e.isJsonObject()) return "an object {...}";
        if (e.getAsJsonPrimitive().isString()) return "\"" + e.getAsString() + "\"";
        return e.getAsString();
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

    /** The canonical mode among {@link #MODES}, ignoring case, spaces, '-' and '_'; null when it is none of them. */
    public static String canonicalMode(String value) {
        String key = squash(value);
        for (String option : MODES) {
            if (squash(option).equals(key)) return option;
        }
        return null;
    }

    private static String squash(String value) {
        return value.replace("_", "").replace("-", "").replace(" ", "").toLowerCase(Locale.ROOT);
    }

    /** ", did you mean 'x'?" for a field name one or two letters away from a known one. */
    private static String suggest(String key) {
        String best = null;
        int bestDistance = 3;
        for (String option : FIELDS) {
            int d = distance(key.toLowerCase(Locale.ROOT), option.toLowerCase(Locale.ROOT));
            if (d < bestDistance) {
                bestDistance = d;
                best = option;
            }
        }
        return best == null ? "" : "; did you mean \"" + best + "\"?";
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    /** The mappings as a mapping file (one object per mapping; the exceptions stay in "source"). */
    public static JsonObject toJson(List<EffectMappingEntry> mappings) {
        JsonArray list = new JsonArray();
        for (EffectMappingEntry m : mappings) {
            JsonObject o = new JsonObject();
            o.addProperty("source", m.getSourceEffect());
            JsonArray targets = new JsonArray();
            for (String t : m.getTargetEffects()) targets.add(t);
            o.add("targets", targets);
            if (m.getAmplifierMultiplier() != 1.0) o.addProperty("amplifierMultiplier", m.getAmplifierMultiplier());
            if (!m.getMode().equals("bidirectional")) o.addProperty("mode", m.getMode());
            if (!m.getExtraApplyEffectTickList().isEmpty()) o.add("extraApplyEffectTick", array(m.getExtraApplyEffectTickList()));
            if (!m.getDiscardEffectTickList().isEmpty()) o.add("discardEffectTick", array(m.getDiscardEffectTickList()));
            list.add(o);
        }
        JsonObject root = new JsonObject();
        root.add("mappings", list);
        return root;
    }

    private static JsonArray array(List<String> values) {
        JsonArray a = new JsonArray();
        for (String v : values) a.add(v);
        return a;
    }
}
