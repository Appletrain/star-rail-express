// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;
public final class MeetingApi {
    private MeetingApi() {
    }
    public static boolean reportBody(ServerPlayer reporter, PlayerBodyEntity body) {
        return MeetingManager.tryReportBody(reporter, body);
    }
    public static boolean startMeeting(ServerLevel level, ServerPlayer reporter, @Nullable String victimName) {
        return MeetingManager.startMeeting(level, reporter, victimName);
    }
    public static boolean startMeeting(ServerLevel level, ServerPlayer reporter, @Nullable String victimName, boolean emergency) {
        return MeetingManager.startMeeting(level, reporter, victimName, emergency);
    }
    public static void endMeeting() { MeetingManager.endMeeting(false); }
    public static boolean isMeetingActive() { return MeetingManager.isActive(); }
    public static boolean isParticipant(UUID playerUuid) { return MeetingManager.isParticipant(playerUuid); }
}
