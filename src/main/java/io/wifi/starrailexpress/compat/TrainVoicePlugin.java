// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.compat;
import de.maxhenkel.voicechat.api.*;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.role.RoleVoiceService;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import java.util.UUID;
public class TrainVoicePlugin implements VoicechatPlugin {
    public static final UUID GROUP_ID = UUID.randomUUID();
    public static volatile VoicechatServerApi SERVER_API;
    public static volatile VoicechatClientApi CLIENT_API;
    public static volatile Group GROUP;
    public static boolean isVoiceChatMissing() { return SERVER_API == null; }
    public static boolean isPlayerInGroup(@NotNull UUID player) {
        if (isVoiceChatMissing())
            return false;
        VoicechatConnection connection = SERVER_API.getConnectionOf(player);
        if (connection != null) {
            if (GROUP == null)
                return false;
            if (GROUP != null) { return connection.isInGroup(); }
        }
        return false;
    }
    public static void addPlayer(@NotNull UUID player) {
        if (io.wifi.starrailexpress.api.WorldInteractionRules.skipDeathChannel(player)) return;
        if (isVoiceChatMissing())
            return;
        VoicechatConnection connection = SERVER_API.getConnectionOf(player);
        if (connection != null) {
            if (GROUP == null)
                GROUP = SERVER_API.groupBuilder().setHidden(true).setId(GROUP_ID).setName("Train Spectators")
                        .setPersistent(true).setType(Group.Type.OPEN).build();
            if (GROUP != null)
                connection.setGroup(GROUP);
        }
    }
    /** Clear the spectator group on revive, including while the voice server is still starting. */
    public static void resetPlayerVoiceState(@NotNull ServerPlayer player) {
        resetPlayer(player.getUUID());
    }
    public static void resetPlayer(@NotNull UUID player) {
        if (isVoiceChatMissing())
            return;
        VoicechatConnection connection = SERVER_API.getConnectionOf(player);
        if (connection != null)
            connection.setGroup(null);
    }
    @Override public void registerEvents(@NotNull EventRegistration registration) {
        RoleVoiceService.registerLifecycle();
        registration.registerEvent(VoicechatServerStartedEvent.class, event -> {
            SERVER_API = event.getVoicechat();
        });
        registration.registerEvent(de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent.class, event -> {
            RoleVoiceService.resetChannels();
            GROUP = null;
            SERVER_API = null;
        });
        registration.registerEvent(ClientVoicechatConnectionEvent.class, event -> {
            CLIENT_API = event.isConnected() ? event.getVoicechat() : null;
        });
        registration.registerEvent(de.maxhenkel.voicechat.api.events.MicrophonePacketEvent.class, event -> {
            VoicechatConnection sender = event.getSenderConnection();
            if (sender != null && sender.getPlayer() != null
                    && net.exmo.sre.meeting.MeetingManager.isVoiceMuted(sender.getPlayer().getUuid())) { event.cancel(); }
        });
    }
    @Override public String getPluginId() { return SRE.MOD_ID; }
}
