package dev.utherhel.effectification.config;

import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.util.EffectUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Checks the mappings against the effects that are actually registered, so a typo is told apart from a mapping for a
 * mod that is simply not installed: the first is a problem (logged as a warning with the file and the mapping), the
 * second only makes the mapping wait (logged at ALL).
 */
public final class MappingCheck {

    /** An effect id; a pattern is checked with every {@code *} replaced by a letter. */
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern ONLY_STARS = Pattern.compile("\\*+");

    private MappingCheck() {
    }

    /** What happens with one mapping on this game. */
    public enum State { ACTIVE, WAITING, PROBLEM }

    public record Result(State state, String message) {
    }

    public static Result check(EffectMappingEntry mapping, boolean isStatic) {
        return check(mapping, isStatic, namespaces());
    }

    /** {@link #check(EffectMappingEntry, boolean)} with the namespaces of the registered effects worked out once. */
    public static Result check(EffectMappingEntry mapping, boolean isStatic, Set<String> namespaces) {
        String main = mapping.getMainPattern();
        if (main.isEmpty()) {
            return new Result(State.PROBLEM, "\"source\" is empty");
        }
        if (mapping.getTargetEffects().isEmpty()) {
            return new Result(State.PROBLEM, "\"targets\" is empty");
        }
        String error = syntaxError("source", main, true);
        if (error != null) {
            return new Result(State.PROBLEM, error);
        }
        if (matchesEverything(main)) {
            return new Result(State.PROBLEM, "source \"" + main + "\" would convert every effect: ignored");
        }
        for (String exclude : mapping.getExclusionPatterns()) {
            error = syntaxError("exclude", exclude, true);
            if (error != null) {
                return new Result(State.PROBLEM, error);
            }
        }
        for (String t : mapping.getTargetEffects()) {
            if (t.contains("*")) {
                return new Result(State.PROBLEM, "target \"" + t + "\" cannot contain *: name the effect itself");
            }
            error = syntaxError("target", t, false);
            if (error != null) {
                return new Result(State.PROBLEM, error);
            }
        }
        // field name -> the IDs and patterns it names
        List<String[]> ticks = new ArrayList<>();
        for (String s : mapping.getExtraApplyEffectTickList()) ticks.add(new String[]{"extraApplyEffectTick", s});
        for (String s : mapping.getDiscardEffectTickList()) {
            int bang = s.indexOf('!');
            ticks.add(new String[]{"discardEffectTick", (bang < 0 ? s : s.substring(0, bang)).trim()});
            if (bang >= 0) {
                for (String part : s.substring(bang + 1).split("!")) {
                    if (!part.trim().isEmpty()) ticks.add(new String[]{"discardEffectTick", part.trim()});
                }
            }
        }
        for (String[] tick : ticks) {
            error = syntaxError(tick[0], tick[1], true);
            if (error != null) {
                return new Result(State.PROBLEM, error);
            }
        }
        for (String[] tick : ticks) {
            String id = tick[1];
            if (!id.contains("*") && EffectUtils.getEffectByName(id) == null && namespaces.contains(namespace(id))) {
                return new Result(State.PROBLEM, tick[0] + ": there is no effect \"" + id + "\" although its mod is"
                    + " installed; check the spelling");
            }
        }

        // the targets: the first installed one is used
        if (mapping.getResolvedTargetEffect() == null) {
            List<String> typos = new ArrayList<>();
            for (String t : mapping.getTargetEffects()) {
                if (namespaces.contains(namespace(t))) typos.add(t);
            }
            if (!typos.isEmpty()) {
                return new Result(State.PROBLEM, "there is no effect " + String.join(", ", typos)
                    + " although its mod is installed; check the spelling");
            }
            return new Result(State.WAITING, "none of its targets is installed (" + mapping.getTargetEffect() + ")");
        }

        // the source
        if (main.contains("*")) {
            for (ResourceLocation id : BuiltInRegistries.MOB_EFFECT.keySet()) {
                if (mapping.matches(id.toString())) return new Result(State.ACTIVE, "");
            }
            return new Result(State.WAITING, "no installed effect matches \"" + main + "\"");
        }
        if (EffectUtils.getEffectByName(main) == null) {
            if (isStatic) {
                return new Result(State.ACTIVE, ""); // a static mapping makes this id point at the target
            }
            if (namespaces.contains(namespace(main))) {
                return new Result(State.PROBLEM, "there is no effect \"" + main + "\" although its mod is installed;"
                    + " check the spelling, or make it a static mapping to keep the Effect ID of a removed effect");
            }
            return new Result(State.WAITING, "the mod of \"" + main + "\" is not installed");
        }
        return new Result(State.ACTIVE, "");
    }

    /**
     * Why {@code value} is not a valid effect id ({@code namespace:path} of {@code [a-z0-9_.-]} and {@code [a-z0-9_./-]};
     * {@code *} is allowed where {@code wildcards} is set), or null when it is valid. {@code what} names it in the
     * message.
     */
    public static String syntaxError(String what, String value, boolean wildcards) {
        String id = wildcards ? value.replace('*', 'a') : value;
        if (ID.matcher(id).matches()) {
            return null;
        }
        int colon = value.indexOf(':');
        if (colon <= 0 || colon == value.length() - 1) {
            return what + " \"" + value + "\" needs the form namespace:effect, e.g. minecraft:poison";
        }
        if (!value.equals(value.toLowerCase(java.util.Locale.ROOT))) {
            return what + " \"" + value + "\" has capital letters: Effect IDs are lower case, e.g. minecraft:poison";
        }
        return what + " \"" + value + "\" is not a valid Effect ID: only a-z, 0-9, _ . - (and / after the ':')"
            + (wildcards ? " and *" : "") + " are allowed";
    }

    /** Both halves only {@code *}, such as {@code *:*} or {@code **:*}: a source that matches every effect. */
    static boolean matchesEverything(String pattern) {
        int colon = pattern.indexOf(':');
        return colon > 0 && ONLY_STARS.matcher(pattern.substring(0, colon)).matches()
            && ONLY_STARS.matcher(pattern.substring(colon + 1)).matches();
    }

    /**
     * Logs the problems of the static mappings as warnings and the waiting ones at ALL, with no summary: called once
     * per game when the effect registry is complete, as the data packs may never load (a client in the menu).
     */
    public static void reportStatic(List<EffectMappingEntry> statics) {
        Set<String> namespaces = namespaces();
        for (EffectMappingEntry m : statics) {
            Counts ignored = new Counts();
            checkAndLog(m, true, namespaces, true, ignored);
        }
    }

    /**
     * The check of one load of the data packs: logs every problem of the mappings from data packs and
     * config/effectification/mappings as a warning and the waiting ones at ALL (those of the static mappings only when
     * {@code logStatic}: they are told once per game), the mapping loops, and one summary line. {@code skipped}: the
     * mappings (or files) that could not even be read; {@code warnings}: the other warnings of the files (unknown
     * fields and the like). Both were logged when the files were read.
     */
    public static void report(List<EffectMappingEntry> statics, List<EffectMappingEntry> dynamics, int skipped,
                              int warnings, boolean logStatic) {
        Counts counts = new Counts();
        counts.skipped = skipped;
        counts.warnings = warnings;
        Set<String> namespaces = namespaces();
        for (EffectMappingEntry m : statics) checkAndLog(m, true, namespaces, logStatic, counts);
        for (EffectMappingEntry m : dynamics) checkAndLog(m, false, namespaces, true, counts);
        counts.warnings += reportLoops(Effectification.getEffectUnifier());
        EffectificationLogger.summary(summary(statics.size() + dynamics.size(), statics.size(), counts));
    }

    /** What one check found, for the summary line. */
    static final class Counts {
        int active;
        int waiting;
        int problems;
        int skipped;
        int warnings;
    }

    private static void checkAndLog(EffectMappingEntry m, boolean isStatic, Set<String> namespaces, boolean log,
                                    Counts counts) {
        String where = where(m, isStatic);
        Result r;
        try {
            r = check(m, isStatic, namespaces);
        } catch (RuntimeException e) {
            String reason = e.getMessage() == null ? "an internal error" : EffectificationConfig.reason(e);
            r = new Result(State.PROBLEM, "could not be checked (" + reason + "); please report this");
        }
        switch (r.state()) {
            case ACTIVE -> counts.active++;
            case WAITING -> {
                counts.waiting++;
                if (log) EffectificationLogger.info("Waiting: " + where + ": " + r.message());
            }
            case PROBLEM -> {
                counts.problems++;
                if (log) EffectificationLogger.warn(where + ": " + r.message());
            }
        }
        // the mapping itself works, but an extraApplyEffectTick of *:* is left out
        for (String pattern : m.getExtraApplyEffectTickList()) {
            if (EffectMappingEntry.isDangerousPattern(pattern)) {
                counts.warnings++;
                if (log) {
                    EffectificationLogger.warn(origin(m, isStatic) + ": extraApplyEffectTick \"" + pattern
                        + "\" is ignored: \"*:*\" would tick every effect; name a mod (somemod:*) or an Effect ID");
                }
            }
        }
    }

    /** {@code origin (source (exclude: a, b) -> targets)}. */
    static String where(EffectMappingEntry m, boolean isStatic) {
        return origin(m, isStatic) + " (" + describeSource(m) + " -> " + String.join(", ", m.getTargetEffects()) + ")";
    }

    /** Where the mapping comes from: its file and number, or "static mapping" / "mapping" when it has none. */
    static String origin(EffectMappingEntry m, boolean isStatic) {
        return m.getOrigin().isEmpty() ? (isStatic ? "static mapping" : "mapping") : m.getOrigin();
    }

    /** The source as written in the file: the main pattern, then {@code (exclude: a, b)}. */
    static String describeSource(EffectMappingEntry m) {
        List<String> exclude = m.getExclusionPatterns();
        return m.getMainPattern() + (exclude.isEmpty() ? "" : " (exclude: " + String.join(", ", exclude) + ")");
    }

    /**
     * Logs every loop of mappings ({@code a -> b -> a}) once, with the mappings that form it; the effects of a loop are
     * not converted. Returns the number of loops.
     */
    static int reportLoops(EffectUnifier unifier) {
        if (unifier == null) {
            return 0;
        }
        Set<String> starts = new LinkedHashSet<>();
        for (ResourceLocation id : BuiltInRegistries.MOB_EFFECT.keySet()) starts.add(id.toString());
        for (EffectMappingEntry m : unifier.getAllMappingsInOrder()) {
            if (!m.isWildcard()) starts.add(m.getMainPattern());
        }
        Set<Set<String>> seen = new HashSet<>();
        int loops = 0;
        for (String start : starts) {
            List<String> loop;
            try {
                loop = unifier.findLoop(start);
            } catch (RuntimeException e) {
                continue;
            }
            if (loop == null || !seen.add(new TreeSet<>(loop))) {
                continue;
            }
            loops++;
            List<String> origins = new ArrayList<>();
            for (int i = 0; i < loop.size() - 1; i++) {
                EffectMappingEntry m = unifier.getMapping(loop.get(i));
                if (m == null) continue;
                String o = origin(m, false) + " (" + describeSource(m) + " -> " + String.join(", ", m.getTargetEffects())
                    + ")";
                if (!origins.contains(o)) origins.add(o);
            }
            EffectificationLogger.warn("Mapping loop: " + String.join(" -> ", loop) + ". These effects are not"
                + " converted. Change one of: " + String.join("; ", origins));
        }
        return loops;
    }

    /**
     * {@code Effectification: N mappings (S static): A active, W waiting (mod or effect not installed), P with
     * problems, K skipped, X warnings - see above}, the parts that are 0 left out.
     */
    static String summary(int total, int statics, Counts c) {
        StringBuilder sb = new StringBuilder("Effectification: ").append(total).append(" mappings");
        if (statics > 0) sb.append(" (").append(statics).append(" static)");
        List<String> parts = new ArrayList<>();
        if (c.active > 0) parts.add(c.active + " active");
        if (c.waiting > 0) parts.add(c.waiting + " waiting (mod or effect not installed)");
        List<String> bad = new ArrayList<>();
        if (c.problems > 0) bad.add(c.problems + " with problems");
        if (c.skipped > 0) bad.add(c.skipped + " skipped");
        if (c.warnings > 0) bad.add(c.warnings + (c.warnings == 1 ? " warning" : " warnings"));
        parts.addAll(bad);
        if (!parts.isEmpty()) sb.append(": ").append(String.join(", ", parts));
        if (!bad.isEmpty()) sb.append(" - see above");
        return sb.toString();
    }

    private static String namespace(String id) {
        int colon = id.indexOf(':');
        return colon > 0 ? id.substring(0, colon).trim() : "";
    }

    private static Set<String> namespaces() {
        Set<String> out = new HashSet<>();
        for (ResourceLocation id : BuiltInRegistries.MOB_EFFECT.keySet()) {
            out.add(id.getNamespace());
        }
        return out;
    }
}
