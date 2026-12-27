// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.economy.QuestEvents;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import io.wifi.starrailexpress.content.minigame.QuestMinigame;
import io.wifi.starrailexpress.content.minigame.QuestMinigames;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
public class SREPlayerMinigameTaskComponent implements RoleComponent, ServerTickingComponent {
    public static final ComponentKey<SREPlayerMinigameTaskComponent> KEY = ComponentRegistry.getOrCreate(
            SRE.id("minigame_task"), SREPlayerMinigameTaskComponent.class);
    private final Player player;
    public int tokens = 0;
    public int minigameTaskTimer = 0;
    public int pendingMinigameTasks = 0;
    public String targetMinigameId = null;
    public String sabotageMinigameId = null;
    public final Map<Long, Long> blockCooldownUntil = new HashMap<>();
    public int normalTasksSinceMinigame = 0;
    public int nextMinigameAfter = 0;
    public static final long MIN_COMPLETION_TICKS = 10L;
    public static final long MAX_SESSION_TICKS = 12000L;
    public static final double MAX_COMPLETION_DISTANCE_SQ = 100.0D;
    private long taskGeneration = 0L;
    private long lastSettledTaskGeneration = -1L;
    private BlockPos activeSessionPos = null;
    private String activeSessionMinigameId = null;
    private boolean activeSessionSabotage = false;
    private long activeSessionOpenedAt = -1L;
    private long activeSessionTaskGeneration = -1L;
    public SREPlayerMinigameTaskComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return this.player; }
    public void sync() { KEY.sync(this.player); }
    @Override public void init() {
        boolean dirty = this.tokens != 0 || this.pendingMinigameTasks != 0 || this.targetMinigameId != null
                || this.sabotageMinigameId != null || !this.blockCooldownUntil.isEmpty();
        this.tokens = 0;
        this.minigameTaskTimer = SREConfig.instance().minigameTaskIntervalSeconds * 20;
        this.pendingMinigameTasks = 0;
        this.targetMinigameId = null;
        this.sabotageMinigameId = null;
        this.blockCooldownUntil.clear();
        this.normalTasksSinceMinigame = 0;
        this.nextMinigameAfter = 0;
        this.taskGeneration = 0L;
        this.lastSettledTaskGeneration = -1L;
        clearActiveSession();
        if (dirty) {
            this.sync();
        }
    }
    @Override public void clear() { init(); }
    public int getTokens() { return this.tokens; }
    public int getPendingMinigameTasks() { return this.pendingMinigameTasks; }
    public boolean hasPendingTask() { return this.pendingMinigameTasks > 0; }
    public QuestMinigame getTargetMinigame() {
        if (this.targetMinigameId == null || this.targetMinigameId.isEmpty())
            return null;
        return QuestMinigames.get(this.targetMinigameId);
    }
    public boolean hasSabotageTask() { return this.sabotageMinigameId != null && !this.sabotageMinigameId.isEmpty(); }
    public QuestMinigame getSabotageMinigame() {
        if (!hasSabotageTask())
            return null;
        return QuestMinigames.get(this.sabotageMinigameId);
    }
    public boolean isBlockUsed(BlockPos pos) {
        long until = this.blockCooldownUntil.getOrDefault(pos.asLong(), 0L);
        return this.player.level().getGameTime() < until;
    }
    public void startBlockCooldown(BlockPos pos) {
        long cooldownTicks = (long) SREConfig.instance().minigameBlockCooldownSeconds * 20;
        this.blockCooldownUntil.put(pos.asLong(), this.player.level().getGameTime() + cooldownTicks);
        this.sync();
    }
    public void addTokens(int amount) { setTokens(this.tokens + amount); }
    public void setTokens(int amount) {
        if (this.tokens != amount) {
            this.tokens = amount;
            this.sync();
        }
    }
    public interface AssignmentPolicy {
        String select(AreasWorldComponent areas, Player player);
        boolean enabled(String id, AreasWorldComponent areas);
    }

    private static volatile AssignmentPolicy assignmentPolicy;
    public static void setAssignmentPolicy(AssignmentPolicy policy) {
        assignmentPolicy = java.util.Objects.requireNonNull(policy);
    }

    @Override public void serverTick() {
        tickAssignments();
        // Recheck even on rotation ticks so live map settings cannot strand an assigned task.
        AssignmentPolicy policy = assignmentPolicy;
        if (policy == null || targetMinigameId == null || targetMinigameId.isEmpty()) return;
        var areas = AreasWorldComponent.KEY.get(player.level());
        if (policy.enabled(targetMinigameId, areas)) return;
        targetMinigameId = policy.select(areas, player);
        if (targetMinigameId == null) pendingMinigameTasks = Math.max(0, pendingMinigameTasks - 1);
        taskGeneration++;
        sync();
    }

    private void tickAssignments() {
        if (!QuestEvents.ALLOW_MINIGAME.invoker().allow(player)) return;
        if (!(this.player instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel serverLevel)) { return; }
        var gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (!gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp)
                || !AreasWorldComponent.KEY.get(serverLevel).areasSettings.minigameQuestEnabled) {
            clearSabotageTaskIfPresent();
            if (!gameWorld.isRunning()
                    || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp)) { clearActiveSession(); }
            return;
        }
        if (gameWorld.getModeRuntime().isRoleSelectionPending()) {
            return;
        }
        refreshSabotageTask(serverLevel, sp);
        if (isRotationModeActive(serverLevel)) {
            this.minigameTaskTimer = SREConfig.instance().minigameTaskIntervalSeconds * 20;
            return;
        }
        if (io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks.get().safeTime(sp)
                || gameWorld.getModeRuntime().isInOpeningSafeTime(serverLevel)) {
            return;
        }
        this.minigameTaskTimer--;
        if (this.minigameTaskTimer <= 0) {
            if (this.pendingMinigameTasks < 1) { dispatchMinigameTask(sp, serverLevel); }
            this.minigameTaskTimer = SREConfig.instance().minigameTaskIntervalSeconds * 20;
        }
    }
    private boolean dispatchMinigameTask(ServerPlayer sp, ServerLevel serverLevel) {
        if (!QuestEvents.ALLOW_MINIGAME.invoker().allow(sp)) return false;
        var areas = AreasWorldComponent.KEY.get(serverLevel);
        AssignmentPolicy policy = assignmentPolicy;
        if (policy != null) {
            targetMinigameId = policy.select(areas, sp);
        } else {
            List<String> ids = new ArrayList<>(areas.availableMinigameIds);
            targetMinigameId = ids.isEmpty() ? null : ids.get(sp.getRandom().nextInt(ids.size()));
        }
        if (targetMinigameId == null) return false;
        pendingMinigameTasks++;
        taskGeneration++;
        sync();
        return true;
    }
    public static boolean isRotationModeActive(ServerLevel serverLevel) {
        return SREConfig.instance().minigameTaskRotationMode
                && AreasWorldComponent.KEY.get(serverLevel).areasSettings.minigameQuestEnabled;
    }
    public void onNormalTaskGenerated(ServerPlayer sp) {
        rollNextMinigameAfterIfNeeded(sp);
        if (pendingMinigameTasks <= 0)
            this.normalTasksSinceMinigame++;
    }
    public boolean shouldReplaceNormalTask(ServerPlayer sp) {
        rollNextMinigameAfterIfNeeded(sp);
        return this.pendingMinigameTasks < 1 && this.normalTasksSinceMinigame >= this.nextMinigameAfter;
    }
    public boolean dispatchRotationTask(ServerPlayer sp, ServerLevel serverLevel) {
        if (!dispatchMinigameTask(sp, serverLevel)) { return false; }
        this.normalTasksSinceMinigame = 0;
        this.nextMinigameAfter = rollNextMinigameAfter(sp);
        return true;
    }
    private void rollNextMinigameAfterIfNeeded(ServerPlayer sp) {
        if (this.nextMinigameAfter <= 0) { this.nextMinigameAfter = rollNextMinigameAfter(sp); }
    }
    private static int rollNextMinigameAfter(ServerPlayer sp) {
        int min = io.wifi.starrailexpress.game.GameConstants.MINIGAME_ROTATION_MIN_NORMAL_TASKS;
        int max = io.wifi.starrailexpress.game.GameConstants.MINIGAME_ROTATION_MAX_NORMAL_TASKS;
        return min + sp.getRandom().nextInt(Math.max(1, max - min + 1));
    }
    private void refreshSabotageTask(ServerLevel serverLevel, ServerPlayer sp) {
        var areas = AreasWorldComponent.KEY.get(serverLevel);
        var role = SREGameWorldComponent.KEY.get(serverLevel).getRole(sp);
        boolean canUseSabotage = role != null && (role.isKiller() || role.canUseSabotage());
        if (!canUseSabotage || areas.sabotageMinigameIds.isEmpty()) {
            clearSabotageTaskIfPresent();
            return;
        }
        List<String> ids = getAvailableSabotageMinigameIds(serverLevel, areas.sabotageMinigameIds);
        if (ids.isEmpty()) {
            clearSabotageTaskIfPresent();
            return;
        }
        if (hasSabotageTask() && ids.contains(this.sabotageMinigameId)) { return; }
        this.sabotageMinigameId = ids.get(sp.getRandom().nextInt(ids.size()));
        this.sync();
    }
    private List<String> getAvailableSabotageMinigameIds(ServerLevel serverLevel, Set<String> configuredIds) {
        HashSet<String> ids = new HashSet<>();
        if (GameUtils.taskBlocks == null || GameUtils.taskBlocks.isEmpty()) { return new ArrayList<>(ids); }
        long now = serverLevel.getGameTime();
        for (Map.Entry<BlockPos, Integer> entry : GameUtils.taskBlocks.entrySet()) {
            int type = entry.getValue();
            if (type != 14 && type != 15) { continue; }
            if (!(serverLevel.getBlockEntity(entry.getKey()) instanceof MinigameQuestBlockEntity questBe)
                    || !questBe.isSabotageTrigger() || questBe.isSabotageOnCooldown(now)) { continue; }
            String minigameId = questBe.getMinigameId();
            if (minigameId != null && !minigameId.isEmpty() && configuredIds.contains(minigameId)) { ids.add(minigameId); }
        }
        return new ArrayList<>(ids);
    }
    private void clearSabotageTaskIfPresent() {
        if (this.sabotageMinigameId != null) {
            this.sabotageMinigameId = null;
            this.sync();
        }
    }
    public void beginQuestSession(ServerPlayer sp, BlockPos pos, String minigameId, boolean sabotage) {
        if (sp == null || pos == null || minigameId == null || minigameId.isEmpty()) { return; }
        this.activeSessionPos = pos.immutable();
        this.activeSessionMinigameId = minigameId;
        this.activeSessionSabotage = sabotage;
        this.activeSessionOpenedAt = sp.level().getGameTime();
        this.activeSessionTaskGeneration = this.taskGeneration;
    }
    public void clearActiveSession() {
        this.activeSessionPos = null;
        this.activeSessionMinigameId = null;
        this.activeSessionSabotage = false;
        this.activeSessionOpenedAt = -1L;
        this.activeSessionTaskGeneration = -1L;
    }
    public boolean hasMatchingActiveSession(ServerPlayer sp, BlockPos pos, String blockMinigameId, boolean sabotage) {
        if (sp == null || pos == null || blockMinigameId == null || blockMinigameId.isEmpty()) { return false; }
        if (this.activeSessionPos == null || !this.activeSessionPos.equals(pos)) { return false; }
        if (this.activeSessionSabotage != sabotage || !blockMinigameId.equals(this.activeSessionMinigameId)) { return false; }
        double distSq = sp.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        if (distSq > MAX_COMPLETION_DISTANCE_SQ) { return false; }
        long elapsed = sp.level().getGameTime() - this.activeSessionOpenedAt;
        if (elapsed < 0L || elapsed > MAX_SESSION_TICKS) { return false; }
        boolean running = sp.level() instanceof ServerLevel sl && SREGameWorldComponent.KEY.get(sl).isRunning();
        if (running) {
            if (elapsed < MIN_COMPLETION_TICKS) { return false; }
            if (!sabotage && this.activeSessionTaskGeneration != this.taskGeneration) { return false; }
        }
        return true;
    }
    public boolean consumeActiveSession(ServerPlayer sp, BlockPos pos, String blockMinigameId, boolean sabotage) {
        if (!hasMatchingActiveSession(sp, pos, blockMinigameId, sabotage)) { return false; }
        clearActiveSession();
        return true;
    }
    public boolean onMinigameBlockCompleted(ServerPlayer sp, BlockPos pos, int reward, String blockMinigameId) {
        if (sp == null || pos == null || !(sp.level() instanceof ServerLevel serverLevel)) { return false; }
        if (!SREGameWorldComponent.KEY.get(serverLevel).isRunning()) { return false; }
        if (!AreasWorldComponent.KEY.get(serverLevel).areasSettings.minigameQuestEnabled) { return false; }
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp)) { return false; }
        if (this.pendingMinigameTasks <= 0) { return false; }
        if (this.targetMinigameId != null && !this.targetMinigameId.isEmpty() && !this.targetMinigameId.equals(blockMinigameId)) {
            return false;
        }
        if (this.taskGeneration > 0L && this.lastSettledTaskGeneration == this.taskGeneration) { return false; }
        if (!consumeActiveSession(sp, pos, blockMinigameId, false)) { return false; }
        this.lastSettledTaskGeneration = this.taskGeneration;
        this.pendingMinigameTasks--;
        this.targetMinigameId = null;
        addTokens(reward);
        if (!io.wifi.starrailexpress.api.RoleMethodDispatcher.awardAliveKillersForMinigame(sp)
                && isRotationModeActive(serverLevel)) {
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
            if (shop != null) {
                shop.award(SREConfig.instance().minigameRotationCoinBonus, LedgerCategory.MINIGAME_REWARD);
            }
        }
        this.sync();
        QuestEvents.AFTER_MINIGAME.invoker().complete(sp, pos, reward, blockMinigameId);
        return true;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("Tokens", this.tokens);
        tag.putInt("Pending", this.pendingMinigameTasks);
        if (this.targetMinigameId != null) { tag.putString("TargetMinigameId", this.targetMinigameId); }
        if (this.sabotageMinigameId != null) { tag.putString("SabotageMinigameId", this.sabotageMinigameId); }
        long[] keys = new long[this.blockCooldownUntil.size()];
        long[] until = new long[this.blockCooldownUntil.size()];
        int i = 0;
        for (Map.Entry<Long, Long> e : this.blockCooldownUntil.entrySet()) {
            keys[i] = e.getKey();
            until[i] = e.getValue();
            i++;
        }
        tag.putLongArray("CdKeys", keys);
        tag.putLongArray("CdUntil", until);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.tokens = tag.getInt("Tokens");
        this.pendingMinigameTasks = tag.getInt("Pending");
        this.targetMinigameId = tag.contains("TargetMinigameId") ? tag.getString("TargetMinigameId") : null;
        if (this.targetMinigameId != null && this.targetMinigameId.isEmpty()) { this.targetMinigameId = null; }
        this.sabotageMinigameId = tag.contains("SabotageMinigameId") ? tag.getString("SabotageMinigameId") : null;
        if (this.sabotageMinigameId != null && this.sabotageMinigameId.isEmpty()) { this.sabotageMinigameId = null; }
        this.blockCooldownUntil.clear();
        long[] keys = tag.getLongArray("CdKeys");
        long[] until = tag.getLongArray("CdUntil");
        int n = Math.min(keys.length, until.length);
        for (int i = 0; i < n; i++) { this.blockCooldownUntil.put(keys[i], until[i]); }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
