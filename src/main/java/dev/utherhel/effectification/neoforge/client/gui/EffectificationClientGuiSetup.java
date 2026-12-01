package dev.utherhel.effectification.neoforge.client.gui;

//? if neoforge && >=1.20.5 {
/*import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.client.gui.MappingsScreen;
import dev.utherhel.effectification.network.*;
import dev.utherhel.effectification.neoforge.gui.EffectificationPayloadHandler;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//? if >=1.21.6 {
/^import net.neoforged.neoforge.client.network.ClientPacketDistributor;
^///?} else {
import net.neoforged.neoforge.network.PacketDistributor;
//?}

/^*
 * Client-side setup that wires network payload callbacks to open the common {@link MappingsScreen}.
 ^/
// NeoForge 20.6 puts subscribers on the game bus unless told otherwise; FMLClientSetupEvent is a mod bus event
//? if >=1.21 {
@EventBusSubscriber(modid = Effectification.MOD_ID, value = Dist.CLIENT)
//?} else {
/^@EventBusSubscriber(modid = Effectification.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
^///?}
public final class EffectificationClientGuiSetup {

    private EffectificationClientGuiSetup() {}

    private static void sendToServer(CustomPacketPayload payload) {
        //? if >=1.21.6 {
        /^ClientPacketDistributor.sendToServer(payload);
        ^///?} else {
        PacketDistributor.sendToServer(payload);
        //?}
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event) {
        // the server's mappings stop applying when the client leaves the server
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
            (net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) ->
            {
                dev.utherhel.effectification.data.MappingSync.clear();
                MappingsScreen.clearClientState();
            }
        );
        event.enqueueWork(() -> {
            // ── Set screen callbacks ────────────────────────────────────
            MappingsScreen.setCallbacks(new MappingsScreen.Callbacks() {
                @Override
                public void requestFiles() {
                    sendToServer(
                        new RequestMappingFilesPayload()
                    );
                }

                @Override
                public void requestFileContent(String fileName) {
                    sendToServer(
                        new RequestMappingFileContentPayload(fileName)
                    );
                }

                @Override
                public void saveFile(String fileName, String jsonContent) {
                    sendToServer(
                        new SaveMappingFilePayload(fileName, jsonContent)
                    );
                }

                @Override
                public void deleteFile(String fileName) {
                    sendToServer(
                        new DeleteMappingFilePayload(fileName)
                    );
                }

                @Override
                public void requestEffectsList() {
                    sendToServer(
                        new RequestEffectsListPayload()
                    );
                }
            });

            // ── OpenGuiPayload → open the mappings screen ──────────────
            EffectificationPayloadHandler.onOpenGui = payload -> {
                MappingsScreen.deliverOpen();
            };

            // ── MappingFilesListPayload → deliver to screen ────────────
            EffectificationPayloadHandler.onMappingFilesList = payload -> {
                MappingsScreen.deliverFilesList(payload.files());
            };

            // ── MappingFileContentPayload → deliver to screen ──────────
            EffectificationPayloadHandler.onMappingFileContent = payload -> {
                MappingsScreen.deliverFileContent(
                    payload.fileName(),
                    payload.jsonContent()
                );
            };

            // ── EffectsListPayload → cache for the search popup ─────
            EffectificationPayloadHandler.onEffectsList = payload -> {
                MappingsScreen.deliverEffects(payload.effects());
            };

            // ── MappingFileResultPayload → the answer to a save or delete ──
            EffectificationPayloadHandler.onMappingFileResult = payload -> MappingsScreen.deliverFileResult(
                payload.fileId(), payload.delete(), payload.ok(), payload.messageKey(), payload.detail());
        });
    }
}
*///?}
