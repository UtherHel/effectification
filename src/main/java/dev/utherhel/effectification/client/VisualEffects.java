package dev.utherhel.effectification.client;

import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.util.EffectUtils;
import net.minecraft.world.effect.MobEffect;
//? if >=1.20.5 {
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
//?}

/**
 * The effect to show for an effect: an onlyVisualChange mapping keeps the instance and shows its target (name and
 * icon); everything else shows itself. Real conversions already replaced the instance, so they are not looked at here.
 */
public final class VisualEffects {
    private VisualEffects() {
    }

    /** The target of the effect's onlyVisualChange mapping, or the effect itself. */
    public static MobEffect shown(MobEffect effect) {
        if (effect == null) {
            return null;
        }
        EffectUnifier unifier = Effectification.getEffectUnifier();
        if (unifier == null) {
            return effect;
        }
        EffectMappingEntry mapping = unifier.getMapping(EffectUtils.getEffectId(effect));
        if (mapping == null || !mapping.isOnlyVisualChange()) {
            return effect;
        }
        MobEffect target = mapping.getResolvedTargetEffect();
        return target != null ? target : effect;
    }

    //? if >=1.20.5 {
    /** {@link #shown(MobEffect)} for a holder; the same holder when nothing changes. */
    public static Holder<MobEffect> shown(Holder<MobEffect> effect) {
        if (effect == null) {
            return null;
        }
        MobEffect shown = shown(effect.value());
        return shown == effect.value() ? effect : BuiltInRegistries.MOB_EFFECT.wrapAsHolder(shown);
    }
    //?}
}
