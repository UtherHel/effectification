package dev.utherhel.effectification.selftest;

import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.util.EffectUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Server scenes of Effectification, on the test mappings (dev/modtest.toml, files_server): static ones in
 * config/effectification/static_mappings.json, the others in a world data pack, night_vision in
 * config/effectification/mappings/global.json and dolphins_grace in a 2.0 effectification.toml that is converted:
 *
 * <pre>
 * static   modtest:ghost_effect   -> glowing           a registry alias for an id no mod registers
 *          bad_omen               -> glowing           a registered source: converted at runtime
 * pack     poison                 -> wither            amplifier x2
 *          fire_resistance        -> water_breathing   onlyVisualChange
 *          hunger                 -> weakness          unidirectional
 *          luck                   -> luck              extraApplyEffectTick poison
 *          unluck                 -> unluck            discardEffectTick regeneration
 *          slow_fall*             -> levitation        wildcard
 *          blind* !blindness      -> darkness          wildcard whose only match is excluded
 *          invisibility           -> water_breathing   extraApplyEffectTick poison (the target differs)
 * global   night_vision           -> conduit_power     amplifier x3 (the mp player scene)
 * toml     dolphins_grace         -> speed             converted to config/effectification/mappings/converted.json
 * </pre>
 *
 * Every effect goes on its own pig (NoAI, 100 health: wither and poison ticks never kill it).
 */
final class Scenarios {
    private static final String CONVERT = "mt_eff_convert";
    private static final String VISUAL = "mt_eff_visual";
    private static final String UNI = "mt_eff_uni";
    private static final String EXTRA = "mt_eff_extra";
    private static final String DISCARD = "mt_eff_discard";
    private static final String WILD = "mt_eff_wild";
    private static final String EXCLUDED = "mt_eff_excluded";
    private static final String STATIC = "mt_eff_static";
    private static final String STATIC_REGISTERED = "mt_eff_static_registered";
    private static final String EXTRA_TARGET = "mt_eff_extra_target";
    /** No effect at all: whatever hurts it (suffocation, a fall) would also explain the extra_tick damage. */
    private static final String CONTROL = "mt_eff_control";
    /** Regeneration without the unluck of the mapping: discardEffectTick blocks the effect's tick everywhere, so no healing. */
    private static final String CONTROL_DISCARD = "mt_eff_control_discard";
    private static final String[] PIGS = {CONVERT, VISUAL, UNI, EXTRA, DISCARD, WILD, EXCLUDED, STATIC,
        STATIC_REGISTERED, EXTRA_TARGET, CONTROL, CONTROL_DISCARD};
    /** The test data pack (dev/modtest.toml) and the pack the editor writes to. */
    static final String TEST_PACK_FILE = "datapacks/modtest/data/modtest/effectification/mappings/selftest.json";
    static final String RELOAD_FILE = "datapacks/modtest/data/modtest/effectification/mappings/reload.json";
    static final String EDITOR_FILE = "datapacks/effectification_gui/data/effectification/effectification/mappings/";
    private static final int MINUTE = 20 * 60;
    static final String LEGACY_FILE = "datapacks/modtest/data/modtest/effectification/mappings/loaded.json";
    private static final String LOADED = "mt_eff_loaded";
    /**
     * A pig saved by an older version: health_boost II still under its own id, with its +8 max health modifier.
     * The format of the saved effects and attributes changes with the version.
     */
    //? if >=1.21.2 {
    /*private static final String LEGACY_PIG_NBT = "Health:18f,active_effects:[{id:\"minecraft:health_boost\",amplifier:1b,duration:2400}],"
        + "attributes:[{id:\"minecraft:max_health\",base:10d,modifiers:[{id:\"minecraft:effect.health_boost\",amount:8d,operation:\"add_value\"}]}]";
    *///?} else if >=1.21 {
    private static final String LEGACY_PIG_NBT = "Health:18f,active_effects:[{id:\"minecraft:health_boost\",amplifier:1b,duration:2400}],"
        + "attributes:[{id:\"minecraft:generic.max_health\",base:10d,modifiers:[{id:\"minecraft:effect.health_boost\",amount:8d,operation:\"add_value\"}]}]";
    //?} else if >=1.20.5 {
    /*private static final String LEGACY_PIG_NBT = "Health:18f,active_effects:[{id:\"minecraft:health_boost\",amplifier:1b,duration:2400}],"
        + "attributes:[{id:\"minecraft:generic.max_health\",base:10d,modifiers:[{uuid:[I;1567558562,294012588,-1198078436,1559140812],"
        + "name:\"effect.minecraft.health_boost 1\",amount:8d,operation:\"add_value\"}]}]";
    *///?} else if >=1.20.2 {
    /*private static final String LEGACY_PIG_NBT = "Health:18f,active_effects:[{id:\"minecraft:health_boost\",amplifier:1b,duration:2400}],"
        + "Attributes:[{Name:\"minecraft:generic.max_health\",Base:10d,Modifiers:[{UUID:[I;1567558562,294012588,-1198078436,1559140812],"
        + "Name:\"effect.minecraft.health_boost 1\",Amount:8d,Operation:0}]}]";
    *///?} else {
    /*private static final String LEGACY_PIG_NBT = "Health:18f,ActiveEffects:[{Id:21,Amplifier:1b,Duration:2400}],"
        + "Attributes:[{Name:\"minecraft:generic.max_health\",Base:10d,Modifiers:[{UUID:[I;1567558562,294012588,-1198078436,1559140812],"
        + "Name:\"effect.minecraft.health_boost 1\",Amount:8d,Operation:0}]}]";
    *///?}

    private Scenarios() {
    }

    static void server(Script<MinecraftServer> s) {
        if (s.scene("config")) {
            s.check("dynamic_mapping_loaded", srv -> {
                EffectUnifier u = Effectification.getEffectUnifier();
                if (u == null) return "no effect unifier";
                EffectMappingEntry m = u.getMapping("minecraft:poison");
                return m != null && "minecraft:wither".equals(m.getTargetEffect()) ? null
                    : "the test config's minecraft:poison -> minecraft:wither mapping is not loaded (got " + m + ")";
            }).check("mapping_from_data_pack", srv -> {
                EffectMappingEntry m = Effectification.getEffectUnifier().getMapping("minecraft:poison");
                return m != null && m.getOrigin().startsWith("data/modtest/effectification/mappings/") ? null
                    : "minecraft:poison should come from the test data pack, not " + (m == null ? null : m.getOrigin());
            }).check("static_mapping_loaded", srv ->
                Effectification.getEffectUnifier().getStaticMappings().containsKey("modtest:ghost_effect") ? null
                    : "static mappings: " + Effectification.getEffectUnifier().getStaticMappings().keySet())
                .check("global_mapping_loaded", srv -> {
                    EffectMappingEntry m = Effectification.getEffectUnifier().getMapping("minecraft:night_vision");
                    return m != null && m.getOrigin().startsWith("config/effectification/mappings/global.json") ? null
                        : "config/effectification/mappings/global.json was not read: " + (m == null ? null : m.getOrigin());
                })
                .check("defaults_loaded", srv -> {
                    EffectMappingEntry m = Effectification.getEffectUnifier().getMapping("relics:stun");
                    return m != null && m.getOrigin().startsWith("data/effectification/effectification/mappings/defaults.json")
                        ? null : "the built-in defaults.json did not load (relics:stun -> " + m + ")";
                })
                .check("legacy_toml_converted", srv -> {
                    java.nio.file.Path dir = Effectification.configDir();
                    EffectMappingEntry m = Effectification.getEffectUnifier().getMapping("minecraft:dolphins_grace");
                    if (m == null || !m.getOrigin().contains("converted.json")) {
                        return "the 2.0 mapping dolphins_grace -> speed was not converted: " + m;
                    }
                    if (!java.nio.file.Files.exists(dir.resolve("effectification.toml.old"))) {
                        return "effectification.toml was not renamed to effectification.toml.old";
                    }
                    try {
                        String converted = java.nio.file.Files.readString(dir.resolve("mappings/converted.json"));
                        return converted.contains("relics:stun") ? "an old built-in mapping was copied into converted.json"
                            : null;
                    } catch (java.io.IOException e) {
                        return "cannot read converted.json: " + e;
                    }
                });
        }
        if (s.scene("effects")) {
            s.run(srv -> {
                Probe.cmd(srv, "kill @e[type=!minecraft:player]");
                for (String p : PIGS) {
                    Probe.cmd(srv, "summon minecraft:pig 0 -60 4 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"" + p + "\"]}");
                    LivingEntity e = Probe.living(srv, p);
                    e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
                    e.setHealth(100);
                }
                pig(srv, CONVERT).addEffect(new MobEffectInstance(MobEffects.POISON, MINUTE, 1));
                pig(srv, VISUAL).addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MINUTE, 1));
                pig(srv, UNI).addEffect(new MobEffectInstance(MobEffects.HUNGER, MINUTE, 0));
                pig(srv, EXTRA).addEffect(new MobEffectInstance(MobEffects.LUCK, MINUTE, 0));
                pig(srv, DISCARD).setHealth(40);
                pig(srv, DISCARD).addEffect(new MobEffectInstance(MobEffects.UNLUCK, MINUTE, 0));
                pig(srv, DISCARD).addEffect(new MobEffectInstance(MobEffects.REGENERATION, MINUTE, 2));
                pig(srv, CONTROL_DISCARD).setHealth(40);
                pig(srv, CONTROL_DISCARD).addEffect(new MobEffectInstance(MobEffects.REGENERATION, MINUTE, 2));
                pig(srv, WILD).addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, MINUTE, 0));
                pig(srv, EXCLUDED).addEffect(new MobEffectInstance(MobEffects.BLINDNESS, MINUTE, 0));
                Probe.cmd(srv, "effect give @e[tag=" + STATIC + "] modtest:ghost_effect 60 0 true");
                pig(srv, STATIC_REGISTERED).addEffect(new MobEffectInstance(MobEffects.BAD_OMEN, MINUTE, 0));
                pig(srv, EXTRA_TARGET).addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, MINUTE, 0));
            })
                .waitTicks(80)
                .check("converted_to_target", srv -> pig(srv, CONVERT).hasEffect(MobEffects.WITHER) ? null
                    : "a pig given poison has no wither: " + effects(pig(srv, CONVERT)))
                .check("amplifier_multiplied", srv -> {
                    MobEffectInstance i = pig(srv, CONVERT).getEffect(MobEffects.WITHER);
                    return i != null && i.getAmplifier() == 2 ? null
                        : "poison amplifier 1 x2 should be wither amplifier 2: " + effects(pig(srv, CONVERT));
                })
                .check("source_still_seen", srv -> pig(srv, CONVERT).hasEffect(MobEffects.POISON) ? null
                    : "hasEffect(poison) is false on the converted pig, although the mapping is not unidirectional "
                    + "(CHANGELOG: only unidirectional mappings hide the source from hasEffect)")
                .check("unidirectional_converted", srv -> pig(srv, UNI).hasEffect(MobEffects.WEAKNESS) ? null
                    : "a pig given hunger has no weakness: " + effects(pig(srv, UNI)))
                .check("unidirectional_hides_source", srv -> !pig(srv, UNI).hasEffect(MobEffects.HUNGER) ? null
                    : "hasEffect(hunger) is true although the mapping is unidirectional")
                .check("unidirectional_remove_by_source", srv -> {
                    LivingEntity p = pig(srv, UNI);
                    p.removeEffect(MobEffects.HUNGER);
                    return !p.hasEffect(MobEffects.WEAKNESS) ? null
                        : "removeEffect(hunger) left the converted weakness of a unidirectional mapping: " + effects(p);
                })
                .check("visual_only_not_converted", srv -> {
                    LivingEntity p = pig(srv, VISUAL);
                    MobEffectInstance i = p.getEffect(MobEffects.FIRE_RESISTANCE);
                    return i != null && i.getAmplifier() == 1 && !p.hasEffect(MobEffects.WATER_BREATHING) ? null
                        : "onlyVisualChange should keep fire_resistance (amplifier 1): " + effects(p);
                })
                .check("visual_only_renamed", srv -> {
                    // no i.getEffect() first: the name must be right however the instance is reached (a tooltip or
                    // the HUD reads getDescriptionId() directly)
                    MobEffectInstance i = pig(srv, VISUAL).getEffect(MobEffects.FIRE_RESISTANCE);
                    String want = TestCompat.effect(MobEffects.WATER_BREATHING).getDescriptionId();
                    return i != null && want.equals(i.getDescriptionId()) ? null
                        : "fire_resistance is named " + (i == null ? null : i.getDescriptionId()) + ", expected " + want;
                })
                .check("extra_tick_applied", srv -> pig(srv, EXTRA).getHealth() < 100 ? null
                    : "luck with extraApplyEffectTick poison did no poison damage in 80 ticks (health "
                    + pig(srv, EXTRA).getHealth() + ")")
                .check("extra_tick_control", srv -> pig(srv, CONTROL).getHealth() == 100 ? null
                    : "a pig without effects lost health (" + pig(srv, CONTROL).getHealth() + "): the extra_tick checks"
                    + " cannot tell poison ticks from other damage")
                .check("discard_tick_blocks", srv -> Probe.near("health of a pig with unluck and regeneration II whose"
                    + " tick is discarded", pig(srv, DISCARD).getHealth(), 40, 1e-3))
                .check("discard_tick_global", srv -> Probe.near("health of a pig with regeneration II but no unluck:"
                    + " discardEffectTick blocks the effect's tick everywhere", pig(srv, CONTROL_DISCARD).getHealth(), 40, 1e-3))
                .check("wildcard_converted", srv -> pig(srv, WILD).hasEffect(MobEffects.LEVITATION) ? null
                    : "slow_falling (slow_fall*) was not converted to levitation: " + effects(pig(srv, WILD)))
                .check("wildcard_exclusion", srv -> {
                    LivingEntity p = pig(srv, EXCLUDED);
                    return p.hasEffect(MobEffects.BLINDNESS) && !p.hasEffect(MobEffects.DARKNESS) ? null
                        : "blindness is excluded from blind* but was converted: " + effects(p);
                })
                .check("static_alias", srv -> pig(srv, STATIC).hasEffect(MobEffects.GLOWING) ? null
                    : "/effect give ... modtest:ghost_effect did not give glowing: " + effects(pig(srv, STATIC)))
                .check("static_alias_lookup", srv ->
                    EffectUtils.getEffectByName("modtest:ghost_effect") == TestCompat.effect(MobEffects.GLOWING) ? null
                        : "the effect registry gives " + EffectUtils.getEffectByName("modtest:ghost_effect")
                        + " for modtest:ghost_effect, expected glowing")
                .check("static_registered_converted", srv -> {
                    LivingEntity p = pig(srv, STATIC_REGISTERED);
                    return p.hasEffect(MobEffects.GLOWING) && p.hasEffect(MobEffects.BAD_OMEN) ? null
                        : "a static mapping of the registered bad_omen should convert it to glowing (and still be"
                        + " found as bad_omen): " + effects(p);
                })
                .check("extra_tick_other_target", srv -> pig(srv, EXTRA_TARGET).getHealth() < 100 ? null
                    : "invisibility -> water_breathing with extraApplyEffectTick poison did no poison damage (health "
                    + pig(srv, EXTRA_TARGET).getHealth() + "): " + effects(pig(srv, EXTRA_TARGET)))
                .run(srv -> pig(srv, CONVERT).addEffect(new MobEffectInstance(MobEffects.POISON, MINUTE, 3)))
                .check("amplifier_follows_upgrade", srv -> {
                    MobEffectInstance i = pig(srv, CONVERT).getEffect(MobEffects.WITHER);
                    return i != null && i.getAmplifier() == 6 ? null
                        : "poison upgraded to amplifier 3 x2 should be wither amplifier 6: " + effects(pig(srv, CONVERT));
                })
                .check("remove_by_source", srv -> {
                    LivingEntity p = pig(srv, CONVERT);
                    p.removeEffect(MobEffects.POISON);
                    return !p.hasEffect(MobEffects.WITHER) ? null
                        : "removeEffect(poison) left the converted wither: " + effects(p);
                })
                .run(srv -> Probe.cmd(srv, "kill @e[type=!minecraft:player]"));
        }
        if (s.scene("file_names")) {
            s.check("editor_ids_stay_in_the_pack", srv -> {
                for (String bad : new String[] {"../x.json", "./x.json", "a/../x.json", "ns./x.json", "a/b/x.json", "../../x"}) {
                    if (dev.utherhel.effectification.gui.MappingFileNames.toValidId(bad) != null) return "accepted " + bad;
                }
                String ok = dev.utherhel.effectification.gui.MappingFileNames.toValidId("my.pack/my_file.json");
                return "my.pack/my_file.json".equals(ok) ? null : "refused my.pack/my_file.json: " + ok;
            });
        }
        if (s.scene("reload")) {
            long[] before = {0};
            String[] original = {null};
            s.run(srv -> {
                before[0] = Effectification.getEffectUnifierVersion();
                Probe.cmd(srv, "reload");
            })
                .eventually("mappings_after_reload", 20 * 30, srv -> {
                    if (Effectification.getEffectUnifierVersion() == before[0]) return "the mappings were not read again";
                    EffectMappingEntry m = Effectification.getEffectUnifier().getMapping("minecraft:poison");
                    return m != null ? null : "minecraft:poison lost its mapping on /reload";
                })
                // change the world's data pack, then /reload: the new files must win, the removed mapping must go
                .run(srv -> {
                    java.nio.file.Path pack = world(srv, TEST_PACK_FILE);
                    try {
                        original[0] = java.nio.file.Files.readString(pack);
                        java.nio.file.Files.writeString(pack, original[0].replaceAll(
                            "\\{[^{}]*\"minecraft:poison\"[^{}]*\\},?", ""));
                        java.nio.file.Files.writeString(world(srv, RELOAD_FILE), "{\"mappings\": [{\"source\":"
                            + " \"minecraft:mining_fatigue\", \"targets\": [\"minecraft:slowness\"]}]}");
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    before[0] = Effectification.getEffectUnifierVersion();
                    Probe.cmd(srv, "reload");
                })
                .eventually("reload_reads_new_file", 20 * 30, srv -> {
                    if (Effectification.getEffectUnifierVersion() == before[0]) return "the mappings were not read again";
                    EffectMappingEntry m = Effectification.getEffectUnifier().getMapping("minecraft:mining_fatigue");
                    return m != null && "minecraft:slowness".equals(m.getTargetEffect()) ? null
                        : "the mapping added to the data pack before /reload is missing: " + m;
                })
                .check("reload_drops_removed_mapping", srv -> {
                    EffectMappingEntry m = Effectification.getEffectUnifier().getMapping("minecraft:poison");
                    return m == null || !m.getOrigin().startsWith("data/modtest/") ? null
                        : "minecraft:poison was removed from the data pack but is still mapped from " + m.getOrigin();
                })
                .run(srv -> {
                    try {
                        if (original[0] != null) java.nio.file.Files.writeString(world(srv, TEST_PACK_FILE), original[0]);
                        java.nio.file.Files.deleteIfExists(world(srv, RELOAD_FILE));
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    before[0] = Effectification.getEffectUnifierVersion();
                    Probe.cmd(srv, "reload");
                })
                .eventually("reload_restores", 20 * 30, srv -> {
                    if (Effectification.getEffectUnifierVersion() == before[0]) return "the mappings were not read again";
                    return Effectification.getEffectUnifier().getMapping("minecraft:poison") != null
                        && Effectification.getEffectUnifier().getMapping("minecraft:mining_fatigue") == null ? null
                        : "the restored data pack did not load again";
                });
        }
        // an effect saved by an older version of the mod under its source, with the source's attribute modifier, as a
        // world from before the conversion has it: loading the entity must convert the effect and move the modifiers
        if (s.scene("loaded_effects")) {
            long[] before = {0};
            s.run(srv -> {
                try {
                    java.nio.file.Files.writeString(world(srv, LEGACY_FILE), "{\"mappings\": [{\"source\":"
                        + " \"minecraft:health_boost\", \"targets\": [\"minecraft:slowness\"], \"amplifierMultiplier\": 2.0}]}");
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
                before[0] = Effectification.getEffectUnifierVersion();
                Probe.cmd(srv, "reload");
            })
                .eventually("loaded_mapping_ready", 20 * 30, srv -> {
                    if (Effectification.getEffectUnifierVersion() == before[0]) return "the mappings were not read again";
                    return Effectification.getEffectUnifier().getMapping("minecraft:health_boost") != null ? null
                        : "the test mapping health_boost -> slowness did not load";
                })
                .run(srv -> {
                    Probe.cmd(srv, "kill @e[tag=" + LOADED + "]");
                    Probe.cmd(srv, "summon minecraft:pig 0 -60 8 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\""
                        + LOADED + "\"]," + LEGACY_PIG_NBT + "}");
                })
                .waitTicks(5)
                .check("loaded_converted", srv -> {
                    LivingEntity p = pig(srv, LOADED);
                    MobEffectInstance target = null;
                    for (MobEffectInstance i : p.getActiveEffects()) {
                        String id = EffectUtils.getEffectId(TestCompat.effect(i.getEffect()));
                        if ("minecraft:health_boost".equals(id)) return "the saved health_boost is still active: " + effects(p);
                        if ("minecraft:slowness".equals(id)) target = i;
                    }
                    return target != null && target.getAmplifier() == 2 ? null
                        : "the saved health_boost amplifier 1 x2 should load as slowness amplifier 2: " + effects(p);
                })
                .check("loaded_source_modifier_removed", srv -> Probe.near("max health of a pig whose saved"
                    + " health_boost II (+8) was converted", pig(srv, LOADED).getAttribute(Attributes.MAX_HEALTH).getValue(), 10, 1e-6))
                .check("loaded_health_clamped", srv -> {
                    LivingEntity p = pig(srv, LOADED);
                    return p.getHealth() <= p.getMaxHealth() + 1e-6 ? null
                        : "the saved health 18 is above the converted max health: " + p.getHealth() + " > " + p.getMaxHealth();
                })
                .check("loaded_target_modifier_added", srv -> Probe.near("movement speed of a pig with the loaded"
                    + " slowness III (0.25 x (1 - 0.45))", pig(srv, LOADED).getAttribute(Attributes.MOVEMENT_SPEED).getValue(),
                    0.25 * (1 - 0.45), 1e-6))
                .run(srv -> {
                    Probe.cmd(srv, "kill @e[tag=" + LOADED + "]");
                    try {
                        java.nio.file.Files.deleteIfExists(world(srv, LEGACY_FILE));
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    before[0] = Effectification.getEffectUnifierVersion();
                    Probe.cmd(srv, "reload");
                })
                .eventually("loaded_mapping_removed", 20 * 30, srv -> {
                    if (Effectification.getEffectUnifierVersion() == before[0]) return "the mappings were not read again";
                    return Effectification.getEffectUnifier().getMapping("minecraft:health_boost") == null ? null
                        : "the test mapping health_boost -> slowness is still loaded";
                });
        }
    }

    static void player(Script<MinecraftServer> s) {
        if (s.scene("player")) {
            s.run(srv -> {
                ServerPlayer p = SelfTest.player(srv);
                Probe.cmd(srv, "op " + p.getScoreboardName()); // the client scene opens the editor
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 5 * MINUTE, 1));
                p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 5 * MINUTE, 0));
            }).waitTicks(10)
                .check("player_effect_converted", srv -> {
                    MobEffectInstance i = SelfTest.player(srv).getEffect(MobEffects.CONDUIT_POWER);
                    return i != null && i.getAmplifier() == 3 ? null
                        : "night_vision amplifier 1 x3 should be conduit_power amplifier 3: " + effects(SelfTest.player(srv));
                });
        }
        // a player without operator rights sends Save and Delete (the modded client, after its editor scene): the
        // server must neither write nor delete a file
        if (SelfTest.WAIT_CLIENT && s.scene("no_op")) {
            s.run(srv -> {
                try {
                    java.nio.file.Path keep = world(srv, EDITOR_FILE + "mt_keep.json");
                    java.nio.file.Files.createDirectories(keep.getParent());
                    java.nio.file.Files.writeString(keep, "{\"mappings\": []}");
                    java.nio.file.Files.deleteIfExists(world(srv, EDITOR_FILE + "mt_noop.json"));
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            })
                .until("the client's editor scene", 20 * 120, srv -> SelfTest.flag(SelfTest.EDITOR_DONE))
                .run(srv -> {
                    Probe.cmd(srv, "deop " + SelfTest.player(srv).getScoreboardName());
                    SelfTest.raise(SelfTest.DEOPPED);
                })
                .until("the client's Save/Delete without op", 20 * 60, srv -> SelfTest.flag(SelfTest.NOOP_SENT))
                .waitTicks(40)
                .check("save_refused", srv -> !java.nio.file.Files.exists(world(srv, EDITOR_FILE + "mt_noop.json")) ? null
                    : "a player without operator rights created effectification/mt_noop.json")
                .check("delete_refused", srv -> java.nio.file.Files.exists(world(srv, EDITOR_FILE + "mt_keep.json")) ? null
                    : "a player without operator rights deleted effectification/mt_keep.json")
                .run(srv -> {
                    try {
                        java.nio.file.Files.deleteIfExists(world(srv, EDITOR_FILE + "mt_keep.json"));
                        java.nio.file.Files.deleteIfExists(world(srv, EDITOR_FILE + "mt_noop.json"));
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                });
        }
    }

    // ---------------------------------------------------------------- helpers
    /** A path inside the world folder. */
    static java.nio.file.Path world(MinecraftServer srv, String path) {
        return srv.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve(path).normalize();
    }

    static LivingEntity pig(MinecraftServer srv, String tag) {
        return Probe.living(srv, tag);
    }

    static String effects(LivingEntity e) {
        StringBuilder sb = new StringBuilder("[");
        for (MobEffectInstance i : e.getActiveEffects()) {
            if (sb.length() > 1) sb.append(", ");
            sb.append(EffectUtils.getEffectId(TestCompat.effect(i.getEffect()))).append(" ").append(i.getAmplifier());
        }
        return sb.append("]").toString();
    }
}
