package dev.utherhel.effectification.selftest;

import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectUnifier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Client scenes of the self-test (client-only class). {@link #title} runs from the title screen without a world
 * (dev/mt.py client), {@link #client} in the world of a dedicated server (dev/mt.py mp).
 *
 * <p>The client has only the static mappings: the others are data-pack files on the server and must arrive with the
 * sync packet (data/MappingSync), which the visual-only rename on the client shows.
 */
final class ClientScenarios {
    private ClientScenarios() {
    }

    static void title(Script<Minecraft> s) {
        if (s.scene("title")) {
            s.check("unifier_ready", mc -> Effectification.getEffectUnifier() != null ? null
                : "no effect unifier on the client");
        }
    }

    static void client(Script<Minecraft> s) {
        if (s.scene("client")) {
            s.check("player_present", mc -> mc.player != null && mc.player.isAlive() ? null : "no living local player");
            if (!ClientSelfTest.serverMod()) {
                s.check("unifier_ready", mc -> Effectification.getEffectUnifier() != null ? null
                    : "no effect unifier on the client");
                return;
            }
            // the server's player scene gives night_vision II (-> conduit_power, amplifier x3) and fire_resistance
            // (onlyVisualChange -> named water_breathing)
            s.until("effects from the server", 20 * 60, mc -> mc.player.hasEffect(MobEffects.CONDUIT_POWER)
                    && mc.player.hasEffect(MobEffects.FIRE_RESISTANCE))
                .check("converted_effect_received", mc -> {
                    MobEffectInstance i = mc.player.getEffect(MobEffects.CONDUIT_POWER);
                    return i != null && i.getAmplifier() == 3 ? null
                        : "conduit_power amplifier " + (i == null ? null : i.getAmplifier()) + ", expected 3";
                })
                .eventually("server_mappings_synced", 20 * 30, mc -> {
                    EffectUnifier u = Effectification.getEffectUnifier();
                    return u != null && u.getMapping("minecraft:poison") != null ? null
                        : "the client has no mapping for minecraft:poison: the server's mappings did not reach it";
                })
                // the way a player opens it: the command, the server's OpenGui packet, the screen
                .run(mc -> mc.getConnection().sendCommand("effectification gui"))
                .eventually("editor_opens", 20 * 10, mc -> ClientCompat.screen(mc)
                    instanceof dev.utherhel.effectification.client.gui.MappingsScreen ? null
                    : "/effectification gui did not open the mapping editor: " + ClientCompat.screenName(mc))
                .run(mc -> ClientCompat.setScreen(mc, null))
                // the server's no_op scene: it deops the player, then Save and Delete must be ignored
                .run(mc -> SelfTest.raise(SelfTest.EDITOR_DONE))
                .until("the server to take operator rights", 20 * 60, mc -> SelfTest.flag(SelfTest.DEOPPED))
                .run(mc -> {
                    dev.utherhel.effectification.client.gui.MappingsScreen.callbacks().saveFile(
                        "effectification/mt_noop.json", "{\"mappings\": []}");
                    dev.utherhel.effectification.client.gui.MappingsScreen.callbacks().deleteFile("effectification/mt_keep.json");
                })
                .waitTicks(10)
                .run(mc -> SelfTest.raise(SelfTest.NOOP_SENT))
                .check("visual_only_renamed_on_client", mc -> {
                    // no i.getEffect() first (see the server's visual_only_renamed)
                    MobEffectInstance i = mc.player.getEffect(MobEffects.FIRE_RESISTANCE);
                    String want = TestCompat.effect(MobEffects.WATER_BREATHING).getDescriptionId();
                    return i != null && want.equals(i.getDescriptionId()) ? null
                        : "the client names fire_resistance " + (i == null ? null : i.getDescriptionId()) + ", expected "
                        + want;
                })
                .check("visual_only_shown_as_target", mc -> {
                    // the effect the HUD and the inventory draw (icon, inventory name), from the effect alone
                    Object shown = TestCompat.effect(dev.utherhel.effectification.client.VisualEffects.shown(
                        MobEffects.FIRE_RESISTANCE));
                    return shown == TestCompat.effect(MobEffects.WATER_BREATHING) ? null
                        : "fire_resistance is shown as " + shown + ", expected water_breathing";
                })
                .check("visual_only_icon_on_client", mc -> {
                    //? if >=26.2 {
                    /*Object got = net.minecraft.client.gui.Hud.getMobEffectSprite(MobEffects.FIRE_RESISTANCE);
                    Object want = net.minecraft.client.gui.Hud.getMobEffectSprite(MobEffects.WATER_BREATHING);
                    *///?} else if >=1.21.6 {
                    /*Object got = net.minecraft.client.gui.Gui.getMobEffectSprite(MobEffects.FIRE_RESISTANCE);
                    Object want = net.minecraft.client.gui.Gui.getMobEffectSprite(MobEffects.WATER_BREATHING);
                    *///?} else {
                    Object got = mc.getMobEffectTextures().get(MobEffects.FIRE_RESISTANCE);
                    Object want = mc.getMobEffectTextures().get(MobEffects.WATER_BREATHING);
                    //?}
                    return want.equals(got) ? null
                        : "fire_resistance's icon is " + got + ", expected water_breathing's " + want;
                });
        }
    }
}
