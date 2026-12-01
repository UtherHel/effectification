package dev.utherhel.effectification.mixin;

import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.config.EffectificationConfig;
import dev.utherhel.effectification.util.EffectUtils;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;

@Mixin(MappedRegistry.class)
public abstract class RegistryMixin<T> {
    
    @Shadow @Final
    private Map<ResourceLocation, Holder.Reference<T>> byLocation;
    
    @Shadow @Final
    private Map<ResourceKey<T>, Holder.Reference<T>> byKey;
    
    @Shadow @Final
    private ResourceKey<? extends Registry<T>> key;
    
    @Inject(method = "freeze", at = @At("HEAD"))
    private void injectEffectAliases(CallbackInfoReturnable<Registry<T>> cir) {
        if (!isStatusEffectRegistry()) {
            return;
        }
        
        EffectUnifier unifier = Effectification.getEffectUnifier();
        if (unifier == null) {
            // NeoForge freezes the registries once before any mod is set up; the aliases go in at the next freeze
            return; // NeoForge: the static mappings go in at the next freeze
        }
        
        boolean first = !Effectification.isEffectRegistryReady();
        int[] counts = processAllMappings(unifier, first);
        if (first) logResults(counts[0]); // NeoForge freezes the registry several times
        Effectification.onEffectRegistryReady();
    }
    
    private boolean isStatusEffectRegistry() {
        //? if >=1.21.11 {
        /*return key.identifier().toString().equals("minecraft:mob_effect");
        *///?} else {
        return key.location().toString().equals("minecraft:mob_effect");
        //?}
    }
    
    private int[] processAllMappings(EffectUnifier unifier, boolean log) {
        int injected = 0;
        int failed = 0;
        
        Map<String, EffectMappingEntry> staticMappings = unifier.getStaticMappings();
        List<EffectMappingEntry> staticWildcards = unifier.getStaticWildcardMappings();
        
        for (EffectMappingEntry mapping : staticMappings.values()) {
            if (mapping.isOnlyVisualChange()) {
                continue;
            }
            
            int[] result = processSingleMapping(mapping, unifier, log);
            injected += result[0];
            failed += result[1];
        }
        
        for (EffectMappingEntry mapping : staticWildcards) {
            if (mapping.isOnlyVisualChange()) {
                continue;
            }
            
            int[] result = processSingleMapping(mapping, unifier, log);
            injected += result[0];
            failed += result[1];
        }
        
        return new int[]{injected, failed};
    }
    
    private int[] processSingleMapping(EffectMappingEntry mapping, EffectUnifier unifier, boolean log) {
        MobEffect targetEffect = mapping.getResolvedTargetEffect();
        if (targetEffect == null) {
            // reported by MappingCheck once the registry is complete (a typo or a mod that is not installed)
            return new int[]{0, 0};
        }
        
        String targetId = EffectUtils.getEffectId(targetEffect);
        if (targetId == null) {
            if (log) fail(mapping, "the target effect has no Effect ID");
            return new int[]{0, 1};
        }
        
        //? if >=1.21 {
        ResourceLocation targetResourceLocation = ResourceLocation.parse(targetId);
        //?} else {
        /*ResourceLocation targetResourceLocation = new ResourceLocation(targetId);
        *///?}
        Holder.Reference<T> targetHolder = byLocation.get(targetResourceLocation);
        
        if (targetHolder == null) {
            if (log) fail(mapping, targetId + " is not in the effect registry");
            return new int[]{0, 1};
        }
        
        return processSourcePattern(mapping, targetHolder, log);
    }
    
    private static void fail(EffectMappingEntry mapping, String reason) {
        EffectificationLogger.warn("Static mapping " + mapping.getOrigin() + ": " + mapping.getMainPattern()
            + " could not be redirected to " + mapping.getTargetEffect() + ": " + reason);
    }
    
    private int[] processSourcePattern(EffectMappingEntry mapping, Holder.Reference<T> targetHolder, boolean log) {
        String sourcePattern = mapping.getMainPattern();
        // a wildcard only matches registered effects, and those keep their ids: they are converted at runtime
        if (!sourcePattern.contains("*")) {
            String id = sourcePattern.trim();
            if (EffectUtils.getEffectByName(id) != null) {
                // a registered effect keeps its id; it is converted at runtime, like a dynamic mapping
                if (log) {
                    EffectificationLogger.info("Static mapping " + mapping.getOrigin() + ": " + id + " is installed, so it"
                        + " keeps its Effect ID and is converted when it is applied");
                }
                return new int[]{0, 0};
            }
            boolean success = injectSingleAlias(mapping, id, targetHolder, log);
            return new int[]{success ? 1 : 0, success ? 0 : 1};
        }
        return new int[]{0, 0};
    }
    
    private void logResults(int injected) {
        if (injected > 0) {
            EffectificationLogger.info("Static mappings: " + injected + " IDs of removed effects now point to their"
                + " targets");
        }
    }
    
    /**
     * Makes an id that no mod registers resolve to the target: by name and by key only (byLocation, byKey). The id is
     * not given a numeric id and the target keeps its own name (byId, byValue, getKey), so the alias only serves
     * lookups by name (commands, data packs, saved effects) and is not written back: a saved effect is stored under
     * the target. The vanilla Registry has no alias API on Fabric and Forge 1.20.1; NeoForge's Registry.addAlias
     * would do the same through its own API but runs at registration, before the mappings are read.
     */
    private boolean injectSingleAlias(EffectMappingEntry mapping, String sourceId, Holder.Reference<T> targetHolder,
                                      boolean log) {
        try {
            //? if >=1.21 {
            ResourceLocation sourceResourceLocation = ResourceLocation.parse(sourceId);
            //?} else {
            /*ResourceLocation sourceResourceLocation = new ResourceLocation(sourceId);
            *///?}
            
            Holder.Reference<T> existingHolder = byLocation.get(sourceResourceLocation);
            if (existingHolder != null) {
                if (existingHolder != targetHolder && log) fail(mapping, sourceId + " already belongs to another effect");
                return existingHolder == targetHolder;
            }
            
            byLocation.put(sourceResourceLocation, targetHolder);
            
            ResourceKey<T> sourceKey = (ResourceKey<T>) ResourceKey.create(key, sourceResourceLocation);
            byKey.put(sourceKey, targetHolder);
            
            return true;
        } catch (Exception e) {
            if (log) {
                fail(mapping, e.getMessage() == null ? "the effect registry refused it" : EffectificationConfig.reason(e));
            }
            return false;
        }
    }
}
