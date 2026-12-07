// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import net.minecraft.server.MinecraftServer;
import java.util.Set;
import java.util.UUID;
final class MeetingVoice {
    private static final UUID GROUP_ID = UUID.fromString("7f1c3a52-8f4e-4b7a-9c3d-2e5a6b8d9f01");
    private static Group group;
    private MeetingVoice() {
    }
    static void joinAll(Set<UUID> players, MinecraftServer server) {
        if (TrainVoicePlugin.isVoiceChatMissing()) { return; }
        if (group == null) {
            group = TrainVoicePlugin.SERVER_API.groupBuilder().setHidden(true).setId(GROUP_ID).setName("Emergency Meeting")
                    .setPersistent(true).setType(Group.Type.OPEN).build();
        }
        if (group == null) { return; }
        for (UUID uuid : players) {
            VoicechatConnection connection = TrainVoicePlugin.SERVER_API.getConnectionOf(uuid);
            if (connection != null && !connection.isInGroup()) { connection.setGroup(group); }
        }
    }
    static void leaveAll(Set<UUID> players, MinecraftServer server) {
        if (TrainVoicePlugin.isVoiceChatMissing() || group == null) { return; }
        for (UUID uuid : players) {
            VoicechatConnection connection = TrainVoicePlugin.SERVER_API.getConnectionOf(uuid);
            if (connection != null && connection.isInGroup()
                    && connection.getGroup() != null && GROUP_ID.equals(connection.getGroup().getId())) {
                connection.setGroup(null);
            }
        }
    }
}
