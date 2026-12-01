package dev.utherhel.effectification.neoforge;

//? if neoforge && >=1.20.5 {
/*import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.data.MappingLoader;
import dev.utherhel.effectification.data.MappingSync;
import dev.utherhel.effectification.neoforge.gui.EffectificationPayloadHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
//? if >=1.21.4 {
/^import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
^///?} else {
import net.neoforged.neoforge.event.AddReloadListenerEvent;
//?}

@Mod(Effectification.MOD_ID)
public final class EffectificationNeoForge {

    public EffectificationNeoForge(IEventBus modEventBus) {
        Effectification.init();

        NeoForge.EVENT_BUS.register(this);
        // the editor's packets and the packet that sends the server's mappings to the players
        modEventBus.register(EffectificationPayloadHandler.class);

        // after every reload of the mappings, every player gets the new ones
        MappingSync.broadcaster = payload -> {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) return;
            // too large for one packet: logged once, and the clients keep their mappings instead of being disconnected
            if (!payload.fitsInPacket()) return;
            server.execute(() -> {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    PacketDistributor.sendToPlayer(player, payload);
                }
            });
        };
    }

    /^^ The editor works with the current data; a player who joins gets the server's mappings. ^/
    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        ServerPlayer joined = event.getPlayer();
        if (joined != null) {
            var payload = MappingSync.payload();
            if (payload.fitsInPacket()) {
                PacketDistributor.sendToPlayer(joined, payload);
            }
        }
    }

    /^^ data/<namespace>/effectification/mappings/*.json, on server start and /reload. ^/
    //? if >=1.21.4 {
    /^@SubscribeEvent
    public void onAddReloadListener(AddServerReloadListenersEvent event) {
        event.addListener(
            ResourceLocation.fromNamespaceAndPath(Effectification.MOD_ID, "mappings"),
            (ResourceManagerReloadListener) MappingLoader::load
        );
    }
    ^///?} else {
    @SubscribeEvent
    public void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener((ResourceManagerReloadListener) MappingLoader::load);
    }
    //?}
}
*///?}
