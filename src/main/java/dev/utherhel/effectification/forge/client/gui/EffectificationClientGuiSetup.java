package dev.utherhel.effectification.forge.client.gui;

//? if forge || (neoforge && <1.20.5) {
/*import dev.utherhel.effectification.client.gui.MappingsScreen;
import dev.utherhel.effectification.network.DeleteMappingFilePayload;
import dev.utherhel.effectification.network.RequestEffectsListPayload;
import dev.utherhel.effectification.network.RequestMappingFileContentPayload;
import dev.utherhel.effectification.network.RequestMappingFilesPayload;
import dev.utherhel.effectification.network.SaveMappingFilePayload;
import dev.utherhel.effectification.forge.gui.EffectificationPayloadHandler;
//? if forge {
/^import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
^///?} else {
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
//?}

@OnlyIn(Dist.CLIENT)
public final class EffectificationClientGuiSetup {

    private EffectificationClientGuiSetup() {}

    public static void init() {
        MappingsScreen.setCallbacks(new MappingsScreen.Callbacks() {
            @Override
            public void requestFiles() {
                EffectificationPayloadHandler.CHANNEL.sendToServer(new RequestMappingFilesPayload());
            }

            @Override
            public void requestFileContent(String fileName) {
                EffectificationPayloadHandler.CHANNEL.sendToServer(new RequestMappingFileContentPayload(fileName));
            }

            @Override
            public void saveFile(String fileName, String jsonContent) {
                EffectificationPayloadHandler.CHANNEL.sendToServer(new SaveMappingFilePayload(fileName, jsonContent));
            }

            @Override
            public void deleteFile(String fileName) {
                EffectificationPayloadHandler.CHANNEL.sendToServer(new DeleteMappingFilePayload(fileName));
            }

            @Override
            public void requestEffectsList() {
                EffectificationPayloadHandler.CHANNEL.sendToServer(new RequestEffectsListPayload());
            }
        });

        EffectificationPayloadHandler.openGuiHandler = MappingsScreen::deliverOpen;
        EffectificationPayloadHandler.filesListHandler = p -> MappingsScreen.deliverFilesList(p.files());
        EffectificationPayloadHandler.fileContentHandler = (n, c) -> MappingsScreen.deliverFileContent(n, c);
        EffectificationPayloadHandler.effectsHandler = MappingsScreen::deliverEffects;
        EffectificationPayloadHandler.fileResultHandler = p -> MappingsScreen.deliverFileResult(p.fileId(), p.delete(), p.ok(), p.messageKey(), p.detail());

        // the server's mappings stop applying when the client leaves the server
        //? if forge {
        /^net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
            (net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) ->
        ^///?} else {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
            (net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) ->
        //?}
                {
                    dev.utherhel.effectification.data.MappingSync.clear();
                    MappingsScreen.clearClientState();
                });
    }
}
*///?}
