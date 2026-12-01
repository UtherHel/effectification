package dev.utherhel.effectification.forge;

//? if forge || (neoforge && <1.20.5) {
/*import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.data.MappingLoader;
import dev.utherhel.effectification.forge.gui.EffectificationPayloadHandler;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
//? if forge {
/^import dev.utherhel.effectification.EffectUnifier;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.config.EffectificationConfig;
import java.lang.reflect.Field;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.RegistryManager;
^///?} else {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
//?}

/^^ Forge 1.20.1 and NeoForge 20.4, which share Forge's networking API (NeoForge through forge/network). ^/
@Mod(Effectification.MOD_ID)
public final class EffectificationForge {
    //? if forge {
    /^public EffectificationForge() {
    ^///?} else {
    public EffectificationForge(IEventBus modBus) {
    //?}
        Effectification.init();

        // data/<namespace>/effectification/mappings/*.json, on server start and /reload
        //? if forge {
        /^MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) ->
        ^///?} else {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) ->
        //?}
            event.addListener((ResourceManagerReloadListener) MappingLoader::load));

        // the server's mappings to a player who joins (a reload reaches everyone through MappingSync.broadcaster)
        //? if forge {
        /^MinecraftForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) ->
        ^///?} else {
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) ->
        //?}
            EffectificationPayloadHandler.onDatapackSync(event.getPlayerList().getServer(), event.getPlayer()));
        //? if forge {
        /^MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) ->
        ^///?} else {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) ->
        //?}
            EffectificationPayloadHandler.onServerStopped());

        EffectificationPayloadHandler.register();
        //? if forge {
        /^// Forge's registry wrapper replaces MappedRegistry.freeze, so RegistryMixin never sees the effect registry
        // here: the static aliases and the mapping check run once every mod has registered its effects
        FMLJavaModLoadingContext.get().getModEventBus().addListener(EffectificationForge::onCommonSetup);
        ^///?} else {
        // NeoForge 20.4 registers payloads in an event on the mod bus
        modBus.addListener(EffectificationPayloadHandler.CHANNEL::register);
        //?}
    }

    //? if forge {
    /^private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            injectStaticAliases();
            Effectification.onEffectRegistryReady();
        });
    }

    // Gives the id of every static source that no mod registers to its target, in Forge's own registry: saved effects
    // with that id load as the target. Registered sources keep their id and are converted at runtime.
    private static void injectStaticAliases() {
        EffectUnifier unifier = Effectification.getEffectUnifier();
        ForgeRegistry<MobEffect> registry = RegistryManager.ACTIVE.getRegistry(ForgeRegistries.Keys.MOB_EFFECTS);
        if (unifier == null || registry == null) {
            return;
        }
        int injected = 0;
        for (EffectMappingEntry mapping : unifier.getStaticMappings().values()) {
            String id = mapping.getMainPattern();
            if (mapping.isOnlyVisualChange() || id.contains("*")) {
                continue;
            }
            ResourceLocation source = ResourceLocation.tryParse(id);
            MobEffect target = mapping.getResolvedTargetEffect();
            ResourceLocation targetId = target == null ? null : registry.getKey(target);
            if (source == null || targetId == null) {
                continue; // a missing target is reported by MappingCheck
            }
            if (registry.containsKey(source)) {
                // a registered effect keeps its id; it is converted at runtime, like a dynamic mapping
                EffectificationLogger.info("Static mapping " + mapping.getOrigin() + ": " + id + " is installed, so it"
                    + " keeps its Effect ID and is converted when it is applied");
                continue;
            }
            // the registries are locked once registration is over; aliases can only be added while unlocked
            boolean locked = registry.isLocked();
            try {
                if (locked) registry.unfreeze();
                registry.addAlias(source, targetId);
                aliasHolder(mapping, source, targetId);
                injected++;
            } catch (RuntimeException e) {
                EffectificationLogger.warn("Static mapping " + mapping.getOrigin() + ": " + id + " could not be"
                    + " redirected to " + mapping.getTargetEffect() + ": " + (e.getMessage() == null
                    ? "Forge's effect registry refused it" : EffectificationConfig.reason(e)));
            } finally {
                if (locked) registry.freeze();
            }
        }
        if (injected > 0) {
            EffectificationLogger.info("Static mappings: " + injected + " IDs of removed effects now point to their"
                + " targets");
        }
    }

    // Commands (/effect give) look ids up in the holders of Forge's registry wrapper (getHolder(ResourceKey)), which do
    // not follow the registry's aliases: the source id is given the target's holder there too
    @SuppressWarnings("unchecked")
    private static void aliasHolder(EffectMappingEntry mapping, ResourceLocation source, ResourceLocation target) {
        Registry<MobEffect> wrapper = BuiltInRegistries.MOB_EFFECT;
        Holder.Reference<MobEffect> holder = wrapper.getHolder(ResourceKey.create(Registries.MOB_EFFECT, target)).orElse(null);
        if (holder == null) {
            return;
        }
        try {
            for (Class<?> type = wrapper.getClass(); type != null; type = type.getSuperclass()) {
                try {
                    Field field = type.getDeclaredField("holdersByName");
                    field.setAccessible(true);
                    ((Map<ResourceLocation, Holder.Reference<MobEffect>>) field.get(wrapper)).putIfAbsent(source, holder);
                    return;
                } catch (NoSuchFieldException ignored) {
                    // the field is on NamespacedWrapper, maybe a superclass of the registry's class
                }
            }
            EffectificationLogger.warn("Static mapping " + mapping.getOrigin() + ": commands such as /effect will not"
                + " find " + source + " (saved effects still load as " + target + "); please report this");
        } catch (ReflectiveOperationException | RuntimeException e) {
            EffectificationLogger.warn("Static mapping " + mapping.getOrigin() + ": commands such as /effect will not"
                + " find " + source + " (saved effects still load as " + target + "); please report this");
        }
    }
    ^///?}
}
*///?}
