// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.MeetingEndEvent;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.exmo.sre.meeting.network.MeetingCooldownS2CPayload;
import net.exmo.sre.meeting.network.MeetingReportC2SPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
public final class MeetingReportServerHandler {
    private MeetingReportServerHandler() {
    }
    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(MeetingReportC2SPayload.ID, (payload, context) -> context.server().execute(
                        () -> handleReport(context.player(), payload.bodyEntityId())));
        MeetingEndEvent.EVENT.register(serverLevel -> broadcast(serverLevel,
                MeetingManager.getCooldownUntilTick(), MeetingManager.getReportedBodies()));
        OnGameEnd.EVENT.register((serverLevel, game) -> broadcast(serverLevel, 0, List.of()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sender.sendPacket(
                new MeetingCooldownS2CPayload(MeetingManager.getCooldownUntilTick(),
                        List.copyOf(MeetingManager.getReportedBodies()))));
    }
    private static void handleReport(ServerPlayer player, int bodyEntityId) {
        if (!(player.serverLevel().getEntity(bodyEntityId) instanceof PlayerBodyEntity body)) { return; }
        if (!player.canInteractWithEntity(body, 3.0)) { return; }
        MeetingManager.tryReportBody(player, body);
    }
    private static void broadcast(ServerLevel serverLevel, long cooldownEndGameTime, Collection<UUID> reported) {
        MeetingCooldownS2CPayload payload = new MeetingCooldownS2CPayload(cooldownEndGameTime, List.copyOf(reported));
        for (ServerPlayer player : serverLevel.players()) { ServerPlayNetworking.send(player, payload); }
    }
}
