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
    private static final String PROTOCOL_VERSION = "2";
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

    private static void sendSync(ServerPlayer player, SyncMappingsPayload payload) {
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
                    if (dev.utherhel.effectification.network.AdminGate.isAllowed(player)) {
                        handleSaveFile(player.getServer(), msg);
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        });

        registerMessage(DeleteMappingFilePayload.class, DeleteMappingFilePayload::encode, DeleteMappingFilePayload::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> {
                if (ctx.get().getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                    ServerPlayer player = ctx.get().getSender();
                    if (dev.utherhel.effectification.network.AdminGate.isAllowed(player)) {
                        handleDeleteFile(player.getServer(), msg);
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
        CHANNEL.registerMessage(nextId++, clazz, encoder, decoder, consumer);
    }

    private static MappingFilesListPayload buildFileList(MinecraftServer server) {
        Map<String, MappingFileEntry> byId = new LinkedHashMap<>();

        if (server != null) {
            for (String id : listWorldFileIds(server)) {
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
        String id = MappingFileNames.toValidId(payload.fileName());
        if (id == null) {
            EffectificationLogger.warn("Rejected mapping file id: " + payload.fileName());
            return;
        }

        Path worldFilePath = getWorldFilePath(player.getServer(), id);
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

    private static void handleSaveFile(MinecraftServer server, SaveMappingFilePayload payload) {
        String id = MappingFileNames.toValidId(payload.fileName());
        if (id == null) {
            EffectificationLogger.warn("Rejected mapping file id: " + payload.fileName());
            return;
        }
        Path filePath = getWorldFilePath(server, id);

        try {
            JsonObject json = JsonParser.parseString(payload.jsonContent()).getAsJsonObject();
            Files.createDirectories(filePath.getParent());
            ensureWorldDatapackMeta(server);
            Files.writeString(filePath, new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            EffectificationLogger.info("Saved mapping file: " + id);
            MappingLoader.load(server.getResourceManager());
        } catch (Exception e) {
            EffectificationLogger.error("Failed to save mapping file " + id + ": " + e.getMessage());
        }
    }

    private static void handleDeleteFile(MinecraftServer server, DeleteMappingFilePayload payload) {
        String id = MappingFileNames.toValidId(payload.fileName());
        if (id == null) {
            EffectificationLogger.warn("Rejected mapping file id: " + payload.fileName());
            return;
        }
        Path filePath = getWorldFilePath(server, id);
        try {
            Files.deleteIfExists(filePath);
            EffectificationLogger.info("Deleted mapping file: " + id);
            MappingLoader.load(server.getResourceManager());
        } catch (IOException e) {
            EffectificationLogger.error("Failed to delete mapping file " + id + ": " + e.getMessage());
        }
    }

    private static Path getWorldDatapackRoot(MinecraftServer server) {
        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("datapacks/effectification_gui");
    }

    private static Path getWorldFilePath(MinecraftServer server, String id) {
        return getWorldDatapackRoot(server)
            .resolve("data")
            .resolve(MappingFileNames.namespaceOf(id))
            .resolve(MappingFileNames.MAPPINGS_DIR)
            .resolve(MappingFileNames.fileNameOf(id));
    }

    private static List<String> listWorldFileIds(MinecraftServer server) {
        Path dataDir = getWorldDatapackRoot(server).resolve("data");
        if (!Files.isDirectory(dataDir)) return List.of();

        List<String> ids = new ArrayList<>();
        try (var namespaces = Files.list(dataDir)) {
            for (Path nsDir : namespaces.toList()) {
                if (!Files.isDirectory(nsDir)) continue;
                String namespace = nsDir.getFileName().toString();
                Path mappingsDir = nsDir.resolve(MappingFileNames.MAPPINGS_DIR);
                if (!Files.isDirectory(mappingsDir)) continue;

                try (var stream = Files.list(mappingsDir)) {
                    stream.filter(Files::isRegularFile)
                        .map(p -> p.getFileName().toString())
                        .filter(MappingFileNames::isValidFileName)
                        .forEach(name -> ids.add(MappingFileNames.id(namespace, name)));
                }
            }
        } catch (IOException e) {
            EffectificationLogger.warn("Failed to list world datapack mappings: " + e.getMessage());
        }
        return ids;
    }

    private static void ensureWorldDatapackMeta(MinecraftServer server) throws IOException {
        Path meta = getWorldDatapackRoot(server).resolve("pack.mcmeta");
        if (Files.exists(meta)) return;

        Files.createDirectories(meta.getParent());
        JsonObject pack = new JsonObject();
        pack.addProperty("description", "Effectification GUI mappings");
        pack.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA));
        JsonObject root = new JsonObject();
        root.add("pack", pack);
        Files.writeString(meta, new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
    }

    private EffectificationPayloadHandler() {}
}
*///?}
