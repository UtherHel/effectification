package dev.utherhel.effectification.fabric.gui;

//? if fabric && >=1.20.5 {
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.data.MappingLoader;
import dev.utherhel.effectification.gui.MappingFileNames;
import dev.utherhel.effectification.network.EffectsListPayload;
import dev.utherhel.effectification.network.DeleteMappingFilePayload;
import dev.utherhel.effectification.network.MappingFileContentPayload;
import dev.utherhel.effectification.network.MappingFileEntry;
import dev.utherhel.effectification.network.MappingFilesListPayload;
import dev.utherhel.effectification.network.MappingFileResultPayload;
import dev.utherhel.effectification.network.MappingFileService;
import dev.utherhel.effectification.network.PayloadLimits;
import dev.utherhel.effectification.network.OpenGuiPayload;
import dev.utherhel.effectification.network.RequestEffectsListPayload;
import dev.utherhel.effectification.network.RequestMappingFileContentPayload;
import dev.utherhel.effectification.network.RequestMappingFilesPayload;
import dev.utherhel.effectification.network.SaveMappingFilePayload;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import dev.utherhel.effectification.data.MappingSync;
import dev.utherhel.effectification.network.SyncMappingsPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class EffectificationFabricPayloadHandler {

    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .create();

    private static PayloadTypeRegistry<RegistryFriendlyByteBuf> s2c() {
        //? if >=26.1 {
        /*return PayloadTypeRegistry.clientboundPlay();
        *///?} else {
        return PayloadTypeRegistry.playS2C();
        //?}
    }

    private static PayloadTypeRegistry<RegistryFriendlyByteBuf> c2s() {
        //? if >=26.1 {
        /*return PayloadTypeRegistry.serverboundPlay();
        *///?} else {
        return PayloadTypeRegistry.playC2S();
        //?}
    }

    public static void register() {
        // Register all payload types
        s2c().register(
            OpenGuiPayload.ID,
            OpenGuiPayload.CODEC
        );
        c2s().register(
            RequestMappingFilesPayload.ID,
            RequestMappingFilesPayload.CODEC
        );
        s2c().register(
            MappingFilesListPayload.ID,
            MappingFilesListPayload.CODEC
        );
        c2s().register(
            RequestMappingFileContentPayload.ID,
            RequestMappingFileContentPayload.CODEC
        );
        s2c().register(
            MappingFileContentPayload.ID,
            MappingFileContentPayload.CODEC
        );
        c2s().register(
            SaveMappingFilePayload.ID,
            SaveMappingFilePayload.CODEC
        );
        c2s().register(
            DeleteMappingFilePayload.ID,
            DeleteMappingFilePayload.CODEC
        );
        s2c().register(
            EffectsListPayload.ID,
            EffectsListPayload.CODEC
        );
        c2s().register(
            RequestEffectsListPayload.ID,
            RequestEffectsListPayload.CODEC
        );

        s2c().register(
            SyncMappingsPayload.ID,
            SyncMappingsPayload.CODEC
        );
        s2c().register(
            MappingFileResultPayload.ID,
            MappingFileResultPayload.CODEC
        );

        // The server's mappings go to every player who joins, and to all of them after every reload
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            currentServer = server;
            sendSync(handler.player, MappingSync.payload());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> currentServer = null);
        MappingSync.broadcaster = payload -> {
            MinecraftServer server = currentServer;
            if (server == null) return;
            server.execute(() -> {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    sendSync(player, payload);
                }
            });
        };

        // Register receivers
        ServerPlayNetworking.registerGlobalReceiver(
            RequestMappingFilesPayload.ID,
            (payload, context) -> {
                context.server().execute(() -> {
                    if (!dev.utherhel.effectification.network.AdminGate.isAllowed(context.player())) {
                        return;
                    }
                    ServerPlayer player = context.player();
                    MappingFilesListPayload response = buildFileList(
                        context.server(),
                        context.server().getResourceManager()
                    );
                    ServerPlayNetworking.send(player, response);
                });
            }
        );

        ServerPlayNetworking.registerGlobalReceiver(
            RequestMappingFileContentPayload.ID,
            (payload, context) -> {
                context.server().execute(() -> {
                    if (!dev.utherhel.effectification.network.AdminGate.isAllowed(context.player())) {
                        return;
                    }
                    ServerPlayer player = context.player();
                    handleRequestFileContent(
                        player,
                        payload,
                        context.server().getResourceManager()
                    );
                });
            }
        );

        ServerPlayNetworking.registerGlobalReceiver(
            SaveMappingFilePayload.ID,
            (payload, context) -> {
                context.server().execute(() -> {
                    // answered also when refused, so the editor can tell the player
                    ServerPlayNetworking.send(context.player(), MappingFileService.save(
                        context.server(), context.player(), payload.fileName(), payload.jsonContent()));
                });
            }
        );

        ServerPlayNetworking.registerGlobalReceiver(
            DeleteMappingFilePayload.ID,
            (payload, context) -> {
                context.server().execute(() -> {
                    ServerPlayNetworking.send(context.player(), MappingFileService.delete(
                        context.server(), context.player(), payload.fileName()));
                });
            }
        );

        ServerPlayNetworking.registerGlobalReceiver(
            RequestEffectsListPayload.ID,
            (payload, context) -> {
                context.server().execute(() -> {
                    if (!dev.utherhel.effectification.network.AdminGate.isAllowed(context.player())) {
                        return;
                    }
                    ServerPlayer player = context.player();
                    List<String> effectIds =
                        net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.keySet()
                            .stream()
                            .map(net.minecraft.resources.ResourceLocation::toString)
                            .sorted()
                            .toList();
                    ServerPlayNetworking.send(
                        player,
                        new EffectsListPayload(effectIds)
                    );
                });
            }
        );
    }

    private static volatile MinecraftServer currentServer;

    private static void sendSync(ServerPlayer player, SyncMappingsPayload payload) {
        if (ServerPlayNetworking.canSend(player, SyncMappingsPayload.ID) && payload.fitsInPacket()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static MappingFilesListPayload buildFileList(
        MinecraftServer server,
        ResourceManager resourceManager
    ) {
        // Keyed by mapping file id ("namespace/name.json") so a file saved into
        // the world shadows the built-in one instead of showing twice.
        Map<String, MappingFileEntry> byId = new LinkedHashMap<>();

        // World datapack — editable, and wins over built-in resources.
        if (server != null) {
            for (String id : MappingFileService.listWorldFileIds(server)) {
                byId.put(id, new MappingFileEntry(id, true));
            }
        }

        // Built-in datapack resources — read-only, can be overridden.
        if (resourceManager != null) {
            Map<ResourceLocation, Resource> resources = resourceManager.listResources(
                MappingFileNames.MAPPINGS_DIR,
                id -> id.getPath().endsWith(".json")
            );
            for (ResourceLocation resourceId : resources.keySet()) {
                String id = MappingFileNames.id(
                    resourceId.getNamespace(),
                    resourceId
                        .getPath()
                        .substring(MappingFileNames.MAPPINGS_DIR.length() + 1)
                );
                byId.putIfAbsent(id, new MappingFileEntry(id, false));
            }
        }

        List<MappingFileEntry> files = new ArrayList<>(byId.values());
        files.sort((a, b) -> a.fileName().compareTo(b.fileName()));

        return new MappingFilesListPayload(files);
    }

    private static void handleRequestFileContent(
        ServerPlayer player,
        RequestMappingFileContentPayload payload,
        ResourceManager resourceManager
    ) {
        String id = MappingFileService.validId(payload.fileName());
        if (id == null) {
            MappingFileService.logRefusedName("open", player, payload.fileName());
            return;
        }
        ServerPlayNetworking.send(
            player,
            new MappingFileContentPayload(id, MappingFileService.readForEditor(player.level().getServer(), id))
        );
    }


    private EffectificationFabricPayloadHandler() {}
}
//?}
//? if fabric && <1.20.5 {
/*import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.data.MappingLoader;
import dev.utherhel.effectification.gui.MappingFileNames;
import dev.utherhel.effectification.network.EffectsListPayload;
import dev.utherhel.effectification.network.DeleteMappingFilePayload;
import dev.utherhel.effectification.network.MappingFileContentPayload;
import dev.utherhel.effectification.network.MappingFileEntry;
import dev.utherhel.effectification.network.MappingFilesListPayload;
import dev.utherhel.effectification.network.MappingFileResultPayload;
import dev.utherhel.effectification.network.MappingFileService;
import dev.utherhel.effectification.network.PayloadLimits;
import dev.utherhel.effectification.network.OpenGuiPayload;
import dev.utherhel.effectification.network.RequestEffectsListPayload;
import dev.utherhel.effectification.network.RequestMappingFileContentPayload;
import dev.utherhel.effectification.network.RequestMappingFilesPayload;
import dev.utherhel.effectification.network.SaveMappingFilePayload;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import dev.utherhel.effectification.data.MappingSync;
import dev.utherhel.effectification.network.SyncMappingsPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.S2CPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class EffectificationFabricPayloadHandler {

    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .create();

    public static void register() {
        registerSync();
        ServerPlayNetworking.registerGlobalReceiver(RequestMappingFilesPayload.ID, (server, player, handler, buf, responseSender) -> {
            server.execute(() -> {
                if (!dev.utherhel.effectification.network.AdminGate.isAllowed(player)) {
                    return;
                }
                MappingFilesListPayload response = buildFileList(server);
                sendToPlayer(player, response);
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(RequestMappingFileContentPayload.ID, (server, player, handler, buf, responseSender) -> {
            RequestMappingFileContentPayload payload = RequestMappingFileContentPayload.decode(buf);
            server.execute(() -> {
                if (!dev.utherhel.effectification.network.AdminGate.isAllowed(player)) {
                    return;
                }
                handleRequestFileContent(player, payload, server.getResourceManager());
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(SaveMappingFilePayload.ID, (server, player, handler, buf, responseSender) -> {
            SaveMappingFilePayload payload = SaveMappingFilePayload.decode(buf);
            server.execute(() -> {
                sendToPlayer(player, MappingFileService.save(server, player, payload.fileName(), payload.jsonContent()));
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(DeleteMappingFilePayload.ID, (server, player, handler, buf, responseSender) -> {
            DeleteMappingFilePayload payload = DeleteMappingFilePayload.decode(buf);
            server.execute(() -> {
                sendToPlayer(player, MappingFileService.delete(server, player, payload.fileName()));
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(RequestEffectsListPayload.ID, (server, player, handler, buf, responseSender) -> {
            server.execute(() -> {
                if (!dev.utherhel.effectification.network.AdminGate.isAllowed(player)) {
                    return;
                }
                List<String> effectIds = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.keySet()
                    .stream()
                    .map(ResourceLocation::toString)
                    .sorted()
                    .toList();
                sendToPlayer(player, new EffectsListPayload(effectIds));
            });
        });
    }

    private static volatile MinecraftServer currentServer;

    // The server's mappings to a player once the client registers the channel, and to all after a reload
    private static void registerSync() {
        // Channels the client announced during login are known when it joins; later ones arrive through REGISTER
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            currentServer = server;
            sendSync(handler.player, MappingSync.payload());
        });
        S2CPlayChannelEvents.REGISTER.register((handler, sender, server, channels) -> {
            // The login-time channels fire REGISTER while the connection is still being set up, before the player is
            // in the list and before canSend works (it throws then); JOIN sends to those players
            if (channels.contains(SyncMappingsPayload.ID) && server.getPlayerList().getPlayers().contains(handler.player)) {
                currentServer = server;
                sendSync(handler.player, MappingSync.payload());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> currentServer = null);
        MappingSync.broadcaster = payload -> {
            MinecraftServer server = currentServer;
            if (server == null) return;
            server.execute(() -> {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    sendSync(player, payload);
                }
            });
        };
    }

    private static void sendSync(ServerPlayer player, SyncMappingsPayload payload) {
        if (ServerPlayNetworking.canSend(player, SyncMappingsPayload.ID) && payload.fitsInPacket()) {
            FriendlyByteBuf buf = PacketByteBufs.create();
            payload.encode(buf);
            ServerPlayNetworking.send(player, SyncMappingsPayload.ID, buf);
        }
    }

    private static void sendToPlayer(ServerPlayer player, Object payload) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        ResourceLocation id;
        if (payload instanceof MappingFilesListPayload p) {
            id = MappingFilesListPayload.ID;
            p.encode(buf);
        } else if (payload instanceof MappingFileContentPayload p) {
            id = MappingFileContentPayload.ID;
            p.encode(buf);
        } else if (payload instanceof EffectsListPayload p) {
            id = EffectsListPayload.ID;
            p.encode(buf);
        } else if (payload instanceof MappingFileResultPayload p) {
            id = MappingFileResultPayload.ID;
            p.encode(buf);
        } else if (payload instanceof OpenGuiPayload p) {
            id = OpenGuiPayload.ID;
            p.encode(buf);
        } else {
            EffectificationLogger.warn("Unknown payload type: " + payload.getClass().getName());
            return;
        }
        ServerPlayNetworking.send(player, id, buf);
    }

    private static MappingFilesListPayload buildFileList(MinecraftServer server) {
        Map<String, MappingFileEntry> byId = new LinkedHashMap<>();

        if (server != null) {
            for (String id : MappingFileService.listWorldFileIds(server)) {
                byId.put(id, new MappingFileEntry(id, true));
            }
        }

        ResourceManager resourceManager = server.getResourceManager();
        if (resourceManager != null) {
            Map<ResourceLocation, Resource> resources = resourceManager.listResources(
                MappingFileNames.MAPPINGS_DIR,
                path -> path.getPath().endsWith(".json")
            );
            for (ResourceLocation resourceId : resources.keySet()) {
                String id = MappingFileNames.id(
                    resourceId.getNamespace(),
                    resourceId.getPath().substring(MappingFileNames.MAPPINGS_DIR.length() + 1)
                );
                byId.putIfAbsent(id, new MappingFileEntry(id, false));
            }
        }

        List<MappingFileEntry> files = new ArrayList<>(byId.values());
        files.sort((a, b) -> a.fileName().compareTo(b.fileName()));

        return new MappingFilesListPayload(files);
    }

    private static void handleRequestFileContent(ServerPlayer player, RequestMappingFileContentPayload payload, ResourceManager resourceManager) {
        String id = MappingFileService.validId(payload.fileName());
        if (id == null) {
            MappingFileService.logRefusedName("open", player, payload.fileName());
            return;
        }
        sendToPlayer(player, new MappingFileContentPayload(id, MappingFileService.readForEditor(player.getServer(), id)));
    }


    private EffectificationFabricPayloadHandler() {}
}
*///?}
