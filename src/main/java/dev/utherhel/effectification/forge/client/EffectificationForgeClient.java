package dev.utherhel.effectification.forge.client;

//? if forge || (neoforge && <1.20.5) {
/*import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.forge.client.gui.EffectificationClientGuiSetup;
//? if forge {
/^import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
^///?} else {
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
//?}

@Mod.EventBusSubscriber(modid = Effectification.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EffectificationForgeClient {
    private EffectificationForgeClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(EffectificationClientGuiSetup::init);
    }
}
*///?}
