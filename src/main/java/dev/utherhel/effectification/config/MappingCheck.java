package dev.utherhel.effectification.config;

import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.util.EffectUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
            return new Result(State.PROBLEM, "the source effect is empty");
        }
        if (mapping.getTargetEffects().isEmpty()) {
            return new Result(State.PROBLEM, "the target effect is empty");
        }
        String error = syntaxError("source", main, true);
        if (error != null) {
            return new Result(State.PROBLEM, error);
        }
        if (matchesEverything(main)) {
            return new Result(State.PROBLEM, "source '" + main + "' would convert every effect and is ignored");
        }
        for (String exclude : mapping.getExclusionPatterns()) {
            error = syntaxError("exception", exclude, true);
            if (error != null) {
                return new Result(State.PROBLEM, error);
            }
        }
        for (String t : mapping.getTargetEffects()) {
            if (t.contains("*")) {
                return new Result(State.PROBLEM, "target '" + t + "' cannot contain *: name the effect itself");
            }
            error = syntaxError("target", t, false);
            if (error != null) {
                return new Result(State.PROBLEM, error);
            }
        }
        List<String> ticks = new ArrayList<>(mapping.getExtraApplyEffectTickList());
        for (String s : mapping.getDiscardEffectTickList()) {
            int bang = s.indexOf('!');
            ticks.add((bang < 0 ? s : s.substring(0, bang)).trim());
            if (bang >= 0) {
                for (String part : s.substring(bang + 1).split("!")) {
                    if (!part.trim().isEmpty()) ticks.add(part.trim());
                }
            }
        }
        for (String id : ticks) {
            error = syntaxError("extra/discard tick effect", id, true);
            if (error != null) {
                return new Result(State.PROBLEM, error);
            }
        }
        for (String id : ticks) {
            if (!id.contains("*") && EffectUtils.getEffectByName(id) == null && namespaces.contains(namespace(id))) {
                return new Result(State.PROBLEM, "there is no effect '" + id + "' (extra/discard tick); check the spelling");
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
            return new Result(State.WAITING, "no installed effect matches '" + main + "'");
        }
        if (EffectUtils.getEffectByName(main) == null) {
            if (isStatic) {
                return new Result(State.ACTIVE, ""); // a static mapping makes this id point at the target
            }
            if (namespaces.contains(namespace(main))) {
                return new Result(State.PROBLEM, "there is no effect '" + main + "' although its mod is installed;"
                    + " check the spelling (or make it a static mapping to give that id to the target)");
            }
            return new Result(State.WAITING, "the mod of '" + main + "' is not installed");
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
            return what + " '" + value + "' needs the form namespace:effect, e.g. minecraft:poison";
        }
        if (!value.equals(value.toLowerCase(java.util.Locale.ROOT))) {
            return what + " '" + value + "' has capital letters: effect ids are lower case, e.g. minecraft:poison";
        }
        return what + " '" + value + "' is not a valid effect id: only a-z, 0-9, _ . - (and / after the ':')"
            + (wildcards ? " and *" : "") + " are allowed";
    }

    /** Both halves only {@code *}, such as {@code *:*} or {@code **:*}: a source that matches every effect. */
    static boolean matchesEverything(String pattern) {
        int colon = pattern.indexOf(':');
        return colon > 0 && ONLY_STARS.matcher(pattern.substring(0, colon)).matches()
            && ONLY_STARS.matcher(pattern.substring(colon + 1)).matches();
    }

    /** {@link #report(List, List, int, int)} with every file problem counted as a skipped mapping. */
    public static void report(List<EffectMappingEntry> statics, List<EffectMappingEntry> dynamics, int fileProblems) {
        report(statics, dynamics, fileProblems, 0);
    }

    /**
     * Logs every problem as a warning, the waiting mappings at ALL, and a one-line summary. {@code skipped}: the
     * mappings (or files) that could not even be read; {@code warnings}: the other warnings of the files (unknown
     * fields and the like). Both were logged when the files were read.
     */
    public static void report(List<EffectMappingEntry> statics, List<EffectMappingEntry> dynamics, int skipped,
                              int warnings) {
        int active = 0;
        int waiting = 0;
        int problems = 0;
        Set<String> namespaces = namespaces();
        List<EffectMappingEntry> all = new ArrayList<>(statics);
        all.addAll(dynamics);
        for (int i = 0; i < all.size(); i++) {
            EffectMappingEntry m = all.get(i);
            boolean isStatic = i < statics.size();
            String where = (isStatic ? "static mapping " : "mapping ") + m.getSourceEffect() + " -> "
                + m.getTargetEffect() + (m.getOrigin().isEmpty() ? "" : " (" + m.getOrigin() + ")");
            Result r;
            try {
                r = check(m, isStatic, namespaces);
            } catch (RuntimeException e) {
                r = new Result(State.PROBLEM, "could not be checked: " + e);
            }
            switch (r.state()) {
                case ACTIVE -> active++;
                case WAITING -> {
                    waiting++;
                    EffectificationLogger.info("Inactive " + where + ": " + r.message());
                }
                case PROBLEM -> {
                    problems++;
                    EffectificationLogger.warn("Problem in " + where + ": " + r.message());
                }
            }
        }
        List<String> extra = new ArrayList<>();
        if (problems > 0) extra.add(problems + " with problems");
        if (skipped > 0) extra.add(skipped + " mappings or files skipped because they could not be read");
        if (warnings > 0) extra.add(warnings + " other warnings in the files");
        EffectificationLogger.summary(all.size() + " effect mappings (" + statics.size() + " static, "
            + dynamics.size() + " from data packs and config/effectification/mappings): " + active + " active, "
            + waiting + " waiting for mods that are not installed"
            + (extra.isEmpty() ? "" : "; " + String.join(", ", extra) + " (see the warnings above)") + ".");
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
