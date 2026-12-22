// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting.client;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.exmo.sre.meeting.MeetingManager;
import net.exmo.sre.meeting.network.MeetingSkipC2SPayload;
import net.exmo.sre.meeting.network.MeetingSkipStateS2CPayload;
import net.exmo.sre.meeting.network.MeetingSpeakC2SPayload;
import net.exmo.sre.meeting.network.MeetingStateS2CPayload;
import net.exmo.sre.meeting.network.MeetingVoteResultS2CPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.init.ModEffects;
import org.lwjgl.glfw.GLFW;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
@Environment(EnvType.CLIENT)
public final class MeetingClientHandler {
    public static final KeyMapping speakKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.meeting_report_and_speak", GLFW.GLFW_KEY_SEMICOLON, "category.starrailexpress.general"));
    private static final ClientKeyEdgeGuard.KeyLatch SPEAK_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    public static int phase = MeetingManager.PHASE_NONE;
    public static Vec3 center = Vec3.ZERO;
    public static long phaseEndGameTime;
    public static String reporterName = "";
    public static String victimName = "";
    public static List<UUID> participants = List.of();
    public static List<UUID> speakers = List.of();
    public static long phaseChangeMillis;
    public static int lastPhase = MeetingManager.PHASE_NONE;
    public static long discussTotalTicks = 1;
    public static boolean showVoteResult;
    public static String voteResultExpelledName = "";
    public static List<MeetingVoteResultS2CPayload.VoteEntry> voteResultEntries = List.of();
    public static long voteResultReceiveMillis;
    public static boolean skipVoted;
    public static int skipCount;
    public static int skipAliveCount;
    private static boolean overriding;
    private static boolean speakingToggled;
    private MeetingClientHandler() {
    }
    public static void reset() {
        stopOverride();
        SPEAK_KEY_LATCH.reset();
        phase = lastPhase = MeetingManager.PHASE_NONE;
        center = Vec3.ZERO;
        phaseEndGameTime = phaseChangeMillis = voteResultReceiveMillis = 0;
        discussTotalTicks = 1;
        reporterName = victimName = voteResultExpelledName = "";
        participants = speakers = List.of();
        voteResultEntries = List.of();
        speakingToggled = showVoteResult = skipVoted = false;
        skipCount = skipAliveCount = 0;
    }
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MeetingStateS2CPayload.ID, (payload, context) -> {
            context.client().execute(() -> applyState(payload));
        });
        ClientPlayNetworking.registerGlobalReceiver(MeetingVoteResultS2CPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                showVoteResult = true;
                voteResultExpelledName = payload.expelledPlayerName();
                voteResultEntries = payload.voteEntries();
                voteResultReceiveMillis = Util.getMillis();
                showNativeVoteResultTitle(payload);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(MeetingSkipStateS2CPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                skipCount = payload.skipCount();
                skipAliveCount = payload.aliveCount();
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(MeetingClientHandler::tick);
    }
    private static void applyState(MeetingStateS2CPayload payload) {
        if (payload.phase() != phase) {
            lastPhase = phase;
            phaseChangeMillis = Util.getMillis();
            if (payload.phase() == MeetingManager.PHASE_DISCUSS && Minecraft.getInstance().level != null) {
                discussTotalTicks = Math.max(1, payload.phaseEndGameTime() - Minecraft.getInstance().level.getGameTime());
            }
        }
        phase = payload.phase();
        center = new Vec3(payload.centerX(), payload.centerY(), payload.centerZ());
        phaseEndGameTime = payload.phaseEndGameTime();
        reporterName = payload.reporterName();
        victimName = payload.victimName();
        participants = payload.participants();
        speakers = payload.speakers();
        if (phase == MeetingManager.PHASE_NONE) {
            speakingToggled = false;
            showVoteResult = false;
            voteResultEntries = List.of();
            skipVoted = false;
            skipCount = 0;
            skipAliveCount = 0;
            stopOverride();
        } else if (payload.phase() == MeetingManager.PHASE_INTRO) { skipVoted = false; }
    }
    private static void showNativeVoteResultTitle(MeetingVoteResultS2CPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.gui == null) { return; }
        if (SREClient.areaComponent == null)
            return;
        String expelled = payload.expelledPlayerName();
        Component title = expelled.isEmpty()
                ? Component.translatable("meeting.vote.result.none_expelled")
                : switch (SREClient.areaComponent.areasSettings.meetingVoteProcessor) {
                    case GLOWING -> Component.translatable("meeting.vote.result.glowing", expelled);
                    default -> Component.translatable("meeting.vote.result.expelled", expelled);
                };
        Component subtitle = expelled.isEmpty()
                ? Component.translatable("meeting.vote.result.none_expelled.subtitle")
                : Component.translatable("meeting.vote.result.expelled.subtitle", expelled);
        Component summary = Component.translatable("meeting.vote.result.summary", buildVoteSummary(payload.voteEntries()).copy()
                                .withStyle(style -> style.withBold(false).withColor(ChatFormatting.WHITE)))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        NoellesrolesClient.showBroadcastMessage(summary);
        client.gui.setTimes(10, 120, 20);
        client.gui.setSubtitle(subtitle);
        client.gui.setTitle(title);
    }
    private static Component buildVoteSummary(List<MeetingVoteResultS2CPayload.VoteEntry> entries) {
        if (entries.isEmpty()) { return Component.empty(); }
        List<MeetingVoteResultS2CPayload.VoteEntry> sorted = new ArrayList<>(entries);
        sorted.sort((a, b) -> Integer.compare(b.voteCount(), a.voteCount()));
        int max = sorted.size();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < max; i++) {
            if (i > 0) { sb.append(" ; "); }
            sb.append(sorted.get(i).playerName()).append(':').append(sorted.get(i).voteCount());
        }
        return Component.literal(sb.toString());
    }
    public static boolean isSpeakingToggled() { return speakingToggled; }
    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.level == null) {
            SPEAK_KEY_LATCH.reset();
            stopOverride();
            return;
        }
        if (phase == MeetingManager.PHASE_NONE) { stopOverride(); }
        boolean participant = participants.contains(player.getUUID());
        if (SPEAK_KEY_LATCH.consumeRisingEdge(client, speakKey)) {
            if (phase == MeetingManager.PHASE_NONE) {
                var body = MeetingReportClientHandler.targetedBody(client);
                if (body != null && MeetingReportClientHandler.canPrompt(client)
                        && MeetingReportClientHandler.cooldownRemainingTicks(client) <= 0) {
                    ClientPlayNetworking.send(new net.exmo.sre.meeting.network.MeetingReportC2SPayload(body.getId()));
                }
            } else if (participant) {
                if (phase == MeetingManager.PHASE_DISCUSS) {
                    speakingToggled = !speakingToggled;
                    ClientPlayNetworking.send(new MeetingSpeakC2SPayload(speakingToggled));
                }
                if (phase == MeetingManager.PHASE_INTRO || phase == MeetingManager.PHASE_DISCUSS) {
                    skipVoted = !skipVoted;
                    ClientPlayNetworking.send(new MeetingSkipC2SPayload(skipVoted));
                }
            }
        }
        if (!participant) {
            stopOverride();
            return;
        }
        if (player.hasEffect(ModEffects.TWO_DIMENSIONAL_CAMERA)) {
            overriding = false;
            return;
        }
        driveCamera(client, player);
    }
    private static void driveCamera(Minecraft client, LocalPlayer player) {
        long gameTime = client.level.getGameTime();
        Vec3 camPos;
        Vec3 lookTarget;
        float fov;
        if (phase == MeetingManager.PHASE_INTRO) {
            long remaining = Math.max(0, phaseEndGameTime - gameTime);
            float t = 1.0F - remaining / (float) MeetingManager.INTRO_TICKS;
            float eased = easeOutCubic(Mth.clamp(t, 0.0F, 1.0F));
            double angle = Math.PI * 0.25 + eased * Math.PI * 1.1;
            double radius = 10.5 - eased * 2.5;
            double height = 6.5 - eased * 3.2;
            camPos = center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
            lookTarget = center.add(0, 1.2, 0);
            fov = 55.0F;
        } else {
            List<Player> speakingPlayers = resolveSpeakers(client);
            if (!speakingPlayers.isEmpty()) {
                Vec3 focus = Vec3.ZERO;
                for (Player speaker : speakingPlayers) { focus = focus.add(speaker.getEyePosition()); }
                focus = focus.scale(1.0 / speakingPlayers.size());
                double spread = 0;
                for (Player speaker : speakingPlayers) {
                    spread = Math.max(spread, speaker.getEyePosition().distanceTo(focus));
                }
                Vec3 fromCenter = focus.subtract(center.add(0, focus.y - center.y, 0));
                Vec3 dir = new Vec3(fromCenter.x, 0, fromCenter.z);
                if (dir.lengthSqr() < 0.01) { dir = new Vec3(1, 0, 0); }
                dir = dir.normalize();
                double back = 3.2 + spread * 0.9;
                camPos = new Vec3(focus.x, 0, focus.z).subtract(dir.scale(back)).add(0, focus.y + 0.35, 0);
                lookTarget = focus;
                fov = 48.0F;
            } else {
                double angle = gameTime * 0.006;
                camPos = center.add(Math.cos(angle) * 8.0, 3.4, Math.sin(angle) * 8.0);
                lookTarget = center.add(0, 1.1, 0);
                fov = 58.0F;
            }
        }
        Vec3 delta = lookTarget.subtract(camPos);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) (-(Math.atan2(delta.y, horizontal) * Mth.RAD_TO_DEG));
        AdvancedCameraDirector.setFixedOverride(camPos, yaw, Mth.clamp(pitch, -89.0F, 89.0F), fov);
        overriding = true;
    }
    private static List<Player> resolveSpeakers(Minecraft client) {
        List<Player> result = new ArrayList<>();
        for (UUID uuid : speakers) {
            Player speaker = client.level.getPlayerByUUID(uuid);
            if (speaker != null && speaker.isAlive()) { result.add(speaker); }
        }
        return result;
    }
    private static void stopOverride() {
        if (overriding) {
            overriding = false;
            AdvancedCameraDirector.clearFixedOverride();
        }
    }
    static float easeOutCubic(float t) {
        float f = 1f - t;
        return 1f - f * f * f;
    }
    public static int[] skipButtonRect() {
        Minecraft client = Minecraft.getInstance();
        int w = client.getWindow().getGuiScaledWidth();
        int h = client.getWindow().getGuiScaledHeight();
        int bw = 150;
        int bh = 20;
        return new int[] { (w - bw) / 2, h - 70, bw, bh };
    }
}
