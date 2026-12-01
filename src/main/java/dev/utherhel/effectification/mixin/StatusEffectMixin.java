package dev.utherhel.effectification.mixin;

import net.minecraft.world.effect.MobEffect;
import org.spongepowered.asm.mixin.Mixin;
//? if <1.20.2 {
/*import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.util.EffectUtils;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*///?}

/**
 * discardEffectTick for 1.20.1, where vanilla effects tick in MobEffect.applyEffectTick itself (also reached by
 * applyInstantenousEffect). From 1.20.2 each effect overrides applyEffectTick, so this injection would never run:
 * {@link MobEffectInstanceTickMixin} handles the tick at the call site, and the extra ticks check discardEffectTick
 * themselves. The class stays (empty) so the mixin list is the same on every version.
 */
@Mixin(MobEffect.class)
public class StatusEffectMixin {
    //? if <1.20.2 {
    /*@Inject(method = "applyEffectTick", at = @At("HEAD"), cancellable = true)
    private void onApplyUpdateEffect(LivingEntity entity, int amplifier, CallbackInfo ci) {
        EffectUnifier unifier = Effectification.getEffectUnifier();
        if (unifier == null) {
            return;
        }
        String effectId = EffectUtils.getEffectId((MobEffect) (Object) this);
        if (effectId != null && unifier.shouldDiscardEffectTick(effectId)) {
            ci.cancel();
        }
    }
    *///?}
}
