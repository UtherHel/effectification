package dev.utherhel.effectification.forge.gui;

//? if forge || (neoforge && <1.20.5) {
/*import com.mojang.brigadier.CommandDispatcher;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.network.OpenGuiPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
//? if forge {
/^import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
^///?} else {
import dev.utherhel.effectification.forge.network.PacketDistributor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
//?}

import static net.minecraft.commands.Commands.literal;

@Mod.EventBusSubscriber(modid = Effectification.MOD_ID)
public final class EffectificationCommand {
    private EffectificationCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(
            literal("effectification")
                .requires(source -> source.hasPermission(2))
                .then(literal("gui")
                    .executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayer();
                        if (player == null) {
                            ctx.getSource().sendFailure(Component.translatable("command.effectification.gui.player_only"));
                            return 1;
                        }
                        EffectificationPayloadHandler.CHANNEL.send(
                            PacketDistributor.PLAYER.with(() -> player),
                            new OpenGuiPayload()
                        );
                        ctx.getSource().sendSuccess(() ->
                            Component.translatable("command.effectification.gui.opening"), false);
                        return 1;
                    }))
        );
    }
}
*///?}
