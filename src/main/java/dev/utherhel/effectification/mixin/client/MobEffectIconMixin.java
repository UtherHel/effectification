package dev.utherhel.effectification.mixin.client;

import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import dev.utherhel.effectification.client.VisualEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if >=26.2 {
/*import net.minecraft.client.gui.Hud;
*///?} else if >=1.21.6 {
/*import net.minecraft.client.gui.Gui;
*///?}
//? if >=1.21.6 {
/*import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
*///?} else {
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.MobEffectTextureManager;
import net.minecraft.world.effect.MobEffect;
//?}
//? if >=1.20.5 && <1.21.6 {
import net.minecraft.core.Holder;
//?}

/**
 * onlyVisualChange: the HUD and the inventory draw the icon of the mapping's target. Both look the icon up in one
 * place: MobEffectTextureManager.get before 1.21.6, Gui.getMobEffectSprite since, Hud.getMobEffectSprite since 26.2.
 */
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
//? if >=26.2 {
/*@Mixin(Hud.class)
*///?} else if >=1.21.6 {
/*@Mixin(Gui.class)
*///?} else {
@Mixin(MobEffectTextureManager.class)
//?}
public abstract class MobEffectIconMixin {
    /** Set while the target's icon is looked up, so a visual mapping of the target is not followed again. */
    @Unique
    private static boolean effectification$lookingUpTarget;

    //? if >=1.21.6 {
    /*@Shadow
    public static ResourceLocation getMobEffectSprite(Holder<MobEffect> effect) {
        throw new AssertionError();
    }

    @Inject(method = "getMobEffectSprite", at = @At("HEAD"), cancellable = true)
    private static void effectification$visualIcon(Holder<MobEffect> effect, CallbackInfoReturnable<ResourceLocation> cir) {
        if (effectification$lookingUpTarget) {
            return;
        }
        Holder<MobEffect> shown = VisualEffects.shown(effect);
        if (shown != effect) {
            effectification$lookingUpTarget = true;
            try {
                cir.setReturnValue(getMobEffectSprite(shown));
            } finally {
                effectification$lookingUpTarget = false;
            }
        }
    }
    *///?} else if >=1.20.5 {
    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private void effectification$visualIcon(Holder<MobEffect> effect, CallbackInfoReturnable<TextureAtlasSprite> cir) {
        if (effectification$lookingUpTarget) {
            return;
        }
        Holder<MobEffect> shown = VisualEffects.shown(effect);
        if (shown != effect) {
            effectification$lookingUpTarget = true;
            try {
                cir.setReturnValue(((MobEffectTextureManager) (Object) this).get(shown));
            } finally {
                effectification$lookingUpTarget = false;
            }
        }
    }
    //?} else {
    /*@Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private void effectification$visualIcon(MobEffect effect, CallbackInfoReturnable<TextureAtlasSprite> cir) {
        if (effectification$lookingUpTarget) {
            return;
        }
        MobEffect shown = VisualEffects.shown(effect);
        if (shown != effect) {
            effectification$lookingUpTarget = true;
            try {
                cir.setReturnValue(((MobEffectTextureManager) (Object) this).get(shown));
            } finally {
                effectification$lookingUpTarget = false;
            }
        }
    }
    *///?}
}
