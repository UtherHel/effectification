package dev.utherhel.effectification.mixin;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets {@link dev.utherhel.effectification.EffectUnifier#convertInstance} turn a copy into the target effect. */
@Mixin(MobEffectInstance.class)
public interface MobEffectInstanceAccessor {
    //? if >=1.20.5 {
    @Mutable
    @Accessor("effect")
    void effectification$setEffect(net.minecraft.core.Holder<MobEffect> effect);
    //?} else {
    /*@Mutable
    @Accessor("effect")
    void effectification$setEffect(MobEffect effect);
    *///?}

    @Accessor("amplifier")
    void effectification$setAmplifier(int amplifier);

    @Accessor("hiddenEffect")
    MobEffectInstance effectification$getHiddenEffect();

    @Accessor("hiddenEffect")
    void effectification$setHiddenEffect(MobEffectInstance hiddenEffect);
}
