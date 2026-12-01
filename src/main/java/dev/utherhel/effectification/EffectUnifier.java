package dev.utherhel.effectification;

import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.mixin.MobEffectInstanceAccessor;
import dev.utherhel.effectification.util.EffectUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * The mappings of one load, looked up by effect id. Built once per (re)load and then only read: the server thread and
 * the client's render thread read it at the same time in single player, so its caches are concurrent.
 */
public class EffectUnifier {
    /**
     * Where an effect is converted to, following chains ({@code A -> B -> C} gives C): the first mapping that matched
     * the effect, the final target, and the product of the amplifier multipliers along the chain.
     */
    public record Resolution(EffectMappingEntry mapping, MobEffect target, double amplifierMultiplier) {
    }

    private static final Resolution NO_RESOLUTION = new Resolution(null, null, 1.0);
    private static final EffectMappingEntry NO_MAPPING = new EffectMappingEntry("", "");

    private final Map<String, EffectMappingEntry> staticSourceToMapping;
    private final List<EffectMappingEntry> staticWildcardMappings;
    private final Map<String, EffectMappingEntry> dynamicSourceToMapping;
    private final List<EffectMappingEntry> dynamicWildcardMappings;

    private final Map<String, EffectMappingEntry> wildcardMatchCache = new ConcurrentHashMap<>();
    private final Map<String, Resolution> resolutionCache = new ConcurrentHashMap<>();

    private final List<String> discardPatterns;
    private final Map<String, Boolean> discardCache = new ConcurrentHashMap<>();
    private final Map<String, List<MobEffect>> extraEffectCache = new ConcurrentHashMap<>();

    /** Every mapping, static first, in config order. */
    private final List<EffectMappingEntry> allMappings;
    /** The mappings that have an extraApplyEffectTick. */
    private final List<EffectMappingEntry> extraTickMappings;
    /** Stored effect id -> the effects whose tick runs as well while it is active (extraApplyEffectTick). */
    private final Map<String, List<MobEffect>> extraTickEffectsCache = new ConcurrentHashMap<>();

    public EffectUnifier(List<EffectMappingEntry> statics, List<EffectMappingEntry> dynamics) {
        this.staticSourceToMapping = new HashMap<>();
        this.staticWildcardMappings = new ArrayList<>();
        this.dynamicSourceToMapping = new HashMap<>();
        this.dynamicWildcardMappings = new ArrayList<>();
        this.discardPatterns = new ArrayList<>();
        this.allMappings = new ArrayList<>();
        this.extraTickMappings = new ArrayList<>();

        for (EffectMappingEntry mapping : statics) {
            add(mapping, staticSourceToMapping, staticWildcardMappings);
        }
        for (EffectMappingEntry mapping : dynamics) {
            add(mapping, dynamicSourceToMapping, dynamicWildcardMappings);
        }
    }

    private void add(EffectMappingEntry mapping, Map<String, EffectMappingEntry> exact, List<EffectMappingEntry> wildcards) {
        if (mapping.isWildcard()) {
            // a source that matches every effect (*:*) is left out; MappingCheck reports it when the mappings load
            if (!mapping.isDangerous()) {
                wildcards.add(mapping);
            }
        } else {
            // the key is the id without its exceptions: "mod:a !mod:b" is looked up as "mod:a"
            exact.put(mapping.getMainPattern(), mapping);
        }
        if (!mapping.getDiscardEffectTickList().isEmpty()) {
            discardPatterns.addAll(mapping.getDiscardEffectTickList());
        }
        if (!mapping.getExtraApplyEffectTickList().isEmpty()) {
            extraTickMappings.add(mapping);
        }
        allMappings.add(mapping);
    }

    public Map<String, EffectMappingEntry> getStaticMappings() {
        return new HashMap<>(staticSourceToMapping);
    }

    public List<EffectMappingEntry> getStaticWildcardMappings() {
        return new ArrayList<>(staticWildcardMappings);
    }

    public List<EffectMappingEntry> getAllMappingsInOrder() {
        return allMappings;
    }

    /** Whether any mapping has an extraApplyEffectTick: the entity tick returns at once when none has. */
    public boolean hasAnyExtraTick() {
        return !extraTickMappings.isEmpty();
    }

    /**
     * The effects whose tick runs as well while {@code effect} is active on an entity: the extraApplyEffectTick of the
     * mappings that convert into it (the stored effect is the final target) and of those that match it without
     * converting it (visual-only, or a target that is not installed). Resolved once per effect; dangerous patterns
     * ({@code *:*}) are left out.
     */
    public List<MobEffect> getExtraTickEffects(MobEffect effect, String effectId) {
        if (extraTickMappings.isEmpty() || effectId == null) {
            return List.of();
        }
        List<MobEffect> cached = extraTickEffectsCache.get(effectId);
        if (cached != null) {
            return cached;
        }
        Set<MobEffect> found = new LinkedHashSet<>();
        for (EffectMappingEntry mapping : extraTickMappings) {
            if (!mapping.matches(effectId) && finalTargetOf(mapping) != effect) {
                continue;
            }
            for (String pattern : mapping.getExtraApplyEffectTickList()) {
                if (EffectMappingEntry.isDangerousPattern(pattern)) {
                    continue; // reported by MappingCheck when the mappings load
                }
                if (pattern.contains("*")) {
                    found.addAll(getMatchingEffects(pattern));
                } else {
                    MobEffect extra = EffectUtils.getEffectByName(pattern);
                    if (extra != null) found.add(extra);
                }
            }
        }
        List<MobEffect> result = found.isEmpty() ? List.of() : List.copyOf(found);
        if (Effectification.isEffectRegistryReady()) {
            extraTickEffectsCache.put(effectId, result);
        }
        return result;
    }

    /** The final target of a mapping, chains followed; null when none of its targets is installed. */
    private MobEffect finalTargetOf(EffectMappingEntry mapping) {
        MobEffect target = mapping.getResolvedTargetEffect();
        if (target == null || mapping.isOnlyVisualChange()) {
            return target;
        }
        Resolution next = resolve(EffectUtils.getEffectId(target));
        return next != null ? next.target() : target;
    }

    /** All registered effects that match {@code pattern} (cached). */
    public List<MobEffect> getMatchingEffects(String pattern) {
        List<MobEffect> cached = extraEffectCache.get(pattern);
        if (cached != null) {
            return cached;
        }
        List<MobEffect> matching = new ArrayList<>();
        for (MobEffect effect : BuiltInRegistries.MOB_EFFECT) {
            ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
            if (id != null && EffectMappingEntry.matchesSource(id.toString(), pattern)) {
                matching.add(effect);
            }
        }
        List<MobEffect> result = List.copyOf(matching);
        if (Effectification.isEffectRegistryReady()) {
            extraEffectCache.put(pattern, result);
        }
        return result;
    }

    public boolean shouldDiscardEffectTick(String effectId) {
        if (discardPatterns.isEmpty() || effectId == null) {
            return false;
        }
        Boolean cached = discardCache.get(effectId);
        if (cached != null) {
            return cached;
        }
        boolean shouldDiscard = false;
        for (String pattern : discardPatterns) {
            if (matchesPattern(effectId, pattern)) {
                shouldDiscard = true;
                break;
            }
        }
        discardCache.put(effectId, shouldDiscard);
        return shouldDiscard;
    }

    /** Same as {@link EffectMappingEntry#matchesSource}: an id or a pattern, with {@code !} exceptions. */
    public boolean matchesPattern(String effectId, String pattern) {
        return EffectMappingEntry.matchesSource(effectId, pattern);
    }

    public boolean shouldUnify(String effectId) {
        return getMapping(effectId) != null;
    }

    public String getTargetEffect(String sourceEffect) {
        EffectMappingEntry mapping = getMapping(sourceEffect);
        return mapping != null ? mapping.getTargetEffect() : null;
    }

    public List<String> getTargetEffects(String sourceEffect) {
        EffectMappingEntry mapping = getMapping(sourceEffect);
        return mapping != null ? mapping.getTargetEffects() : null;
    }

    /** The mapping that matches {@code effectId} directly (exact before wildcard, the later wildcard first). */
    public EffectMappingEntry getMapping(String effectId) {
        if (effectId == null) {
            return null;
        }
        EffectMappingEntry dynamicExact = dynamicSourceToMapping.get(effectId);
        if (dynamicExact != null) {
            return dynamicExact;
        }
        EffectMappingEntry staticExact = staticSourceToMapping.get(effectId);
        if (staticExact != null) {
            return staticExact;
        }
        EffectMappingEntry cachedMapping = wildcardMatchCache.get(effectId);
        if (cachedMapping != null) {
            return cachedMapping == NO_MAPPING ? null : cachedMapping;
        }
        EffectMappingEntry found = null;
        for (int i = dynamicWildcardMappings.size() - 1; i >= 0 && found == null; i--) {
            if (dynamicWildcardMappings.get(i).matches(effectId)) found = dynamicWildcardMappings.get(i);
        }
        for (int i = staticWildcardMappings.size() - 1; i >= 0 && found == null; i--) {
            if (staticWildcardMappings.get(i).matches(effectId)) found = staticWildcardMappings.get(i);
        }
        wildcardMatchCache.put(effectId, found == null ? NO_MAPPING : found);
        return found;
    }

    /**
     * Where {@code effectId} is converted to, chains followed; null when it is not converted (no mapping, visual-only,
     * no target installed, or a cycle). A mapping onto the effect itself gives a resolution whose target is the effect:
     * only the level changes.
     */
    public Resolution resolve(String effectId) {
        if (effectId == null) {
            return null;
        }
        Resolution cached = resolutionCache.get(effectId);
        if (cached != null) {
            return cached == NO_RESOLUTION ? null : cached;
        }
        Resolution resolution = computeResolution(effectId);
        // a missing target may still be registered: cache only once the registry is complete
        if (resolution != null || Effectification.isEffectRegistryReady()) {
            resolutionCache.put(effectId, resolution == null ? NO_RESOLUTION : resolution);
        }
        return resolution;
    }

    private Resolution computeResolution(String effectId) {
        EffectMappingEntry first = getMapping(effectId);
        if (first == null || first.isOnlyVisualChange()) {
            return null;
        }
        MobEffect target = first.getResolvedTargetEffect();
        if (target == null) {
            return null;
        }
        double multiplier = first.getAmplifierMultiplier();
        String targetId = EffectUtils.getEffectId(target);
        if (effectId.equals(targetId)) {
            return new Resolution(first, target, multiplier);
        }
        List<EffectMappingEntry> chain = new ArrayList<>();
        chain.add(first);
        Set<String> seen = new LinkedHashSet<>();
        seen.add(effectId);
        while (targetId != null) {
            if (!seen.add(targetId)) {
                return null; // a loop: reported by MappingCheck when the mappings load (findLoop)
            }
            EffectMappingEntry next = getMapping(targetId);
            if (next == null || next.isOnlyVisualChange()) {
                break;
            }
            MobEffect nextTarget = next.getResolvedTargetEffect();
            if (nextTarget == null) {
                break;
            }
            chain.add(next);
            multiplier *= next.getAmplifierMultiplier();
            if (nextTarget == target) {
                break; // the chain ends in a mapping onto itself
            }
            target = nextTarget;
            targetId = EffectUtils.getEffectId(target);
        }
        return new Resolution(first, target, multiplier);
    }

    /**
     * The loop that {@link #resolve} runs into from {@code effectId}, as the effect IDs of the loop with the first one
     * repeated at the end ({@code a, b, a}); null when there is none. Follows the same steps as the resolution.
     */
    public List<String> findLoop(String effectId) {
        EffectMappingEntry mapping = getMapping(effectId);
        List<String> path = new ArrayList<>();
        path.add(effectId);
        String current = effectId;
        while (mapping != null && !mapping.isOnlyVisualChange()) {
            MobEffect target = mapping.getResolvedTargetEffect();
            String targetId = target == null ? null : EffectUtils.getEffectId(target);
            if (targetId == null || targetId.equals(current)) {
                return null; // no target installed, or a mapping onto the effect itself
            }
            int index = path.indexOf(targetId);
            if (index >= 0) {
                List<String> loop = new ArrayList<>(path.subList(index, path.size()));
                loop.add(targetId);
                return loop;
            }
            path.add(targetId);
            current = targetId;
            mapping = getMapping(targetId);
        }
        return null;
    }

    /**
     * The converted amplifier: {@code round(amplifier * amplifierMultiplier)}, the multipliers of a chain multiplied,
     * clamped to 0..255. The amplifier is the level minus one, so x2 on Speed II (amplifier 1) gives amplifier 2.
     */
    public int convertAmplifier(String sourceEffect, int amplifier) {
        Resolution resolution = resolve(sourceEffect);
        if (resolution == null) {
            return amplifier;
        }
        return scaleAmplifier(sourceEffect, amplifier, resolution);
    }

    private static int scaleAmplifier(String sourceEffect, int amplifier, Resolution resolution) {
        double multiplier = resolution.amplifierMultiplier();
        if (multiplier == 1.0) {
            return amplifier;
        }
        long converted = Math.round(amplifier * multiplier);
        if (converted > 255 || converted < 0) {
            String origin = resolution.mapping().getOrigin();
            EffectificationLogger.infoOnce("amplifier " + sourceEffect + " " + amplifier,
                (origin.isEmpty() ? "Mapping of " + sourceEffect : origin) + ": amplifierMultiplier " + multiplier
                    + " turns amplifier " + amplifier + " of " + sourceEffect + " into " + converted
                    + (converted > 255 ? "; capped at 255" : "; raised to 0"));
            return converted > 255 ? 255 : 0;
        }
        return (int) converted;
    }

    /**
     * {@code instance} converted: a new instance of the final target with the converted amplifier (its hidden, weaker
     * instance converted too), or {@code instance} itself when it is not converted. With {@code includeSelfMappings}
     * false, a mapping onto the effect itself is left alone (used when loading saved effects, whose level was already
     * changed when they were applied).
     */
    public MobEffectInstance convertInstance(MobEffectInstance instance, boolean includeSelfMappings) {
        if (instance == null) {
            return null;
        }
        //? if >=1.20.5 {
        MobEffect effect = instance.getEffect().value();
        //?} else {
        /*MobEffect effect = instance.getEffect();
        *///?}
        String effectId = EffectUtils.getEffectId(effect);
        Resolution resolution = resolve(effectId);
        if (resolution == null) {
            return instance;
        }
        boolean sameEffect = resolution.target() == effect;
        if (sameEffect && (!includeSelfMappings || resolution.amplifierMultiplier() == 1.0)) {
            return instance;
        }
        MobEffectInstance copy = new MobEffectInstance(instance);
        MobEffectInstanceAccessor accessor = (MobEffectInstanceAccessor) (Object) copy;
        if (!sameEffect) {
            //? if >=1.20.5 {
            accessor.effectification$setEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(resolution.target()));
            //?} else {
            /*accessor.effectification$setEffect(resolution.target());
            *///?}
        }
        accessor.effectification$setAmplifier(scaleAmplifier(effectId, instance.getAmplifier(), resolution));
        MobEffectInstance hidden = ((MobEffectInstanceAccessor) (Object) instance).effectification$getHiddenEffect();
        accessor.effectification$setHiddenEffect(hidden == null ? null : convertInstance(hidden, includeSelfMappings));
        return copy;
    }

    public List<EffectMappingEntry> getAllMappings() {
        List<EffectMappingEntry> all = new ArrayList<>();
        all.addAll(staticSourceToMapping.values());
        all.addAll(staticWildcardMappings);
        all.addAll(dynamicSourceToMapping.values());
        all.addAll(dynamicWildcardMappings);
        return all;
    }
}
