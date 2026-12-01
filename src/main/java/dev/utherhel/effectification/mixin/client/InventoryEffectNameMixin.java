package dev.utherhel.effectification.mixin.client;

import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import dev.utherhel.effectification.client.VisualEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if >=1.20.2 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//?} else {
/*import org.spongepowered.asm.mixin.injection.Redirect;
*///?}
//? if >=1.21.2 {
/*import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
*///?} else {
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
//?}

/**
 * onlyVisualChange: the inventory's effect list names the mapping's target. The name there comes from
 * MobEffect.getDisplayName, not from the instance's getDescriptionId (see StatusEffectInstanceMixin).
 */
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
//? if >=1.21.2 {
/*@Mixin(EffectsInInventory.class)
*///?} else {
@Mixin(EffectRenderingInventoryScreen.class)
//?}
public abstract class InventoryEffectNameMixin {
    //? if >=1.20.2 {
    @WrapOperation(method = "getEffectName", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/effect/MobEffect;getDisplayName()Lnet/minecraft/network/chat/Component;"))
    private Component effectification$visualName(MobEffect effect, Operation<Component> original) {
        return original.call(VisualEffects.shown(effect));
    }
    //?} else {
    /*@Redirect(method = "getEffectName", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/effect/MobEffect;getDisplayName()Lnet/minecraft/network/chat/Component;"))
    private Component effectification$visualName(MobEffect effect) {
        return VisualEffects.shown(effect).getDisplayName();
    }
    *///?}
}
