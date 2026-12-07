// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.exmo.sre.subtitle.SubtitleCommand;
import net.exmo.sre.subtitle.SubtitleS2CPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.init.XiaoNaoHandler;
import java.util.*;
public class TeamKillViolationHandler {
    private static final int WARN_COLOR = 0xFFFF6B35;
    private static final int VIOLATION_COLOR = 0xFFFF3333;
    private static final int SUBTITLE_DURATION = 60;
    private static final Map<UUID, Deque<Long>> teamKillRecords = new HashMap<>();
    public static void handle(ServerPlayer victim, ServerPlayer killer, boolean isInnocent, ResourceLocation deathReason) {
        SREConfig config = SREConfig.instance();
        if (!config.teamKillViolationEnabled) { return; }
        if (killer.hasPermissions(1)) { return; }
        if (!XiaoNaoHandler.isXiaoNaoReason(deathReason))
            return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
        SRERole killerRole = gameWorldComponent.getRole(killer);
        SRERole victimRole = gameWorldComponent.getRole(victim);
        if (killerRole != null && killerRole.isNeutrals()) { return; }
        if (victimRole != null && victimRole.isNeutrals()) { return; }
        long now = System.currentTimeMillis();
        UUID killerUuid = killer.getUUID();
        Deque<Long> records = teamKillRecords.computeIfAbsent(killerUuid, k -> new ArrayDeque<>());
        records.addLast(now);
        long windowMs = config.teamKillViolationWindowSeconds * 1000L;
        while (!records.isEmpty() && records.peekFirst() < now - windowMs) { records.pollFirst(); }
        int currentCount = records.size();
        int threshold = config.teamKillViolationThreshold;
        if (currentCount >= threshold) {
            sendSubtitle(killer, Component.translatable("subtitle.sre.teamkill_violation").withStyle(ChatFormatting.BOLD),
                    Component.translatable("subtitle.sre.teamkill_punished", currentCount, threshold)
                            .withStyle(ChatFormatting.RED), VIOLATION_COLOR);
            String mcFunction = config.teamKillViolationMcFunction;
            if (mcFunction != null && !mcFunction.isEmpty()) {
                GameUtils.executeFunction(killer.createCommandSourceStack().withPermission(2), mcFunction);
            }
            records.clear();
        } else {
            int remaining = threshold - currentCount;
            sendSubtitle(killer, Component.translatable("subtitle.sre.teamkill_warning").withStyle(ChatFormatting.BOLD),
                    Component.translatable("subtitle.sre.teamkill_remaining", currentCount, threshold, remaining)
                            .withStyle(ChatFormatting.GOLD), WARN_COLOR);
        }
    }
    public static void registerEvent() {
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            teamKillRecords.clear();
        });
    }
    private static void sendSubtitle(ServerPlayer player, Component mainText, Component subText, int color) {
        SubtitleCommand.sendToPlayer(player, mainText, subText, SUBTITLE_DURATION, color, false, SubtitleS2CPayload.POS_BOTTOM);
    }
    public static void clearAllRecords() { teamKillRecords.clear(); }
}
