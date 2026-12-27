// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;
import java.util.BitSet;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public final class ServerPacketPreconditions {
    private static final Map<UUID, DialogueSession> DIALOGUE_SESSIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> FORCED_PROBLEM_EXPIRY = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_ACTION_MS = new ConcurrentHashMap<>();
    private ServerPacketPreconditions() {}
    public record DialogueSession(String dialogueId, int focusEntityId, long expiresAtGameTime, BitSet consumedLines) {}
    public static void clearAllRuntimeSessions() {
        DIALOGUE_SESSIONS.clear();
        FORCED_PROBLEM_EXPIRY.clear();
        LAST_ACTION_MS.clear();
    }
    public static void clearPlayerSessions(UUID playerId) {
        if (playerId == null) return;
        DIALOGUE_SESSIONS.remove(playerId);
        FORCED_PROBLEM_EXPIRY.remove(playerId);
    }
    public static boolean allowRateLimited(UUID playerId, String actionKey, long minIntervalMs) {
        if (playerId == null) return false;
        long now = System.currentTimeMillis();
        String composite = playerId + "|" + actionKey;
        Long prev = LAST_ACTION_MS.get(composite);
        if (prev != null && (now - prev) < minIntervalMs) { return false; }
        if (LAST_ACTION_MS.size() > 4096) { LAST_ACTION_MS.clear(); }
        LAST_ACTION_MS.put(composite, now);
        return true;
    }
    public static <T extends BlockEntity> @Nullable T requireLoadedReachableBlockEntity(ServerPlayer player, BlockPos pos,
            double maxDistanceSqr, boolean requireAliveInMatch, Class<T> type) {
        if (player == null || pos == null || player.isRemoved()) { return null; }
        ServerLevel level = player.serverLevel();
        if (!level.isLoaded(pos)) { return null; }
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > maxDistanceSqr) { return null; }
        if (requireAliveInMatch && !player.isCreative()) {
            if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) { return null; }
        }
        BlockEntity be = level.getBlockEntity(pos);
        return type.isInstance(be) ? type.cast(be) : null;
    }
    public static void issueForcedProblemSet(UUID targetPlayerId, long currentGameTime, long ttlTicks) {
        if (targetPlayerId != null) { FORCED_PROBLEM_EXPIRY.put(targetPlayerId, currentGameTime + Math.max(200L, ttlTicks)); }
    }
    /** Read-only status for activities paused until the server accepts the player's answer. */
    public static boolean hasPendingForcedProblemSet(UUID targetPlayerId, long currentGameTime) {
        if (targetPlayerId == null) return false;
        Long expiry = FORCED_PROBLEM_EXPIRY.get(targetPlayerId);
        return expiry != null && currentGameTime <= expiry;
    }
    public static boolean consumeForcedProblemSet(UUID targetPlayerId, long currentGameTime) {
        if (targetPlayerId == null) return false;
        Long expiry = FORCED_PROBLEM_EXPIRY.remove(targetPlayerId);
        return expiry != null && currentGameTime <= expiry;
    }
    public static void openDialogueSession(ServerPlayer player, String dialogueId, int focusEntityId) {
        if (player == null || dialogueId == null || dialogueId.isBlank()) return;
        long expires = player.serverLevel().getGameTime() + 20L * 180L;
        DIALOGUE_SESSIONS.put(player.getUUID(), new DialogueSession(dialogueId, focusEntityId, expires, new BitSet(32)));
    }
    public static boolean validateAndConsumeDialogueStep(
            ServerPlayer player, String dialogueId, int lineIndex, double maxEntityDistanceSqr) {
        if (player == null || dialogueId == null || lineIndex < 0 || lineIndex > 512) { return false; }
        DialogueSession session = DIALOGUE_SESSIONS.get(player.getUUID());
        if (session == null || !Objects.equals(session.dialogueId(), dialogueId)) { return false; }
        ServerLevel level = player.serverLevel();
        if (level.getGameTime() > session.expiresAtGameTime()) {
            DIALOGUE_SESSIONS.remove(player.getUUID(), session);
            return false;
        }
        if (session.focusEntityId() >= 0) {
            Entity focus = level.getEntity(session.focusEntityId());
            if (focus == null || focus.isRemoved() || player.distanceToSqr(focus) > maxEntityDistanceSqr) { return false; }
        }
        synchronized (session.consumedLines()) {
            if (session.consumedLines().get(lineIndex)) { return false; }
            session.consumedLines().set(lineIndex);
        }
        return true;
    }
    public static boolean isInRunningMatchAlive(ServerPlayer player) {
        if (player == null || player.isSpectator()) return false;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.serverLevel());
        return gw != null && gw.isRunning() && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
    }
    public static boolean canUseRoleSkill(ServerPlayer player, @Nullable SRERole requiredRole,
            boolean checkSafeTime, boolean checkSkillAvailable) {
        if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED)) { return false; }
        if (player.hasEffect(ModEffects.TIME_STOP) && !TimeStopEffect.canMovePlayers.contains(player.getUUID())) {
            return false;
        }
        if (checkSafeTime && player.hasEffect(ModEffects.SAFE_TIME)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.serverLevel());
        if (gameWorld == null || !gameWorld.isRunning()) { return false; }
        if (requiredRole != null && !gameWorld.isRole(player, requiredRole)) { return false; }
        if (checkSkillAvailable && !gameWorld.isSkillAvailable) { return false; }
        return true;
    }
    public static boolean canCombatAction(ServerPlayer player, boolean checkSafeTime) {
        return canCombatAction(player, checkSafeTime, false);
    }

    public static boolean canCombatAction(ServerPlayer player, boolean checkSafeTime, boolean allowActiveZone) {
        if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        if (player.hasEffect(ModEffects.USED_BANED)) { return false; }
        if (player.hasEffect(ModEffects.TIME_STOP) && !TimeStopEffect.canMovePlayers.contains(player.getUUID())) {
            return false;
        }
        if (checkSafeTime && player.hasEffect(ModEffects.SAFE_TIME)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.serverLevel());
        return gameWorld != null && (allowActiveZone ? gameWorld.isGameRunning(player) : gameWorld.isRunning());
    }
}
