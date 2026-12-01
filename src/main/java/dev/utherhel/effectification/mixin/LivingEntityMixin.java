package dev.utherhel.effectification.mixin;

import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.util.EffectUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * The conversion itself: an effect added to an entity is replaced by an instance of its target
 * ({@link EffectUnifier#convertInstance}), so vanilla, which reads the instance's fields directly, sees the target
 * everywhere. Also: lookups of a source (hasEffect, getEffect, removeEffect) find the target for bidirectional
 * mappings (for unidirectional ones only removeEffect does), saved effects of older versions are converted on load, and the extra effect ticks.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Shadow
    //? if >=1.20.5 {
    public abstract Map<net.minecraft.core.Holder<MobEffect>, MobEffectInstance> getActiveEffectsMap();
    //?} else {
    /*public abstract Map<MobEffect, MobEffectInstance> getActiveEffectsMap();
    *///?}

    // the server converts; the client receives converted effects (and must not scale their level a second time)
    @ModifyVariable(
        method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
        at = @At("HEAD"),
        argsOnly = true
    )
    private MobEffectInstance effectification$convertAdded(MobEffectInstance instance) {
        return effectification$convert(instance, true);
    }

    @ModifyVariable(method = "forceAddEffect", at = @At("HEAD"), argsOnly = true)
    private MobEffectInstance effectification$convertForceAdded(MobEffectInstance instance) {
        return effectification$convert(instance, true);
    }

    @Unique
    private MobEffectInstance effectification$convert(MobEffectInstance instance, boolean includeSelfMappings) {
        EffectUnifier unifier = Effectification.getEffectUnifier();
        if (instance == null || unifier == null || ((LivingEntity) (Object) this).level().isClientSide()) {
            return instance;
        }
        return unifier.convertInstance(instance, includeSelfMappings);
    }

    /**
     * Effects saved by older versions of the mod kept the source effect (the conversion was only read through its
     * getters): convert them like added effects. Mappings onto the effect itself are skipped: an effect saved by this
     * version already has its changed level.
     *
     * <p>The attribute modifiers move with the effect: the source's modifiers, saved as permanent modifiers and
     * already read back (LivingEntity reads its attributes before its effects on every supported version), are taken
     * off and the target's are put on at its final level. Only the attribute map (and the health, kept within the
     * new max health) changes: no onEffectAdded, no packets, as the entity may not be in a world yet.
     */
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void effectification$convertLoaded(CallbackInfo ci) {
        EffectUnifier unifier = Effectification.getEffectUnifier();
        LivingEntity entity = (LivingEntity) (Object) this;
        if (unifier == null || entity.level() == null || entity.level().isClientSide()) {
            return;
        }
        //? if >=1.20.5 {
        Map<net.minecraft.core.Holder<MobEffect>, MobEffectInstance> activeEffects = getActiveEffectsMap();
        //?} else {
        /*Map<MobEffect, MobEffectInstance> activeEffects = getActiveEffectsMap();
        *///?}
        if (activeEffects.isEmpty()) {
            return;
        }
        List<MobEffectInstance> converted = null;
        for (MobEffectInstance instance : List.copyOf(activeEffects.values())) {
            MobEffectInstance result = unifier.convertInstance(instance, false);
            if (result != instance) {
                activeEffects.remove(instance.getEffect());
                effectification$removeModifiers(entity, instance);
                if (converted == null) converted = new ArrayList<>();
                converted.add(result);
            }
        }
        if (converted == null) {
            return;
        }
        for (MobEffectInstance result : converted) {
            MobEffectInstance existing = activeEffects.get(result.getEffect());
            if (existing != null) {
                existing.update(result);
            } else {
                activeEffects.put(result.getEffect(), result);
            }
        }
        for (MobEffectInstance result : converted) {
            MobEffectInstance active = activeEffects.get(result.getEffect());
            // the target may have been active already, or reached by several sources: its level is the merged one
            effectification$removeModifiers(entity, active);
            effectification$addModifiers(entity, active);
        }
        // the health was read before this, against the source's max health (Health Boost): keep it within the new one
        if (entity.getHealth() > entity.getMaxHealth()) {
            entity.setHealth(entity.getMaxHealth());
        }
    }

    @Unique
    private static void effectification$removeModifiers(LivingEntity entity, MobEffectInstance instance) {
        //? if >=1.20.5 {
        instance.getEffect().value().removeAttributeModifiers(entity.getAttributes());
        //?} else if >=1.20.2 {
        /*instance.getEffect().removeAttributeModifiers(entity.getAttributes());
        *///?} else {
        /*instance.getEffect().removeAttributeModifiers(entity, entity.getAttributes(), instance.getAmplifier());
        *///?}
    }

    @Unique
    private static void effectification$addModifiers(LivingEntity entity, MobEffectInstance instance) {
        //? if >=1.20.5 {
        instance.getEffect().value().addAttributeModifiers(entity.getAttributes(), instance.getAmplifier());
        //?} else if >=1.20.2 {
        /*instance.getEffect().addAttributeModifiers(entity.getAttributes(), instance.getAmplifier());
        *///?} else {
        /*instance.getEffect().addAttributeModifiers(entity, entity.getAttributes(), instance.getAmplifier());
        *///?}
    }

    @ModifyVariable(method = "hasEffect", at = @At("HEAD"), argsOnly = true)
    //? if >=1.20.5 {
    private net.minecraft.core.Holder<MobEffect> modifyHasEffectParameter(net.minecraft.core.Holder<MobEffect> effect) {
        return effectification$lookup(effect, false);
    }
    //?} else {
    /*private MobEffect modifyHasEffectParameter(MobEffect effect) {
        return effectification$lookup(effect, false);
    }
    *///?}

    @ModifyVariable(method = "getEffect", at = @At("HEAD"), argsOnly = true)
    //? if >=1.20.5 {
    private net.minecraft.core.Holder<MobEffect> modifyGetEffectParameter(net.minecraft.core.Holder<MobEffect> effect) {
        return effectification$lookup(effect, false);
    }
    //?} else {
    /*private MobEffect modifyGetEffectParameter(MobEffect effect) {
        return effectification$lookup(effect, false);
    }
    *///?}

    @ModifyVariable(method = "removeEffect", at = @At("HEAD"), argsOnly = true)
    //? if >=1.20.5 {
    private net.minecraft.core.Holder<MobEffect> modifyRemoveEffectParameter(net.minecraft.core.Holder<MobEffect> effect) {
        return effectification$lookup(effect, true);
    }
    //?} else {
    /*private MobEffect modifyRemoveEffectParameter(MobEffect effect) {
        return effectification$lookup(effect, true);
    }
    *///?}

    /**
     * A converted effect is stored under its final target: a lookup of the source finds it there, except for
     * visual-only mappings (nothing was converted) and, for checks ({@code removal} false), unidirectional ones (the
     * source mod does not see the target; removing the source still removes it). A source that is itself active
     * (added before the mappings changed) is found as itself.
     */
    //? if >=1.20.5 {
    @Unique
    private net.minecraft.core.Holder<MobEffect> effectification$lookup(net.minecraft.core.Holder<MobEffect> effect, boolean removal) {
        if (effect == null || getActiveEffectsMap().containsKey(effect)) return effect;
        MobEffect target = effectification$lookupTarget(effect.value(), removal);
        return target == null ? effect : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(target);
    }
    //?} else {
    /*@Unique
    private MobEffect effectification$lookup(MobEffect effect, boolean removal) {
        if (effect == null || getActiveEffectsMap().containsKey(effect)) return effect;
        MobEffect target = effectification$lookupTarget(effect, removal);
        return target == null ? effect : target;
    }
    *///?}

    /** The target a lookup of {@code effect} goes to, or null to look the effect itself up. */
    @Unique
    private static MobEffect effectification$lookupTarget(MobEffect effect, boolean removal) {
        EffectUnifier unifier = Effectification.getEffectUnifier();
        if (unifier == null) {
            return null;
        }
        String effectId = EffectUtils.getEffectId(effect);
        EffectMappingEntry mapping = unifier.getMapping(effectId);
        if (mapping == null || !mapping.lookupFindsTarget(removal)) {
            return null;
        }
        EffectUnifier.Resolution resolution = unifier.resolve(effectId);
        return resolution == null || resolution.target() == effect ? null : resolution.target();
    }

    // the extra ticks, after the effects have ticked; on the server only, as in vanilla (the client would apply
    // damage or healing a second time)
    @Inject(method = "tickEffects", at = @At("RETURN"))
    private void onTickStatusEffects(CallbackInfo ci) {
        EffectUnifier unifier = Effectification.getEffectUnifier();
        if (unifier == null || !unifier.hasAnyExtraTick()) {
            return;
        }
        LivingEntity entity = (LivingEntity) (Object) this;
        if (entity.level().isClientSide()) {
            return;
        }
        //? if >=1.20.5 {
        Map<net.minecraft.core.Holder<MobEffect>, MobEffectInstance> activeEffects = getActiveEffectsMap();
        //?} else {
        /*Map<MobEffect, MobEffectInstance> activeEffects = getActiveEffectsMap();
        *///?}
        if (activeEffects.isEmpty()) {
            return;
        }
        // collected first: an extra tick may add or remove effects of this entity
        List<MobEffectInstance> ticking = null;
        List<List<MobEffect>> extras = null;
        for (MobEffectInstance instance : activeEffects.values()) {
            //? if >=1.20.5 {
            MobEffect effect = instance.getEffect().value();
            //?} else {
            /*MobEffect effect = instance.getEffect();
            *///?}
            List<MobEffect> extra = unifier.getExtraTickEffects(effect, EffectUtils.getEffectId(effect));
            if (extra.isEmpty()) continue;
            if (ticking == null) {
                ticking = new ArrayList<>();
                extras = new ArrayList<>();
            }
            ticking.add(instance);
            extras.add(extra);
        }
        if (ticking == null) {
            return;
        }
        for (int i = 0; i < ticking.size(); i++) {
            MobEffectInstance instance = ticking.get(i);
            // an infinite effect has duration -1: vanilla counts with the entity's age instead
            int duration = instance.isInfiniteDuration() ? entity.tickCount : instance.getDuration();
            for (MobEffect extraEffect : extras.get(i)) {
                if (unifier.shouldDiscardEffectTick(EffectUtils.getEffectId(extraEffect))) continue;
                effectification$applyExtraTick(entity, extraEffect, duration, instance.getAmplifier());
            }
        }
    }

    @Unique
    private static void effectification$applyExtraTick(LivingEntity entity, MobEffect extraEffect, int duration, int amplifier) {
        //? if >=1.20.2 {
        if (!extraEffect.shouldApplyEffectTickThisTick(duration, amplifier)) return;
        //?} else {
        /*if (!extraEffect.isDurationEffectTick(duration, amplifier)) return;
        *///?}
        //? if >=1.21.2 {
        /*if (entity.level() instanceof ServerLevel serverLevel) extraEffect.applyEffectTick(serverLevel, entity, amplifier);
        *///?} else {
        extraEffect.applyEffectTick(entity, amplifier);
        //?}
    }
}
