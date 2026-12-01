package dev.utherhel.effectification.fabric.gui;

//? if fabric && >=1.20.5 {
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.network.OpenGuiPayload;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import static net.minecraft.commands.Commands.literal;

public final class EffectificationFabricCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(
                literal("effectification")
                    .requires(dev.utherhel.effectification.network.AdminGate::isOperator)
                    .then(literal("gui")
                        .executes(ctx -> {
                            CommandSourceStack source = ctx.getSource();
                            if (source.getEntity() instanceof ServerPlayer player) {
                                ServerPlayNetworking.send(player, new OpenGuiPayload());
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
        });
    }
    private EffectificationFabricCommand() {}
}
//?}
//? if fabric && <1.20.5 {
/*import com.mojang.brigadier.CommandDispatcher;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.network.OpenGuiPayload;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import static net.minecraft.commands.Commands.literal;

public final class EffectificationFabricCommand {
    private EffectificationFabricCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommand(dispatcher));
    }

    private static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            literal("effectification")
                .requires(source -> source.hasPermission(2))
                .then(literal("gui")
                    .executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayer();
                        if (player == null) {
                            ctx.getSource().sendFailure(Component.translatable("command.effectification.gui.player_only"));
                            return 0;
                        }
                        FriendlyByteBuf buf = PacketByteBufs.create();
                        new OpenGuiPayload().encode(buf);
                        ServerPlayNetworking.send(player, OpenGuiPayload.ID, buf);
                        ctx.getSource().sendSuccess(() ->
                            Component.translatable("command.effectification.gui.opening"), false);
                        return 1;
                    }))
        );
    }
}
*///?}
