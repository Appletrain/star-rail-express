// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting.client;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.exmo.sre.meeting.MeetingManager;
import net.exmo.sre.meeting.network.MeetingCooldownS2CPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import java.util.Set;
import java.util.UUID;
@Environment(EnvType.CLIENT)
public final class MeetingReportClientHandler {
    private static final int TEXT = 0xFFFFF4DC;
    private static final int MUTED = 0xFF9E8B6E;
    private static long cooldownEndGameTime;
    private static Set<UUID> reportedBodies = Set.of();
    private MeetingReportClientHandler() {
    }
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MeetingCooldownS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> {
                    cooldownEndGameTime = payload.cooldownEndGameTime();
                    reportedBodies = Set.copyOf(payload.reportedBodies());
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            cooldownEndGameTime = 0;
            reportedBodies = Set.of();
        });
        ClientTickEvents.END_CLIENT_TICK.register(MeetingReportClientHandler::tick);
        OnRenderRoleName.RENDER_END.register(MeetingReportClientHandler::renderHint);
    }
    private static void tick(Minecraft client) {
    }
    private static void renderHint(Player player, float range, FakeGuiGraphics g, DeltaTracker tickCounter, Font renderer) {
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui || !canPrompt(client)) { return; }
        PlayerBodyEntity body = targetedBody(client);
        if (body == null) { return; }
        Component text;
        int color;
        if (reportedBodies.contains(body.getUUID())) {
            text = Component.translatable("meeting.sre.report_already");
            color = MUTED;
        } else {
            long remain = cooldownRemainingTicks(client);
            if (remain > 0) {
                text = Component.translatable("meeting.sre.report_cooldown", (remain + 19) / 20);
                color = MUTED;
            } else {
                text = Component.translatable("meeting.sre.report_hint", MeetingClientHandler.speakKey.getTranslatedKeyMessage());
                color = TEXT;
            }
        }
        g.drawCenteredString(client.font, text, g.guiWidth() / 2, g.guiHeight() / 2 + 16, color);
    }
    public static boolean canPrompt(Minecraft client) {
        if (client.player == null || client.level == null || client.player.isSpectator()) { return false; }
        if (SREClient.gameComponent == null || !SREClient.gameComponent.getGameMode().canHaveMeeting()) { return false; }
        if (MeetingClientHandler.phase != MeetingManager.PHASE_NONE) { return false; }
        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(client.level);
        if (areas == null || !areas.areasSettings.meetingEnabled) { return false; }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.getNullable(client.level);
        return game != null && game.isRunning();
    }
    public static PlayerBodyEntity targetedBody(Minecraft client) {
        if (client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof PlayerBodyEntity body && body.isAlive()) { return body; }
        return null;
    }
    public static long cooldownRemainingTicks(Minecraft client) {
        long remain = Math.max(0, cooldownEndGameTime - client.level.getGameTime());
        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(client.level);
        if (areas != null && areas.areasSettings.meetingStartCooldown > 0) {
            SREGameTimeComponent time = SREGameTimeComponent.KEY.getNullable(client.level);
            if (time != null) {
                long elapsed = Math.max(0, client.level.getGameTime() - time.getStartWorldTick());
                remain = Math.max(remain, areas.areasSettings.meetingStartCooldown * 20L - elapsed);
            }
        }
        return remain;
    }
}
