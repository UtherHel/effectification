package dev.utherhel.effectification.mixin;

import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.util.EffectUtils;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
//? if >=1.20.2 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//?} else {
/*import org.spongepowered.asm.mixin.injection.Redirect;
*///?}

/**
 * discardEffectTick at the call site: since 1.20.2 every vanilla effect that ticks (regeneration, poison, wither, ...)
 * overrides MobEffect.applyEffectTick in its own class, so an injection into MobEffect never runs for them. The
 * instance's tick calls applyEffectTick on the effect; skipping that call works for every effect class. A WrapOperation
 * (MixinExtras, shipped by Fabric Loader 0.15+ and NeoForge) so other mods can wrap the same call; 1.20.1 keeps a
 * Redirect, as Forge 47 does not always ship MixinExtras.
 */
@Mixin(MobEffectInstance.class)
public abstract class MobEffectInstanceTickMixin {
    //? if >=1.21.5 {
    /*@WrapOperation(method = "tickServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean effectification$discardTick(MobEffect effect, net.minecraft.server.level.ServerLevel level, LivingEntity entity, int amplifier, Operation<Boolean> original) {
        return effectification$discarded(effect) || original.call(effect, level, entity, amplifier);
    }
    *///?} else if >=1.21.2 {
    /*@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean effectification$discardTick(MobEffect effect, net.minecraft.server.level.ServerLevel level, LivingEntity entity, int amplifier, Operation<Boolean> original) {
        return effectification$discarded(effect) || original.call(effect, level, entity, amplifier);
    }
    *///?} else if >=1.20.5 {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean effectification$discardTick(MobEffect effect, LivingEntity entity, int amplifier, Operation<Boolean> original) {
        // true keeps the effect, as if the tick had run
        return effectification$discarded(effect) || original.call(effect, entity, amplifier);
    }
    //?} else if >=1.20.2 {
    /*@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private void effectification$discardTick(MobEffect effect, LivingEntity entity, int amplifier, Operation<Void> original) {
        if (!effectification$discarded(effect)) original.call(effect, entity, amplifier);
    }
    *///?} else {
    /*@Redirect(method = "applyEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private void effectification$discardTick(MobEffect effect, LivingEntity entity, int amplifier) {
        if (!effectification$discarded(effect)) effect.applyEffectTick(entity, amplifier);
    }
    *///?}

    @Unique
    private static boolean effectification$discarded(MobEffect effect) {
        EffectUnifier unifier = Effectification.getEffectUnifier();
        if (unifier == null) return false;
        String effectId = EffectUtils.getEffectId(effect);
        return effectId != null && unifier.shouldDiscardEffectTick(effectId);
    }
}
