package dev.utherhel.effectification.fabric.client.gui;

//? if fabric && >=1.20.5 {
import dev.kikugie.fletching_table.fabric.Entrypoint;
import dev.utherhel.effectification.client.gui.MappingsScreen;
import dev.utherhel.effectification.network.*;
import dev.utherhel.effectification.data.MappingSync;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

@Entrypoint(Entrypoint.CLIENT)
public final class EffectificationFabricClientGuiSetup
    implements ClientModInitializer
{

    @Override
    public void onInitializeClient() {
        // Set the callbacks for the common MappingsScreen
        MappingsScreen.setCallbacks(new MappingsScreen.Callbacks() {
            @Override
            public void requestFiles() {
                ClientPlayNetworking.send(new RequestMappingFilesPayload());
            }

            @Override
            public void requestFileContent(String fileName) {
                ClientPlayNetworking.send(
                    new RequestMappingFileContentPayload(fileName)
                );
            }

            @Override
            public void saveFile(String fileName, String jsonContent) {
                ClientPlayNetworking.send(
                    new SaveMappingFilePayload(fileName, jsonContent)
                );
            }

            @Override
            public void deleteFile(String fileName) {
                ClientPlayNetworking.send(
                    new DeleteMappingFilePayload(fileName)
                );
            }

            @Override
            public void requestEffectsList() {
                ClientPlayNetworking.send(new RequestEffectsListPayload());
            }
        });

        // When server tells us to open the GUI
        ClientPlayNetworking.registerGlobalReceiver(
            OpenGuiPayload.ID,
            (payload, context) -> {
                context.client().execute(MappingsScreen::deliverOpen);
            }
        );

        // When the server sends the file list
        ClientPlayNetworking.registerGlobalReceiver(
            MappingFilesListPayload.ID,
            (payload, context) -> {
                context.client().execute(() -> {
                    MappingsScreen.deliverFilesList(payload.files());
                });
            }
        );

        // When the server sends file content
        ClientPlayNetworking.registerGlobalReceiver(
            MappingFileContentPayload.ID,
            (payload, context) -> {
                context.client().execute(() -> {
                    MappingsScreen.deliverFileContent(
                        payload.fileName(),
                        payload.jsonContent()
                    );
                });
            }
        );

        // When the server sends effects list
        ClientPlayNetworking.registerGlobalReceiver(
            EffectsListPayload.ID,
            (payload, context) -> {
                context.client().execute(() -> {
                    MappingsScreen.deliverEffects(payload.effects());
                });
            }
        );
        // The answer to a save or delete request
        ClientPlayNetworking.registerGlobalReceiver(
            MappingFileResultPayload.ID,
            (payload, context) -> context.client().execute(() -> MappingsScreen.deliverFileResult(
                payload.fileId(), payload.delete(), payload.ok(), payload.messageKey(), payload.detail()))
        );
        // The server's mappings: client-side values and tooltips use them; they go when leaving the server
        ClientPlayNetworking.registerGlobalReceiver(
            SyncMappingsPayload.ID,
            (payload, context) -> context.client().execute(() -> MappingSync.apply(payload))
        );
        ClientPlayConnectionEvents.DISCONNECT.register(
            (handler, client) -> client.execute(() -> {
                MappingSync.clear();
                MappingsScreen.clearClientState();
            })
        );
    }
}
//?}
//? if fabric && <1.20.5 {
/*import dev.kikugie.fletching_table.fabric.Entrypoint;
import dev.utherhel.effectification.client.gui.MappingsScreen;
import dev.utherhel.effectification.network.EffectsListPayload;
import dev.utherhel.effectification.network.DeleteMappingFilePayload;
import dev.utherhel.effectification.network.MappingFileContentPayload;
import dev.utherhel.effectification.network.MappingFileResultPayload;
import dev.utherhel.effectification.network.MappingFilesListPayload;
import dev.utherhel.effectification.network.OpenGuiPayload;
import dev.utherhel.effectification.network.RequestEffectsListPayload;
import dev.utherhel.effectification.network.RequestMappingFileContentPayload;
import dev.utherhel.effectification.network.RequestMappingFilesPayload;
import dev.utherhel.effectification.network.SaveMappingFilePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.utherhel.effectification.data.MappingSync;
import dev.utherhel.effectification.network.SyncMappingsPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;

@Environment(EnvType.CLIENT)
@Entrypoint(Entrypoint.CLIENT)
public final class EffectificationFabricClientGuiSetup implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        MappingsScreen.setCallbacks(new MappingsScreen.Callbacks() {
            @Override
            public void requestFiles() {
                sendToServer(new RequestMappingFilesPayload());
            }

            @Override
            public void requestFileContent(String fileName) {
                sendToServer(new RequestMappingFileContentPayload(fileName));
            }

            @Override
            public void saveFile(String fileName, String jsonContent) {
                sendToServer(new SaveMappingFilePayload(fileName, jsonContent));
            }

            @Override
            public void deleteFile(String fileName) {
                sendToServer(new DeleteMappingFilePayload(fileName));
            }

            @Override
            public void requestEffectsList() {
                sendToServer(new RequestEffectsListPayload());
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(OpenGuiPayload.ID, (client, handler, buf, responseSender) -> {
            client.execute(MappingsScreen::deliverOpen);
        });

        ClientPlayNetworking.registerGlobalReceiver(MappingFilesListPayload.ID, (client, handler, buf, responseSender) -> {
            MappingFilesListPayload payload = MappingFilesListPayload.decode(buf);
            client.execute(() -> MappingsScreen.deliverFilesList(payload.files()));
        });

        ClientPlayNetworking.registerGlobalReceiver(MappingFileContentPayload.ID, (client, handler, buf, responseSender) -> {
            MappingFileContentPayload payload = MappingFileContentPayload.decode(buf);
            client.execute(() -> MappingsScreen.deliverFileContent(payload.fileName(), payload.jsonContent()));
        });

        ClientPlayNetworking.registerGlobalReceiver(EffectsListPayload.ID, (client, handler, buf, responseSender) -> {
            EffectsListPayload payload = EffectsListPayload.decode(buf);
            client.execute(() -> MappingsScreen.deliverEffects(payload.effects()));
        });

        // The answer to a save or delete request
        ClientPlayNetworking.registerGlobalReceiver(MappingFileResultPayload.ID, (client, handler, buf, responseSender) -> {
            MappingFileResultPayload p = MappingFileResultPayload.decode(buf);
            client.execute(() -> MappingsScreen.deliverFileResult(p.fileId(), p.delete(), p.ok(), p.messageKey(), p.detail()));
        });

        // The server's mappings: client-side values and tooltips use them; they go when leaving the server
        ClientPlayNetworking.registerGlobalReceiver(SyncMappingsPayload.ID, (client, handler, buf, responseSender) -> {
            SyncMappingsPayload payload = SyncMappingsPayload.decode(buf);
            client.execute(() -> MappingSync.apply(payload));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
                MappingSync.clear();
                MappingsScreen.clearClientState();
            }));
    }

    private static void sendToServer(Object payload) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        java.util.function.Consumer<FriendlyByteBuf> encoder;
        java.util.function.Supplier<net.minecraft.resources.ResourceLocation> idSupplier;

        if (payload instanceof RequestMappingFilesPayload p) {
            encoder = p::encode;
            idSupplier = () -> RequestMappingFilesPayload.ID;
        } else if (payload instanceof RequestMappingFileContentPayload p) {
            encoder = p::encode;
            idSupplier = () -> RequestMappingFileContentPayload.ID;
        } else if (payload instanceof SaveMappingFilePayload p) {
            encoder = p::encode;
            idSupplier = () -> SaveMappingFilePayload.ID;
        } else if (payload instanceof DeleteMappingFilePayload p) {
            encoder = p::encode;
            idSupplier = () -> DeleteMappingFilePayload.ID;
        } else if (payload instanceof RequestEffectsListPayload p) {
            encoder = p::encode;
            idSupplier = () -> RequestEffectsListPayload.ID;
        } else {
            return;
        }

        encoder.accept(buf);
        ClientPlayNetworking.send(idSupplier.get(), buf);
    }
}
*///?}
