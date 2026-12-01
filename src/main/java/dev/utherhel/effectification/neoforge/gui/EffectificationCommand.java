package dev.utherhel.effectification.neoforge.gui;

//? if neoforge && >=1.20.5 {
/*import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.network.OpenGuiPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import static net.minecraft.commands.Commands.literal;

/^*
 * Registers the {@code /effectification gui} command on the NeoForge server.
 * <p>
 * Sends an {@link OpenGuiPayload} to the executing player, which the client
 * handles by opening the mappings editor screen.
 ^/
@EventBusSubscriber(modid = Effectification.MOD_ID)
public final class EffectificationCommand {

    private EffectificationCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                literal("effectification")
                        .requires(dev.utherhel.effectification.network.AdminGate::isOperator)
                        .then(literal("gui")
                                .executes(ctx -> {
                                    CommandSourceStack source = ctx.getSource();
                                    if (source.getEntity() instanceof ServerPlayer player) {
                                        PacketDistributor.sendToPlayer(player, new OpenGuiPayload());
                                        source.sendSuccess(
                                                () -> Component.translatable("command.effectification.gui.opening"),
                                                false
                                        );
                                        return 1;
                                    }
                                    source.sendFailure(Component.translatable("command.effectification.gui.player_only"));
                                    return 0;
                                })
                        )
        );
    }
}
*///?}
