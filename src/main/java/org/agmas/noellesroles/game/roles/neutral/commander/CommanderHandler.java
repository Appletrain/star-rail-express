// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.commander;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.role.ModRoles;
public class CommanderHandler {
    private static final ResourceLocation MAGICIAN_ROLE_ID =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "magician");

    public static boolean canUseKillerChannel(SRERole role) {
        if (role == null)
            return false;
        if (MAGICIAN_ROLE_ID.equals(role.identifier()))
            return true;
        if (role.isNeutralForKiller())
            return true;
        if (role.canUseKiller())
            return true;
        return false;
    }
    public static void vcparanoidEvent(SREGameWorldComponent gameWorldComponent, ServerPlayer player,
            MicrophonePacketEvent event) {
        if (gameWorldComponent == null || !gameWorldComponent.isRunning() || player == null || event == null)
            return;
        var api = event.getVoicechat();
        if (gameWorldComponent.isRole(player, ModRoles.COMMANDER)) {
            if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
                var napc = SREAbilityPlayerComponent.KEY.get(player);
                if (napc.status == 1) {
                    event.cancel();
                    player.level().players().forEach((p) -> {
                        if (!p.getUUID().equals(player.getUUID())
                                && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)) {
                            var role = gameWorldComponent.getRole(p.getUUID());
                            if (role == null)
                                return;
                            if (!canUseKillerChannel(role))
                                return;
                            VoicechatConnection con = api.getConnectionOf(p.getUUID());
                            if (con != null && con.isInstalled() && con.isConnected()) {
                                api.sendLocationalSoundPacketTo(con, event.getPacket().locationalSoundPacketBuilder()
                                        .position(api.createPosition(p.getX(), p.getY(), p.getZ()))
                                        .distance((float) api.getVoiceChatDistance()).build());
                            }
                        }
                    });
                    return;
                }
            }
        } else {
            if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player))
                return;
            var role = gameWorldComponent.getRole(player);
            if (!canUseKillerChannel(role))
                return;
            player.server.getPlayerList().getPlayers().forEach(p -> {
                if (p.level() == player.level()
                        && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)
                        && gameWorldComponent.isRole(p, ModRoles.COMMANDER)) {
                    var napc = SREAbilityPlayerComponent.KEY.get(p);
                    if (napc.status == 1) {
                        VoicechatConnection con = api.getConnectionOf(p.getUUID());
                        if (con != null && con.isInstalled() && con.isConnected()) {
                            api.sendLocationalSoundPacketTo(con, event.getPacket().locationalSoundPacketBuilder()
                                    .position(api.createPosition(p.getX(), p.getY(), p.getZ()))
                                    .distance((float) api.getVoiceChatDistance()).build());
                        }
                    }
                }
            });
        }
    }
    public static void registerChatEvent() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, serverPlayer, bound) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
            if (!gameWorldComponent.isRunning()) { return true; }
            if (gameWorldComponent.isRole(serverPlayer, ModRoles.COMMANDER)) {
                if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(serverPlayer)) { return true; }
                var napc = SREAbilityPlayerComponent.KEY.get(serverPlayer);
                if (napc.status == 1) {
                    var broadcastMessage = Component.translatable("message.commander.broadcast_prefix",
                                    Component.literal("").append(serverPlayer.getDisplayName()).withStyle(ChatFormatting.GREEN),
                                    Component.literal(message.signedContent()).withStyle(ChatFormatting.WHITE))
                            .withStyle(ChatFormatting.LIGHT_PURPLE);
                    serverPlayer.getServer().getPlayerList().getPlayers().forEach((p) -> {
                        if (p.level() != serverPlayer.level())
                            return;
                        var role = gameWorldComponent.getRole(p.getUUID());
                        if (role == null)
                            return;
                        if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                            p.displayClientMessage(broadcastMessage, false);
                            return;
                        }
                        if (!canUseKillerChannel(role)) { return; }
                        BroadcastCommand.BroadcastMessage(p, broadcastMessage);
                        p.displayClientMessage(broadcastMessage, false);
                    });
                    return false;
                }
            }
            return true;
        });
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, serverPlayer, bound) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
            if (!gameWorldComponent.isRunning())
                return true;
            if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(serverPlayer))
                return true;
            if (gameWorldComponent.isRole(serverPlayer, ModRoles.COMMANDER))
                return true;
            var role = gameWorldComponent.getRole(serverPlayer.getUUID());
            if (role == null)
                return true;
            if (!canUseKillerChannel(role))
                return true;
            serverPlayer.server.getPlayerList().getPlayers().forEach((p) -> {
                if (p.level() == serverPlayer.level()
                        && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)
                        && gameWorldComponent.isRole(p, ModRoles.COMMANDER)) {
                    var napc = SREAbilityPlayerComponent.KEY.get(p);
                    if (napc.status == 1) {
                        var broadcastMessage = Component.translatable("message.commander.recieve_broadcast_prefix",
                                        Component.literal("").append(serverPlayer.getDisplayName())
                                                .withStyle(ChatFormatting.GREEN),
                                        Component.literal(message.signedContent()).withStyle(ChatFormatting.WHITE))
                                .withStyle(ChatFormatting.DARK_PURPLE);
                        BroadcastCommand.BroadcastMessage(p, broadcastMessage);
                    }
                }
            });
            return true;
        });
    }
    public static void tryActiveAbility(ServerPlayer player) { trySwitchChannel(player); }
    public static boolean trySwitchChannel(ServerPlayer player) {
        if (player == null)
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.COMMANDER)
                || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            return false;
        }
        var napc = SREAbilityPlayerComponent.KEY.get(player);
        if (napc.status == 1) {
            napc.status = -1;
            player.displayClientMessage(Component.translatable("message.commander.channel.change",
                            Component.translatable("message.commander.channel.normal").withStyle(ChatFormatting.GREEN))
                    .withStyle(ChatFormatting.GOLD), true);
            napc.sync();
        } else {
            player.displayClientMessage(Component.translatable("message.commander.channel.change",
                            Component.translatable("message.commander.channel.killer").withStyle(ChatFormatting.RED))
                    .withStyle(ChatFormatting.GOLD), true);
            napc.status = 1;
            napc.sync();
        }
        return true;
    }
}
