package dev.utherhel.effectification.config;

import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.util.EffectUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.effect.MobEffect;

/**
 * One effect mapping: a source effect (an id, or a pattern with {@code *} and {@code !} exceptions) that is replaced by
 * the first installed of its target effects. Read from a mapping file ({@link MappingFiles}); immutable.
 */
public final class EffectMappingEntry {

    private final String sourceEffect;
    private final String targetEffect;
    private final double amplifierMultiplier;
    private final boolean onlyVisualChange;
    private final boolean unidirectional;
    private final String extraApplyEffectTick;
    private final String discardEffectTick;
    /** Where the mapping comes from, for messages ("data/x/effectification/mappings/y.json, mapping 2"). */
    private final String origin;

    private final String mainPattern;
    private final List<String> exclusionPatterns;
    private final List<String> targetEffects;
    private final List<String> extraApplyEffectTickList;
    private final List<String> discardEffectTickList;

    // read by the server thread and the client's render thread at once in single player
    private final Map<String, Boolean> matchCache = new ConcurrentHashMap<>();
    private volatile MobEffect resolvedTargetEffect;
    private volatile boolean targetEffectResolved;

    public EffectMappingEntry(String sourceEffect, String targetEffect) {
        this(sourceEffect, targetEffect, 1.0, false, false, "", "", "");
    }

    public EffectMappingEntry(String sourceEffect, String targetEffect, double amplifierMultiplier,
                              boolean onlyVisualChange, boolean unidirectional,
                              String extraApplyEffectTick, String discardEffectTick, String origin) {
        this.sourceEffect = sourceEffect == null ? "" : sourceEffect.trim();
        this.targetEffect = targetEffect == null ? "" : targetEffect.trim();
        this.amplifierMultiplier = amplifierMultiplier;
        this.onlyVisualChange = onlyVisualChange;
        this.unidirectional = unidirectional;
        this.extraApplyEffectTick = extraApplyEffectTick == null ? "" : extraApplyEffectTick.trim();
        this.discardEffectTick = discardEffectTick == null ? "" : discardEffectTick.trim();
        this.origin = origin == null ? "" : origin;

        int bang = this.sourceEffect.indexOf('!');
        this.mainPattern = (bang < 0 ? this.sourceEffect : this.sourceEffect.substring(0, bang)).trim();
        List<String> exclusions = new ArrayList<>();
        if (bang >= 0) {
            for (String part : this.sourceEffect.substring(bang + 1).split("!")) {
                if (!part.trim().isEmpty()) exclusions.add(part.trim());
            }
        }
        this.exclusionPatterns = List.copyOf(exclusions);
        this.targetEffects = splitList(this.targetEffect);
        this.extraApplyEffectTickList = splitList(this.extraApplyEffectTick);
        this.discardEffectTickList = splitList(this.discardEffectTick);
    }

    private static List<String> splitList(String value) {
        List<String> out = new ArrayList<>();
        for (String part : value.split(",")) {
            if (!part.trim().isEmpty()) out.add(part.trim());
        }
        return List.copyOf(out);
    }

    public String getSourceEffect() {
        return sourceEffect;
    }

    /** The source without its exceptions: an id or a pattern. */
    public String getMainPattern() {
        return mainPattern;
    }

    public List<String> getExclusionPatterns() {
        return exclusionPatterns;
    }

    public String getTargetEffect() {
        return targetEffect;
    }

    public List<String> getTargetEffects() {
        return targetEffects;
    }

    /**
     * The first installed target, or null when none is. A missing target is cached only once the effect registry is
     * complete: before that, a mod may still register it.
     */
    public MobEffect getResolvedTargetEffect() {
        if (!targetEffectResolved) {
            MobEffect found = EffectUtils.getFirstAvailableEffect(targetEffects);
            resolvedTargetEffect = found;
            if (found != null || Effectification.isEffectRegistryReady()) {
                targetEffectResolved = true;
            }
        }
        return resolvedTargetEffect;
    }

    /** Forgets the resolved target and the match cache (the effect registry changed). */
    public void clearResolvedTarget() {
        targetEffectResolved = false;
        resolvedTargetEffect = null;
        matchCache.clear();
    }

    public double getAmplifierMultiplier() {
        return amplifierMultiplier;
    }

    public boolean isOnlyVisualChange() {
        return onlyVisualChange;
    }

    public boolean isUnidirectional() {
        return unidirectional;
    }

    /**
     * Whether looking the source up on an entity finds the converted target. {@code removal}: the lookup of
     * removeEffect. A unidirectional mapping hides the source from checks (hasEffect, getEffect), but removing the
     * source still removes the target; a visual-only mapping converts nothing.
     */
    public boolean lookupFindsTarget(boolean removal) {
        return !onlyVisualChange && (removal || !unidirectional);
    }

    /** "bidirectional", "unidirectional" or "onlyVisualChange", as in the mapping files. */
    public String getMode() {
        return onlyVisualChange ? "onlyVisualChange" : unidirectional ? "unidirectional" : "bidirectional";
    }

    public String getExtraApplyEffectTick() {
        return extraApplyEffectTick;
    }

    public List<String> getExtraApplyEffectTickList() {
        return extraApplyEffectTickList;
    }

    public String getDiscardEffectTick() {
        return discardEffectTick;
    }

    public List<String> getDiscardEffectTickList() {
        return discardEffectTickList;
    }

    public String getOrigin() {
        return origin;
    }

    public boolean isWildcard() {
        return mainPattern.contains("*");
    }

    /** The source pattern is too broad to use ({@code *:*}, {@code **:*}, ...): it never matches. */
    public boolean isDangerous() {
        return isDangerousPattern(mainPattern);
    }

    public boolean matches(String effectId) {
        if (effectId == null) {
            return false;
        }
        Boolean cached = matchCache.get(effectId);
        if (cached != null) {
            return cached;
        }
        boolean result = performMatch(effectId);
        matchCache.put(effectId, result);
        return result;
    }

    private boolean performMatch(String effectId) {
        return matchesMainAndExclusions(effectId, mainPattern, exclusionPatterns);
    }

    private static boolean matchesMainAndExclusions(String effectId, String main, List<String> exclusions) {
        if (main.equals(effectId)) {
            return true;
        }
        if (!main.contains("*") || !matchesPattern(effectId, main)) {
            return false;
        }
        for (String exclusion : exclusions) {
            if (matchesPattern(effectId, exclusion)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether {@code effectId} matches a full source: an id or a pattern, followed by {@code !} exceptions
     * ({@code "mod:* !mod:a !mod:b*"}). The one implementation of source matching; {@link #matches} caches it.
     */
    public static boolean matchesSource(String effectId, String source) {
        if (effectId == null || source == null) {
            return false;
        }
        String trimmed = source.trim();
        int bang = trimmed.indexOf('!');
        if (bang < 0) {
            return matchesMainAndExclusions(effectId, trimmed, List.of());
        }
        List<String> exclusions = new ArrayList<>();
        for (String part : trimmed.substring(bang + 1).split("!")) {
            if (!part.trim().isEmpty()) exclusions.add(part.trim());
        }
        return matchesMainAndExclusions(effectId, trimmed.substring(0, bang).trim(), exclusions);
    }

    /** {@code pattern} with every run of {@code *} collapsed into one. */
    public static String normalizePattern(String pattern) {
        if (pattern == null || !pattern.contains("**")) {
            return pattern;
        }
        StringBuilder sb = new StringBuilder(pattern.length());
        char previous = 0;
        for (int i = 0; i < pattern.length(); i++) {
            char ch = pattern.charAt(i);
            if (ch == '*' && previous == '*') continue;
            sb.append(ch);
            previous = ch;
        }
        return sb.toString();
    }

    /**
     * A pattern whose namespace and path are both only {@code *} ({@code *:*}, {@code **:*}, ...): it would match every
     * effect of every mod, so it is never used. {@code modid:*} (every effect of one mod) is allowed.
     */
    public static boolean isDangerousPattern(String pattern) {
        if (pattern == null) {
            return false;
        }
        String[] parts = splitEffectId(normalizePattern(pattern.trim()));
        return parts.length == 2 && parts[0].equals("*") && parts[1].equals("*");
    }

    /** Whether {@code effectId} matches {@code pattern}: an exact id, or {@code namespace:path} with {@code *}. */
    public static boolean matchesPattern(String effectId, String pattern) {
        if (pattern == null || effectId == null) {
            return false;
        }
        if (pattern.equals(effectId)) {
            return true;
        }
        if (!pattern.contains("*")) {
            return false;
        }
        String normalized = normalizePattern(pattern);
        String[] effectParts = splitEffectId(effectId);
        String[] patternParts = splitEffectId(normalized);
        if (effectParts.length == 0 || patternParts.length == 0) {
            return false;
        }
        if (patternParts[0].equals("*") && patternParts[1].equals("*")) {
            return false;
        }
        return wildcardMatch(effectParts[0], patternParts[0]) && wildcardMatch(effectParts[1], patternParts[1]);
    }

    private static String[] splitEffectId(String id) {
        int colon = id.indexOf(':');
        if (colon <= 0 || colon == id.length() - 1) {
            return new String[0];
        }
        return new String[] {id.substring(0, colon), id.substring(colon + 1)};
    }

    private static boolean wildcardMatch(String text, String pattern) {
        if (pattern.equals("*")) {
            return true;
        }
        if (!pattern.contains("*")) {
            return pattern.equals(text);
        }
        String[] parts = pattern.split("\\*", -1);
        int index = 0;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                continue;
            }
            if (i == 0) {
                if (!text.startsWith(part)) return false;
                index = part.length();
            } else if (i == parts.length - 1) {
                int start = text.length() - part.length();
                if (start < index || !text.endsWith(part)) return false;
                index = text.length();
            } else {
                int found = text.indexOf(part, index);
                if (found < 0) return false;
                index = found + part.length();
            }
        }
        return true;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(sourceEffect).append(" -> ").append(targetEffect);
        if (amplifierMultiplier != 1.0) {
            sb.append(" (x").append(amplifierMultiplier).append(")");
        }
        if (onlyVisualChange) {
            sb.append(" [visual only]");
        }
        if (unidirectional) {
            sb.append(" [unidirectional]");
        }
        if (!extraApplyEffectTick.isEmpty()) {
            sb.append(" [extra tick: ").append(extraApplyEffectTick).append("]");
        }
        if (!discardEffectTick.isEmpty()) {
            sb.append(" [discard tick: ").append(discardEffectTick).append("]");
        }
        return sb.toString();
    }

    /** Same mapping, ignoring where it comes from. */
    public boolean sameAs(EffectMappingEntry other) {
        return other != null && sourceEffect.equals(other.sourceEffect) && targetEffect.equals(other.targetEffect)
            && amplifierMultiplier == other.amplifierMultiplier && onlyVisualChange == other.onlyVisualChange
            && unidirectional == other.unidirectional && extraApplyEffectTick.equals(other.extraApplyEffectTick)
            && discardEffectTick.equals(other.discardEffectTick);
    }
}
