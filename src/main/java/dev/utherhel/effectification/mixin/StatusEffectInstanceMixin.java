package dev.utherhel.effectification.mixin;

import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.util.EffectUtils;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Visual-only mappings: the instance keeps its effect and shows the name of the target. Real conversions replace the
 * instance when the effect is added ({@link LivingEntityMixin}), so nothing is swapped here for them.
 */
@Mixin(MobEffectInstance.class)
public abstract class StatusEffectInstanceMixin {

    @Shadow
    //? if >=1.20.5 {
    public abstract net.minecraft.core.Holder<MobEffect> getEffect();
    //?} else {
    /*public abstract MobEffect getEffect();
    *///?}

    @Inject(method = "getDescriptionId", at = @At("RETURN"), cancellable = true)
    private void onGetTranslationKey(CallbackInfoReturnable<String> cir) {
        EffectUnifier unifier = Effectification.getEffectUnifier();
        if (unifier == null) {
            return;
        }
        //? if >=1.20.5 {
        MobEffect effect = this.getEffect().value();
        //?} else {
        /*MobEffect effect = this.getEffect();
        *///?}
        EffectMappingEntry mapping = unifier.getMapping(EffectUtils.getEffectId(effect));
        if (mapping == null || !mapping.isOnlyVisualChange()) {
            return;
        }
        MobEffect targetEffect = mapping.getResolvedTargetEffect();
        if (targetEffect != null && targetEffect != effect) {
            cir.setReturnValue(targetEffect.getDescriptionId());
        }
    }
}
