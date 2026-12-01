package dev.utherhel.effectification.neoforge.gui;

//? if neoforge && >=1.20.5 {
/*import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.data.MappingLoader;
import dev.utherhel.effectification.gui.MappingFileNames;
import dev.utherhel.effectification.network.*;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/^*
 * Server-side handler for Effectification GUI network payloads.
 * <p>
 * Registers all custom payloads in {@link RegisterPayloadHandlersEvent} and
 * handles client-to-server requests for mapping file operations.
 * <p>
 * Client-bound payloads delegate to static callbacks set by
 * {@link dev.utherhel.effectification.neoforge.client.gui.EffectificationClientGuiSetup}.
 ^/
public final class EffectificationPayloadHandler {

    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .create();
    private static final String MAPPINGS_DIR = "effectification/mappings";
    private static final String GUI_DATAPACK_NAME = "effectification_gui";

    // Client-bound payload callbacks — set by EffectificationClientGuiSetup (client only)
    public static volatile Consumer<OpenGuiPayload> onOpenGui;
    public static volatile Consumer<MappingFilesListPayload> onMappingFilesList;
    public static volatile Consumer<MappingFileContentPayload> onMappingFileContent;
    public static volatile Consumer<EffectsListPayload> onEffectsList;
    // The answer to a save or delete request; the client setup delivers it to MappingsScreen.deliverFileResult
    public static volatile Consumer<MappingFileResultPayload> onMappingFileResult;

    private EffectificationPayloadHandler() {}

    /^*
     * Registers all custom payloads.
     * Called on both logical sides during mod construction.
     ^/
    @SubscribeEvent
    public static void register(final RegisterPayloadHandlersEvent event) {
        // 2: mapping files travel compressed, and the server sends its mappings to the clients
        // 3: save/delete requests are answered with MappingFileResultPayload
        final var registrar = event.registrar(Effectification.MOD_ID).versioned("3");

        // ── Server → Client ────────────────────────────────────────────
        // The no-op / callback approach: the actual client logic is wired
        // via the static Consumer fields above, set by the client setup.

        registrar.playToClient(
            OpenGuiPayload.ID,
            OpenGuiPayload.CODEC,
            (payload, context) -> {
                if (onOpenGui != null) {
                    context.enqueueWork(() -> onOpenGui.accept(payload));
                }
            }
        );

        registrar.playToClient(
            MappingFilesListPayload.ID,
            MappingFilesListPayload.CODEC,
            (payload, context) -> {
                if (onMappingFilesList != null) {
                    context.enqueueWork(() ->
                        onMappingFilesList.accept(payload)
                    );
                }
            }
        );

        registrar.playToClient(
            MappingFileContentPayload.ID,
            MappingFileContentPayload.CODEC,
            (payload, context) -> {
                if (onMappingFileContent != null) {
                    context.enqueueWork(() ->
                        onMappingFileContent.accept(payload)
                    );
                }
            }
        );

        registrar.playToClient(
            EffectsListPayload.ID,
            EffectsListPayload.CODEC,
            (payload, context) -> {
                if (onEffectsList != null) {
                    context.enqueueWork(() -> onEffectsList.accept(payload));
                }
            }
        );

        // The server's mappings for client-side values and tooltips (dev.utherhel.effectification.data.MappingSync)
        registrar.playToClient(
            SyncMappingsPayload.ID,
            SyncMappingsPayload.CODEC,
            (payload, context) -> context.enqueueWork(() ->
                dev.utherhel.effectification.data.MappingSync.apply(payload)
            )
        );

        registrar.playToClient(
            MappingFileResultPayload.ID,
            MappingFileResultPayload.CODEC,
            (payload, context) -> {
                if (onMappingFileResult != null) {
                    context.enqueueWork(() -> onMappingFileResult.accept(payload));
                }
            }
        );

        registrar.playToServer(
            RequestEffectsListPayload.ID,
            RequestEffectsListPayload.CODEC,
            EffectificationPayloadHandler::handleRequestEffectsList
        );

        // ── Client → Server ────────────────────────────────────────────

        registrar.playToServer(
            RequestMappingFilesPayload.ID,
            RequestMappingFilesPayload.CODEC,
            EffectificationPayloadHandler::handleRequestMappingFiles
        );

        registrar.playToServer(
            RequestMappingFileContentPayload.ID,
            RequestMappingFileContentPayload.CODEC,
            EffectificationPayloadHandler::handleRequestMappingFileContent
        );

        registrar.playToServer(
            SaveMappingFilePayload.ID,
            SaveMappingFilePayload.CODEC,
            EffectificationPayloadHandler::handleSaveMappingFile
        );

        registrar.playToServer(
            DeleteMappingFilePayload.ID,
            DeleteMappingFilePayload.CODEC,
            EffectificationPayloadHandler::handleDeleteMappingFile
        );
    }

    private static void handleRequestMappingFiles(
        final RequestMappingFilesPayload payload,
        final IPayloadContext context
    ) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer gateSender)
                    || !dev.utherhel.effectification.network.AdminGate.isAllowed(gateSender)) {
                return;
            }
            MinecraftServer server = context.player().level().getServer();
            if (server == null) return;

            ResourceManager rm = server.getResourceManager();
            if (rm == null) return;

            // Keyed by mapping file id ("namespace/name.json") so a file saved
            // into the world shadows the built-in one instead of showing twice.
            Map<String, MappingFileEntry> byId = new LinkedHashMap<>();

            // World datapack — editable, and wins over built-in resources.
            for (String id : MappingFileService.listWorldFileIds(server)) {
                byId.put(id, new MappingFileEntry(id, true));
            }

            // Built-in datapack resources — read-only, can be overridden.
            Map<ResourceLocation, Resource> resources = rm.listResources(
                MAPPINGS_DIR,
                id -> id.getPath().endsWith(".json")
            );
            for (ResourceLocation resourceId : resources.keySet()) {
                // resourceId = "namespace:effectification/mappings/name.json"
                String id = MappingFileNames.id(
                    resourceId.getNamespace(),
                    resourceId
                        .getPath()
                        .substring(MAPPINGS_DIR.length() + 1)
                );
                byId.putIfAbsent(id, new MappingFileEntry(id, false));
            }

            List<MappingFileEntry> files = new ArrayList<>(byId.values());
            files.sort((a, b) -> a.fileName().compareTo(b.fileName()));

            // Reply with the file list
            context.reply(new MappingFilesListPayload(files));
        });
    }

    // ── Request: list all effects ─────────────────────────────────────

    private static void handleRequestEffectsList(
        final RequestEffectsListPayload payload,
        final IPayloadContext context
    ) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer gateSender)
                    || !dev.utherhel.effectification.network.AdminGate.isAllowed(gateSender)) {
                return;
            }
            List<String> effectIds =
                net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.keySet()
                    .stream()
                    .map(net.minecraft.resources.ResourceLocation::toString)
                    .sorted()
                    .toList();
            context.reply(new EffectsListPayload(effectIds));
        });
    }

    // ── Request: read a specific mapping file ───────────────────────────

    private static void handleRequestMappingFileContent(
        final RequestMappingFileContentPayload payload,
        final IPayloadContext context
    ) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer gateSender)
                    || !dev.utherhel.effectification.network.AdminGate.isAllowed(gateSender)) {
                return;
            }
            String id = MappingFileService.validId(payload.fileName());
            if (id == null) {
                MappingFileService.logRefusedName("open", gateSender, payload.fileName());
                return;
            }
            context.reply(new MappingFileContentPayload(id,
                MappingFileService.readForEditor(context.player().level().getServer(), id)));
        });
    }

    // ── Request: save a mapping file ────────────────────────────────────

    private static void handleSaveMappingFile(
        final SaveMappingFilePayload payload,
        final IPayloadContext context
    ) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            // answered also when refused, so the editor can tell the player
            context.reply(MappingFileService.save(
                player.level().getServer(), player, payload.fileName(), payload.jsonContent()));
        });
    }

    // ── Request: delete a mapping file ──────────────────────────────────

    private static void handleDeleteMappingFile(
        final DeleteMappingFilePayload payload,
        final IPayloadContext context
    ) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            context.reply(MappingFileService.delete(player.level().getServer(), player, payload.fileName()));
        });
    }
}
*///?}
