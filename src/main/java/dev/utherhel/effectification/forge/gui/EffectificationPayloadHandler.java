package dev.utherhel.effectification.forge.gui;

//? if forge || (neoforge && <1.20.5) {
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
import dev.utherhel.effectification.network.SyncMappingsPayload;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
//? if forge {
/^import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
^///?} else {
// NeoForge 20.4: Forge's SimpleChannel API over NeoForge payloads (forge.network)
import dev.utherhel.effectification.forge.network.NetworkDirection;
import dev.utherhel.effectification.forge.network.NetworkEvent;
import dev.utherhel.effectification.forge.network.NetworkRegistry;
import dev.utherhel.effectification.forge.network.PacketDistributor;
import dev.utherhel.effectification.forge.network.SimpleChannel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLPaths;
//?}

public final class EffectificationPayloadHandler {

    // 2: mapping files travel compressed, and the server sends its mappings to the clients
    // 3: every message has a direction, and save/delete requests are answered with MappingFileResultPayload
    private static final String PROTOCOL_VERSION = "3";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
        .named(ResourceLocation.tryBuild(Effectification.MOD_ID, "main"))
        .clientAcceptedVersions(PROTOCOL_VERSION::equals)
        .serverAcceptedVersions(PROTOCOL_VERSION::equals)
        .networkProtocolVersion(() -> PROTOCOL_VERSION)
        .simpleChannel();

    // Client-side callbacks (set by EffectificationClientGuiSetup on client only)
    public static Runnable openGuiHandler = () -> {};
    public static Consumer<MappingFilesListPayload> filesListHandler = p -> {};
    public static BiConsumer<String, String> fileContentHandler = (n, c) -> {};
    public static Consumer<List<String>> effectsHandler = a -> {};
    // the answer to a save or delete request; the client setup delivers it to MappingsScreen.deliverFileResult
    public static Consumer<MappingFileResultPayload> fileResultHandler = p -> {};

    private static int nextId = 0;

    // The server the last data pack sync came from: a reload by the editor reaches its players
    private static volatile MinecraftServer syncServer;

    // OnDatapackSyncEvent: a player joined (player set) or the data packs were reloaded (player null)
    public static void onDatapackSync(MinecraftServer server, ServerPlayer joined) {
        syncServer = server;
        if (joined != null) {
            sendSync(joined, dev.utherhel.effectification.data.MappingSync.payload());
        }
    }

    // ServerStoppedEvent: forget the server, so a broadcast cannot reach a stopped one
    public static void onServerStopped() {
        syncServer = null;
    }

    private static void sendSync(ServerPlayer player, SyncMappingsPayload payload) {
        if (!payload.fitsInPacket()) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }

    public static void register() {
        registerMessage(OpenGuiPayload.class, OpenGuiPayload::encode, OpenGuiPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
                    openGuiHandler.run();
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(RequestMappingFilesPayload.class, RequestMappingFilesPayload::encode, RequestMappingFilesPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                    ServerPlayer player = ctx.get().getSender();
                    if (dev.utherhel.effectification.network.AdminGate.isAllowed(player)) {
                        MappingFilesListPayload response = buildFileList(player.getServer());
                        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), response);
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(MappingFilesListPayload.class, MappingFilesListPayload::encode, MappingFilesListPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
                    filesListHandler.accept(msg);
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(RequestMappingFileContentPayload.class, RequestMappingFileContentPayload::encode, RequestMappingFileContentPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                    ServerPlayer player = ctx.get().getSender();
                    if (dev.utherhel.effectification.network.AdminGate.isAllowed(player)) {
                        handleRequestFileContent(player, msg, player.getServer().getResourceManager());
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(MappingFileContentPayload.class, MappingFileContentPayload::encode, MappingFileContentPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
                    fileContentHandler.accept(msg.fileName(), msg.jsonContent());
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(SaveMappingFilePayload.class, SaveMappingFilePayload::encode, SaveMappingFilePayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null) {
                        // answered also when refused, so the editor can tell the player
                        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                            MappingFileService.save(player.getServer(), player, msg.fileName(), msg.jsonContent()));
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(DeleteMappingFilePayload.class, DeleteMappingFilePayload::encode, DeleteMappingFilePayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null) {
                        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                            MappingFileService.delete(player.getServer(), player, msg.fileName()));
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(RequestEffectsListPayload.class, RequestEffectsListPayload::encode, RequestEffectsListPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                    ServerPlayer player = ctx.get().getSender();
                    if (dev.utherhel.effectification.network.AdminGate.isAllowed(player)) {
                        List<String> effectIds = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.keySet()
                            .stream()
                            .map(ResourceLocation::toString)
                            .sorted()
                            .toList();
                        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new EffectsListPayload(effectIds));
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(EffectsListPayload.class, EffectsListPayload::encode, EffectsListPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
                    effectsHandler.accept(msg.effects());
                }
            });
            ctx.get().setPacketHandled(true);
        });

        // The server's mappings for client-side values and tooltips (dev.utherhel.effectification.data.MappingSync)
        registerMessage(SyncMappingsPayload.class, SyncMappingsPayload::encode, SyncMappingsPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
                    dev.utherhel.effectification.data.MappingSync.apply(msg);
                }
            });
            ctx.get().setPacketHandled(true);
        });
        registerMessage(MappingFileResultPayload.class, MappingFileResultPayload::encode, MappingFileResultPayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_CLIENT) {
                    fileResultHandler.accept(msg);
                }
            });
            ctx.get().setPacketHandled(true);
        });

        dev.utherhel.effectification.data.MappingSync.broadcaster = payload -> {
            MinecraftServer server = syncServer;
            if (server == null) return;
            server.execute(() -> {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    sendSync(player, payload);
                }
            });
        };
    }

    private static <T> void registerMessage(Class<T> clazz, BiConsumer<T, FriendlyByteBuf> encoder, java.util.function.Function<FriendlyByteBuf, T> decoder, BiConsumer<T, java.util.function.Supplier<NetworkEvent.Context>> consumer) {
        // With a direction the receiver drops a message sent the wrong way before decoding it
        CHANNEL.registerMessage(nextId++, clazz, encoder, decoder, consumer, Optional.of(directionOf(clazz)));
    }

    private static NetworkDirection directionOf(Class<?> clazz) {
        boolean toClient = clazz == OpenGuiPayload.class
            || clazz == MappingFilesListPayload.class
            || clazz == MappingFileContentPayload.class
            || clazz == EffectsListPayload.class
            || clazz == SyncMappingsPayload.class
            || clazz == MappingFileResultPayload.class;
        return toClient ? NetworkDirection.PLAY_TO_CLIENT : NetworkDirection.PLAY_TO_SERVER;
    }

    private static MappingFilesListPayload buildFileList(MinecraftServer server) {
        Map<String, MappingFileEntry> byId = new LinkedHashMap<>();

        if (server != null) {
            for (String id : MappingFileService.listWorldFileIds(server)) {
                byId.put(id, new MappingFileEntry(id, true));
            }
        }

        ResourceManager resourceManager = server == null ? null : server.getResourceManager();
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
        String id = MappingFileNames.toValidId(payload.fileName());
        if (id == null) {
            EffectificationLogger.warn("Rejected mapping file id: " + PayloadLimits.sanitize(payload.fileName()));
            return;
        }

        Path worldFilePath = MappingFileService.worldFilePath(player.getServer(), id);
        if (Files.isRegularFile(worldFilePath)) {
            try {
                String content = Files.readString(worldFilePath, StandardCharsets.UTF_8);
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MappingFileContentPayload(id, content));
                return;
            } catch (IOException e) {
                EffectificationLogger.warn("Failed to read " + id + ": " + e.getMessage());
            }
        }

        ResourceLocation resourceId = ResourceLocation.tryBuild(
            MappingFileNames.namespaceOf(id),
            MappingFileNames.MAPPINGS_DIR + "/" + MappingFileNames.fileNameOf(id)
        );
        Resource resource = resourceManager == null ? null : resourceManager.getResource(resourceId).orElse(null);
        if (resource != null) {
            try (Reader reader = new java.io.InputStreamReader(resource.open(), StandardCharsets.UTF_8)) {
                StringBuilder content = new StringBuilder();
                char[] buf = new char[4096];
                int n;
                while ((n = reader.read(buf)) > 0) {
                    content.append(buf, 0, n);
                }
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MappingFileContentPayload(id, content.toString()));
                return;
            } catch (IOException e) {
                EffectificationLogger.error("Failed to read mapping file " + id + ": " + e.getMessage());
            }
        }

        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MappingFileContentPayload(id, "{\n  \"mappings\": []\n}"));
    }


    private EffectificationPayloadHandler() {}
}
*///?}
