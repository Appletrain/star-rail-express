// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.command;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.network.ShowStatsPayload;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import java.util.Collection;
import java.util.UUID;
public class ShowStatsCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmm:showStats").executes(context -> execute(context.getSource(), null))
                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> execute(context.getSource(), GameProfileArgument.getGameProfiles(context, "player")))
                        )
        );
    }
    private static int execute(CommandSourceStack source, Collection<GameProfile> profiles) throws CommandSyntaxException {
        ServerPlayer sender = source.getPlayerOrException();
        if (profiles == null || profiles.isEmpty()) {
            openStatsScreen(sender, sender.getUUID());
            source.sendSuccess(() -> Component.translatable("commands.sre.showstats.self"), false);
        } else {
            for (GameProfile profile : profiles) {
                UUID targetUuid = profile.getId();
                ServerPlayer targetPlayer = source.getServer().getPlayerList().getPlayer(targetUuid);
                if (targetPlayer != null) {
                    openStatsScreen(sender, targetUuid);
                    source.sendSuccess(() -> Component.translatable("commands.sre.showstats.other", profile.getName()), false);
                } else {
                    source.sendFailure(Component.translatable("commands.sre.showstats.player_not_found", profile.getName()));
                }
            }
        }
        return 1;
    }
    private static void openStatsScreen(ServerPlayer player, UUID targetPlayerUuid) {
        PlayerStatsManager.syncTo(player, targetPlayerUuid);
        ServerPlayNetworking.send(player, new ShowStatsPayload(targetPlayerUuid));
    }
}
