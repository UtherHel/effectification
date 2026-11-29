package dev.utherhel.effectification.fabric;

//? if fabric {
import dev.kikugie.fletching_table.fabric.Entrypoint;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.data.MappingLoader;
import dev.utherhel.effectification.fabric.gui.EffectificationFabricCommand;
import dev.utherhel.effectification.fabric.gui.EffectificationFabricPayloadHandler;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

@Entrypoint
public final class EffectificationFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        Effectification.init();

        // the editor's packets and command, and the packet that sends the server's mappings to the players
        EffectificationFabricPayloadHandler.register();
        EffectificationFabricCommand.register();

        // data/<namespace>/effectification/mappings/*.json, on server start and /reload
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(
            new SimpleSynchronousResourceReloadListener() {
                @Override
                public ResourceLocation getFabricId() {
                    //? if >=1.21 {
                    return ResourceLocation.fromNamespaceAndPath(Effectification.MOD_ID, "mappings");
                    //?} else {
                    /*return new ResourceLocation(Effectification.MOD_ID, "mappings");
                    *///?}
                }

                @Override
                public void onResourceManagerReload(ResourceManager manager) {
                    MappingLoader.load(manager);
                    //? if >=1.20.5 {
                    EffectificationFabricPayloadHandler.setResourceManager(manager);
                    //?}
                }
            }
        );
    }
}
//?}
