// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.block_entity;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import com.mojang.datafixers.util.Pair;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMBlockEntities;
import io.wifi.starrailexpress.network.EntityInteractionBlockServerNetwork;
import io.wifi.starrailexpress.network.packet.CustomNarratorPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
public class EntityInteractionBlockEntity extends BlockEntity {
    public static final double MAX_RANGE = 100.0;
    private static final EnumSet<ActionType> PLAYER_ACTION_TYPES = EnumSet.of(
            ActionType.POISON, ActionType.CURE_POISON, ActionType.SET_SHIELD, ActionType.DAMAGE_DEATH, ActionType.FORCE_KILL,
            ActionType.MOOD_CHANGE, ActionType.CHANGE_ROLE, ActionType.CHANGE_TASK, ActionType.PSYCHO_MODE,
            ActionType.COIN_CHANGE, ActionType.GIVE_EFFECT, ActionType.SHOW_TITLE, ActionType.ITEM_COOLDOWN,
            ActionType.SET_MOOD, ActionType.CURE_PSYCHO, ActionType.CLEAR_TASKS, ActionType.COMPLETE_TASK,
            ActionType.ADD_CUSTOM_TASK, ActionType.ADD_EXTRA_TASK, ActionType.COMPLETE_CUSTOM_TASK,
            ActionType.NARRATOR, ActionType.INFECT, ActionType.ADD_MODIFIER, ActionType.REMOVE_MODIFIER,
            ActionType.SEND_WELCOME, ActionType.SET_TIMED_SHIELD, ActionType.SET_WEAK_SHIELD, ActionType.TRIGGER_FAKE_POISON);
    private static final AtomicLong STAT_TICK_EVALUATIONS = new AtomicLong();
    private static final AtomicLong STAT_SKIPPED_PRECHECK = new AtomicLong();
    private static final AtomicLong STAT_NARROWED_SEARCHES = new AtomicLong();
    private static final AtomicLong STAT_FULL_RANGE_SEARCHES = new AtomicLong();
    private static final AtomicLong STAT_CANDIDATE_CHECKS = new AtomicLong();
    private static final AtomicLong STAT_ENTITY_COUNT_QUERIES = new AtomicLong();
    private static final AtomicLong STAT_REUSED_GLOBAL_CHECKS = new AtomicLong();
    private static final AtomicLong STAT_MID_TICK_EXPANSIONS = new AtomicLong();

    public record DiagnosticsSnapshot(
            long tickEvaluations,
            long skippedPrecheckCount,
            long narrowedSearchCount,
            long fullRangeSearchCount,
            long candidateChecks,
            long entityCountQueries,
            long reusedGlobalCheckCount,
            long midTickExpansions) {}

    public static DiagnosticsSnapshot getDiagnosticsSnapshot() {
        return new DiagnosticsSnapshot(
                STAT_TICK_EVALUATIONS.get(),
                STAT_SKIPPED_PRECHECK.get(),
                STAT_NARROWED_SEARCHES.get(),
                STAT_FULL_RANGE_SEARCHES.get(),
                STAT_CANDIDATE_CHECKS.get(),
                STAT_ENTITY_COUNT_QUERIES.get(),
                STAT_REUSED_GLOBAL_CHECKS.get(),
                STAT_MID_TICK_EXPANSIONS.get());
    }

    public static void resetDiagnostics() {
        STAT_TICK_EVALUATIONS.set(0L);
        STAT_SKIPPED_PRECHECK.set(0L);
        STAT_NARROWED_SEARCHES.set(0L);
        STAT_FULL_RANGE_SEARCHES.set(0L);
        STAT_CANDIDATE_CHECKS.set(0L);
        STAT_ENTITY_COUNT_QUERIES.set(0L);
        STAT_REUSED_GLOBAL_CHECKS.set(0L);
        STAT_MID_TICK_EXPANSIONS.set(0L);
    }
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger> mapBlockCount = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.Set<BlockPos>> mapInstances = new java.util.concurrent.ConcurrentHashMap<>();
    private boolean tracked = false;
    private static String getMapKey(net.minecraft.world.level.Level level) {
        var areas = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(level);
        return areas != null && areas.mapName != null ? areas.mapName : "";
    }
    public static int getCountForMap(net.minecraft.world.level.Level level) {
        String key = getMapKey(level);
        if (key.isEmpty())
            return 0;
        var counter = mapBlockCount.get(key);
        return counter != null ? counter.get() : 0;
    }
    private void tryTrack() {
        if (!tracked && level != null && !level.isClientSide) {
            tracked = true;
            String key = getMapKey(level);
            if (!key.isEmpty()) {
                mapBlockCount.computeIfAbsent(key, k -> new java.util.concurrent.atomic.AtomicInteger(0)).incrementAndGet();
            }
            mapInstances.computeIfAbsent(key, k -> java.util.concurrent.ConcurrentHashMap.newKeySet()).add(worldPosition);
        }
    }
    @Override public void setRemoved() {
        super.setRemoved();
        if (tracked) {
            tracked = false;
            if (level != null && !level.isClientSide) {
                String key = getMapKey(level);
                if (!key.isEmpty()) {
                    var counter = mapBlockCount.get(key);
                    if (counter != null) { counter.decrementAndGet(); }
                }
                var set = mapInstances.get(key);
                if (set != null) { set.remove(worldPosition); }
            }
        }
    }
    private List<TriggerCondition> conditions = new ArrayList<>();
    private List<TriggerAction> actions = new ArrayList<>();
    private int cooldownTicks = 40;
    private final Map<UUID, Long> lastTriggerTime = new HashMap<>();
    private int timerTick = 0;
    private boolean receivedRedstoneSignal = false;
    private boolean isOutputtingRedstone = false;
    private int redstoneOutputStrength = 15;
    private boolean collisionEnabled = false;
    private int collisionRemainingTicks = 0;
    private boolean isTeleportPoint = false;
    private int teleportPointId = -1;
    private int blockCooldownTicks = 0;
    private int blockCooldownEndGameTime = 0;
    private final Map<UUID, Pair<Boolean, Long>> playerClicks = new HashMap<>();
    private final Set<String> triggeredClicks = new HashSet<>();
    public EntityInteractionBlockEntity(BlockPos pos, BlockState state) {
        super(TMMBlockEntities.ENTITY_INTERACTION_BLOCK, pos, state);
    }
    public void addCondition(TriggerCondition condition) {
        conditions.add(condition);
        setChanged();
    }
    private String replaceRelativeCoordinates(String command, BlockPos blockPos) {
        int blockX = blockPos.getX();
        int blockY = blockPos.getY();
        int blockZ = blockPos.getZ();
        StringBuilder result = new StringBuilder();
        int i = 0;
        while (i < command.length()) {
            char c = command.charAt(i);
            if (c == '~') {
                int start = i;
                i++;
                boolean hasNumber = false;
                StringBuilder number = new StringBuilder();
                while (i < command.length()) {
                    char next = command.charAt(i);
                    if ((next >= '0' && next <= '9') || next == '.' || next == '-' || next == '+') {
                        hasNumber = true;
                        number.append(next);
                        i++;
                    } else { break; }
                }
                if (hasNumber) {
                    try {
                        double offset = Double.parseDouble(number.toString());
                        int coord = (int) (blockX + offset);
                        result.append(coord);
                    } catch (NumberFormatException e) { result.append(command, start, i); }
                } else { result.append(blockX); }
            } else {
                result.append(c);
                i++;
            }
        }
        return result.toString();
    }
    public void removeCondition(int index) {
        if (index >= 0 && index < conditions.size()) {
            conditions.remove(index);
            setChanged();
        }
    }
    public void addAction(TriggerAction action) {
        actions.add(action);
        setChanged();
    }
    public void removeAction(int index) {
        if (index >= 0 && index < actions.size()) {
            actions.remove(index);
            setChanged();
        }
    }
    public void setCooldownTicks(int ticks) {
        this.cooldownTicks = ticks;
        setChanged();
    }
    public int getCooldownTicks() { return cooldownTicks; }
    public List<TriggerCondition> getConditions() { return conditions; }
    public List<TriggerAction> getActions() { return actions; }
    public void openUI(ServerPlayer player) {
        EntityInteractionBlockServerNetwork.sendOpenUI(player, this.worldPosition, this);
    }
    public void recordPlayerClick(ServerPlayer player, boolean isLeftClick) {
        playerClicks.put(player.getUUID(), Pair.of(isLeftClick, player.level().getGameTime()));
        setChanged();
    }
    private boolean checkPlayerClickCondition(ServerPlayer player, boolean requireLeftClick) {
        UUID playerId = player.getUUID();
        Pair<Boolean, Long> clickData = playerClicks.get(playerId);
        if (clickData == null) { return false; }
        boolean clickedLeft = clickData.getFirst();
        long clickTime = clickData.getSecond();
        long currentTime = player.level().getGameTime();
        if (currentTime - clickTime > 200) {
            playerClicks.remove(playerId);
            return false;
        }
        return clickedLeft == requireLeftClick;
    }
    boolean hasAnyValidRightClick(long currentWorldGameTime, boolean triggerOnce) {
        if (playerClicks.isEmpty()) { return false; }
        boolean found = false;
        Iterator<Map.Entry<UUID, Pair<Boolean, Long>>> it = playerClicks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pair<Boolean, Long>> entry = it.next();
            Pair<Boolean, Long> clickData = entry.getValue();
            long clickTime = clickData.getSecond();
            if (currentWorldGameTime - clickTime > 200) {
                it.remove();
                continue;
            }
            if (!clickData.getFirst()) {
                if (!triggerOnce || !triggeredClicks.contains(entry.getKey().toString() + ":" + clickTime)) {
                    found = true;
                }
            }
        }
        return found;
    }
    private boolean checkTeamMatch(ServerPlayer player, ServerLevel world, TeamType targetTeamType) {
        if (targetTeamType == TeamType.ALL) { return true; }
        SRERoleWorldComponent roles = SRERoleWorldComponent.KEY.get(world);
        SRERole role = roles.getRole(player);
        if (role == null) { return false; }
        boolean result = switch (targetTeamType) {
            case CIVILIAN -> role.isInnocent() && !role.isVigilanteTeam();
            case SHERIFF -> role.isVigilanteTeam();
            case NEUTRAL -> role.isNeutrals() || (!role.isInnocent() && !role.canUseKiller());
            case NEUTRAL_KILLER -> role.isNeutrals() && role.isNeutralForKiller();
            case NEUTRAL_SPECIAL -> role.isNeutrals() && !role.isNeutralForKiller();
            case KILLER -> role.canUseKiller() && !role.isInnocent();
            default -> true;
        };
        return result;
    }
    public boolean isTeleportPoint() { return isTeleportPoint; }
    public int getTeleportPointId() { return teleportPointId; }
    private boolean isTaskMarker = false;
    private int taskMarkerColor = 0xFFFFFF;
    private TaskHighlightCondition taskHighlightCondition = TaskHighlightCondition.NONE;
    private String taskHighlightTaskType = "*";
    private String taskHighlightCustomTaskId = "";
    private int taskInstinctId = 100;
    public boolean isTaskMarker() { return isTaskMarker; }
    public int getTaskMarkerColor() { return taskMarkerColor; }
    public TaskHighlightCondition getTaskHighlightCondition() { return taskHighlightCondition; }
    public String getTaskHighlightTaskType() { return taskHighlightTaskType; }
    public String getTaskHighlightCustomTaskId() { return taskHighlightCustomTaskId; }
    public int getTaskInstinctId() { return taskInstinctId; }
    public void setTaskMarker(boolean taskMarker) {
        this.isTaskMarker = taskMarker;
        setChanged();
    }
    public void setTaskMarkerColor(int color) {
        this.taskMarkerColor = color;
        setChanged();
    }
    public void setTaskHighlightCondition(TaskHighlightCondition condition) {
        this.taskHighlightCondition = condition;
        setChanged();
    }
    public void setTaskHighlightTaskType(String taskType) {
        this.taskHighlightTaskType = taskType != null ? taskType : "*";
        setChanged();
    }
    public void setTaskHighlightCustomTaskId(String customTaskId) {
        this.taskHighlightCustomTaskId = customTaskId != null ? customTaskId : "";
        setChanged();
    }
    public void setTaskInstinctId(int id) {
        this.taskInstinctId = id;
        setChanged();
    }
    public enum TaskHighlightCondition {
        NONE, ALWAYS, NORMAL_TASK, CUSTOM_TASK
    }
    public boolean isInCooldown(long currentGameTime) {
        if (blockCooldownEndGameTime > 0 && currentGameTime > blockCooldownEndGameTime) {
            blockCooldownEndGameTime = 0;
            blockCooldownTicks = 0;
            setChanged();
        }
        return blockCooldownEndGameTime > 0 && currentGameTime <= blockCooldownEndGameTime;
    }
    public void setBlockCooldown(int seconds, long currentGameTime) {
        this.blockCooldownTicks = Math.max(0, seconds) * 20;
        if (this.blockCooldownTicks > 0) {
            this.blockCooldownEndGameTime = (int) (currentGameTime + this.blockCooldownTicks);
        } else { this.blockCooldownEndGameTime = 0; }
        setChanged();
    }
    public void setBlockCooldown(int seconds) { this.blockCooldownTicks = Math.max(0, seconds) * 20; }
    public void resetBlockCooldown() {
        this.blockCooldownTicks = 0;
        this.blockCooldownEndGameTime = 0;
        setChanged();
    }
    public void resetAllCooldowns() {
        this.lastTriggerTime.clear();
        this.blockCooldownTicks = 0;
        this.blockCooldownEndGameTime = 0;
        this.playerClicks.clear();
        this.triggeredClicks.clear();
        setChanged();
    }
    public void setReceivedRedstoneSignal(boolean received) { this.receivedRedstoneSignal = received; }
    public boolean isReceivedRedstoneSignal() { return receivedRedstoneSignal; }
    public boolean isOutputtingRedstone() { return isOutputtingRedstone; }
    public int getRedstoneOutputStrength() { return redstoneOutputStrength; }
    public void setRedstoneOutput(boolean outputting, int strength) {
        this.isOutputtingRedstone = outputting;
        this.redstoneOutputStrength = Math.max(0, Math.min(15, strength));
    }
    public void updateFromServer(List<TriggerCondition> newConditions, List<TriggerAction> newActions, int newCooldown) {
        this.conditions = new ArrayList<>(newConditions);
        this.actions = new ArrayList<>(newActions);
        this.cooldownTicks = newCooldown;
        setChanged();
    }
    private static SREPlayerTaskComponent.TrainTask createTaskByType(SREPlayerTaskComponent.Task taskType) {
        return switch (taskType) {
            case SLEEP ->
                new SREPlayerTaskComponent.SleepTask(io.wifi.starrailexpress.game.GameConstants.SLEEP_TASK_DURATION);
            case OUTSIDE -> new SREPlayerTaskComponent.OutsideTask(
                    io.wifi.starrailexpress.game.GameConstants.OUTSIDE_TASK_DURATION);
            case RAED_BOOK -> new SREPlayerTaskComponent.ReadBookTask(
                    io.wifi.starrailexpress.game.GameConstants.READ_BOOK_TASK_DURATION);
            case EAT -> new SREPlayerTaskComponent.EatTask();
            case DRINK -> new SREPlayerTaskComponent.DrinkTask();
            case EXERCISE -> new SREPlayerTaskComponent.ExerciseTask(
                    io.wifi.starrailexpress.game.GameConstants.EXERCISE_TASK_DURATION);
            case MEDITATE -> new SREPlayerTaskComponent.MeditateTask(
                    io.wifi.starrailexpress.game.GameConstants.MEDITATE_TASK_DURATION);
            case BATHE ->
                new SREPlayerTaskComponent.BatheTask(io.wifi.starrailexpress.game.GameConstants.BATHE_TASK_DURATION);
            case NOTE_BLOCK -> new SREPlayerTaskComponent.NoteBlockTask(
                    io.wifi.starrailexpress.game.GameConstants.NOTE_BLOCK_TASK_CLICK_COUNTS);
            case TOILET ->
                new SREPlayerTaskComponent.ToiletTask(io.wifi.starrailexpress.game.GameConstants.TOILET_TASK_DURATION);
            case CHAIR ->
                new SREPlayerTaskComponent.ChairTask(io.wifi.starrailexpress.game.GameConstants.CHAIR_TASK_DURATION);
            case BREATHE -> new SREPlayerTaskComponent.BreatheTask(
                    io.wifi.starrailexpress.game.GameConstants.BREATHE_TASK_DURATION);
            default -> null;
        };
    }
    private static final class TickEvalCache implements EntityInteractionQueryPlanner.WorldSnapshot {
        private final ServerLevel world;
        private final EntityInteractionBlockEntity entity;
        private final long worldGameTime;
        private final byte[] conditionResults;
        private int alivePlayers = -1;
        private SREGameWorldComponent gameWorld;
        private SREWorldBlackoutComponent blackout;
        private SREMonitorWorldComponent monitor;

        TickEvalCache(ServerLevel world, EntityInteractionBlockEntity entity, int conditionCount) {
            this.world = world;
            this.entity = entity;
            this.worldGameTime = world.getGameTime();
            this.conditionResults = conditionCount > 0 ? new byte[conditionCount] : null;
        }

        void invalidateMutableWorldState(List<TriggerCondition> conditions) {
            alivePlayers = -1;
            if (conditionResults == null) { return; }
            for (int i = 0, n = Math.min(conditionResults.length, conditions.size()); i < n; i++) {
                ConditionType type = conditions.get(i).type;
                if (type != ConditionType.TIMER && type != ConditionType.TIME_ANCHOR && type != ConditionType.ELAPSED_TIME) {
                    conditionResults[i] = 0;
                }
            }
        }

        byte getCachedResult(int index) {
            return conditionResults != null && index >= 0 && index < conditionResults.length ? conditionResults[index] : 0;
        }

        void setCachedResult(int index, boolean value) {
            if (conditionResults != null && index >= 0 && index < conditionResults.length) {
                conditionResults[index] = value ? (byte) 2 : (byte) 1;
            }
        }

        @Override public boolean isGameRunning() {
            if (gameWorld == null) { gameWorld = SREGameWorldComponent.KEY.get(world); }
            return gameWorld.isRunning();
        }

        @Override public int getPsychosActive() {
            if (gameWorld == null) { gameWorld = SREGameWorldComponent.KEY.get(world); }
            return gameWorld.getPsychosActive();
        }

        @Override public boolean isBlackoutActive() {
            if (blackout == null) { blackout = SREWorldBlackoutComponent.KEY.get(world); }
            return blackout.isBlackoutActive();
        }

        @Override public boolean isMonitorBroken() {
            if (monitor == null) { monitor = SREMonitorWorldComponent.KEY.get(world); }
            return monitor.isBroken();
        }

        @Override public long getDayTime() { return world.getDayTime(); }

        @Override public int getPlayerCount() { return world.players().size(); }

        @Override public int getAlivePlayerCount() {
            if (alivePlayers < 0) {
                List<ServerPlayer> players = world.players();
                int count = 0;
                for (int i = 0, n = players.size(); i < n; i++) {
                    if (GameUtils.isPlayerAliveAndSurvival(players.get(i))) { count++; }
                }
                alivePlayers = count;
            }
            return alivePlayers;
        }

        @Override public boolean hasAnyValidRightClick(boolean triggerOnce) {
            return entity.hasAnyValidRightClick(worldGameTime, triggerOnce);
        }

        @Override public boolean isReceivedRedstoneSignal() {
            return entity.receivedRedstoneSignal;
        }
    }

    private boolean hasProbabilityCondition() {
        for (int i = 0; i < conditions.size(); i++) {
            if (conditions.get(i).type == ConditionType.PROBABILITY) return true;
        }
        return false;
    }

    private static List<ServerPlayer> collectPlayersInBox(ServerLevel world, AABB box) {
        // Empty and single-player hits need no section walk. For multiple candidates only
        // the entity index knows the encounter order after players leave/re-enter a section.
        ServerPlayer first = null;
        List<ServerPlayer> players = world.players();
        for (int i = 0, n = players.size(); i < n; i++) {
            ServerPlayer candidate = players.get(i);
            if (!box.intersects(candidate.getBoundingBox()) || !EntitySelector.NO_SPECTATORS.test(candidate)) continue;
            if (first != null) return world.getEntitiesOfClass(ServerPlayer.class, box);
            first = candidate;
        }
        return first != null ? List.of(first) : List.of();
    }

    public static void tick(Level world, BlockPos pos, BlockState state, EntityInteractionBlockEntity entity) {
        if (world.isClientSide)
            return;
        if (!(world instanceof ServerLevel serverWorld))
            return;
        entity.tryTrack();
        SREGameTimeComponent timeComponent = SREGameTimeComponent.KEY.get(world);
        long elapsedGameTime = timeComponent.getResetTime() - timeComponent.getTime();
        long remainingTime = timeComponent.getTime();
        if (entity.collisionEnabled) {
            if (entity.collisionRemainingTicks > 0) {
                entity.collisionRemainingTicks--;
            } else if (entity.collisionRemainingTicks == 0) { entity.collisionEnabled = false; }
        }
        entity.isOutputtingRedstone = false;
        if (entity.isInCooldown(elapsedGameTime)) { return; }
        entity.timerTick++;
        STAT_TICK_EVALUATIONS.incrementAndGet();
        List<ServerPlayer> worldPlayers = serverWorld.players();
        if (entity.conditions.isEmpty() || worldPlayers.isEmpty()) {
            STAT_SKIPPED_PRECHECK.incrementAndGet();
            return;
        }
        TickEvalCache tickCache = new TickEvalCache(serverWorld, entity, entity.conditions.size());
        EntityInteractionQueryPlanner.Plan plan = EntityInteractionQueryPlanner.planTick(
                entity.conditions, elapsedGameTime, remainingTime, entity.timerTick, MAX_RANGE, tickCache,
                tickCache.conditionResults);
        // checkConditions evaluates every operand. Skipping even a non-matching player
        // would assign its random roll to the next player (or to a different block).
        boolean preserveRolls = plan.trueRange() < MAX_RANGE && entity.hasProbabilityCondition();
        if (!preserveRolls && !plan.canTriggerAnyPlayer()) {
            STAT_SKIPPED_PRECHECK.incrementAndGet();
            return;
        }
        boolean narrowed = !preserveRolls && plan.isNarrowed(MAX_RANGE);
        if (narrowed) {
            STAT_NARROWED_SEARCHES.incrementAndGet();
        } else {
            STAT_FULL_RANGE_SEARCHES.incrementAndGet();
        }
        AABB searchBox = new AABB(pos).inflate(narrowed ? plan.trueRange() : MAX_RANGE);
        List<ServerPlayer> playersInRange = collectPlayersInBox(serverWorld, searchBox);
        if (playersInRange.isEmpty()) { return; }
        boolean mayNeedMidTickExpansion = narrowed
                && EntityInteractionQueryPlanner.actionsRequireMidTickExpansion(
                        entity.actions, plan.hasMutableWorldCondition());
        boolean expandedToFullRange = false;
        boolean anyPlayerTriggered = false;
        for (int idx = 0; idx < playersInRange.size(); idx++) {
            ServerPlayer player = playersInRange.get(idx);
            STAT_CANDIDATE_CHECKS.incrementAndGet();
            if (entity.checkConditions(player, serverWorld, pos, elapsedGameTime, remainingTime, entity.timerTick, tickCache)) {
                long lastTrigger = entity.lastTriggerTime.getOrDefault(player.getUUID(), 0L);
                if (elapsedGameTime - lastTrigger >= entity.cooldownTicks) {
                    if (mayNeedMidTickExpansion && !expandedToFullRange && worldPlayers.size() > playersInRange.size()) {
                        List<ServerPlayer> fullCandidates = collectPlayersInBox(serverWorld, new AABB(pos).inflate(MAX_RANGE));
                        int fullIdx = fullCandidates.indexOf(player);
                        if (fullIdx >= 0) {
                            playersInRange = fullCandidates;
                            idx = fullIdx;
                            expandedToFullRange = true;
                            STAT_MID_TICK_EXPANSIONS.incrementAndGet();
                        }
                    }
                    anyPlayerTriggered = true;
                    if (plan.hasClickBlockTriggerOnce()) { entity.markClickAsTriggered(player); }
                    entity.executeActions(player, serverWorld, pos, elapsedGameTime);
                    tickCache.invalidateMutableWorldState(entity.conditions);
                    entity.lastTriggerTime.put(player.getUUID(), elapsedGameTime);
                }
            }
        }
        if (anyPlayerTriggered && entity.isOutputtingRedstone) {
            serverWorld.updateNeighborsAt(pos, state.getBlock());
            serverWorld.updateNeighbourForOutputSignal(pos, state.getBlock());
        }
    }
    public static void onPlayerDeath(ServerLevel world, ServerPlayer victim,
            net.minecraft.resources.ResourceLocation deathReason) {
        if (world == null || victim == null)
            return;
        String key = getMapKey(world);
        if (key.isEmpty())
            return;
        var set = mapInstances.get(key);
        if (set == null || set.isEmpty())
            return;
        for (BlockPos pos : set) {
            if (world.getBlockEntity(pos) instanceof EntityInteractionBlockEntity entity) {
                if (entity.isRemoved())
                    continue;
                entity.handleDeathTrigger(victim, world, pos, deathReason);
            }
        }
    }
    private void handleDeathTrigger(ServerPlayer player, ServerLevel world, BlockPos pos,
            net.minecraft.resources.ResourceLocation deathReason) {
        if (conditions.isEmpty())
            return;
        long currentGameTime;
        long remainingGameTime;
        try {
            var timeComponent = SREGameTimeComponent.KEY.get(world);
            currentGameTime = timeComponent.getResetTime() - timeComponent.getTime();
            remainingGameTime = timeComponent.getTime();
        } catch (Exception e) { return; }
        if (isInCooldown(currentGameTime))
            return;
        long lastTrigger = lastTriggerTime.getOrDefault(player.getUUID(), 0L);
        if (currentGameTime - lastTrigger < cooldownTicks)
            return;
        boolean triggered = checkConditionsForDeath(player, world, pos, deathReason, currentGameTime, remainingGameTime, 0);
        if (triggered) {
            executeActions(player, world, pos, currentGameTime);
            lastTriggerTime.put(player.getUUID(), currentGameTime);
        }
    }
    private boolean checkConditionsForDeath(ServerPlayer player, ServerLevel world, BlockPos pos,
            net.minecraft.resources.ResourceLocation deathReason, long elapsedGameTime, long remainingGameTime, int timerTick) {
        if (conditions.isEmpty())
            return false;
        if (conditions.size() == 1) {
            return checkSingleConditionForDeath(conditions.get(0), player, world, pos, deathReason, elapsedGameTime,
                    remainingGameTime, timerTick);
        }
        boolean result = checkSingleConditionForDeath(conditions.get(0), player, world, pos, deathReason,
                elapsedGameTime, remainingGameTime, timerTick);
        for (int i = 1; i < conditions.size(); i++) {
            TriggerCondition currentCondition = conditions.get(i);
            TriggerCondition previousCondition = conditions.get(i - 1);
            boolean currentResult = checkSingleConditionForDeath(currentCondition, player, world, pos, deathReason,
                    elapsedGameTime, remainingGameTime, timerTick);
            LogicOperator operator = previousCondition.logicOperator != null ? previousCondition.logicOperator
                    : LogicOperator.AND;
            result = switch (operator) {
                case AND -> result && currentResult;
                case OR -> result || currentResult;
                case NAND -> !(result && currentResult);
                case NOR -> !(result || currentResult);
            };
        }
        return result;
    }
    private boolean checkSingleConditionForDeath(TriggerCondition condition, ServerPlayer player, ServerLevel world,
            BlockPos pos, net.minecraft.resources.ResourceLocation deathReason, long elapsedGameTime,
            long remainingGameTime, int timerTick) {
        if (condition.type == ConditionType.DEATH) {
            String requiredReason = condition.stringValue;
            return requiredReason == null || requiredReason.isEmpty() || requiredReason.equals("*")
                    || requiredReason.equals(deathReason.toString()) || requiredReason.equals(deathReason.getPath());
        }
        return checkSingleCondition(condition, player, world, pos, elapsedGameTime, remainingGameTime, timerTick);
    }
    private boolean checkConditions(ServerPlayer player, ServerLevel world, BlockPos pos, long elapsedGameTime,
            long remainingGameTime, int timerTick, @Nullable TickEvalCache tickCache) {
        if (conditions.isEmpty())
            return false;
        if (conditions.size() == 1) {
            return checkSingleCondition(conditions.get(0), 0, player, world, pos, elapsedGameTime, remainingGameTime, timerTick, tickCache);
        }
        boolean result = checkSingleCondition(conditions.get(0), 0, player, world, pos, elapsedGameTime, remainingGameTime,
                timerTick, tickCache);
        for (int i = 1; i < conditions.size(); i++) {
            TriggerCondition currentCondition = conditions.get(i);
            TriggerCondition previousCondition = conditions.get(i - 1);
            boolean currentResult = checkSingleCondition(currentCondition, i, player, world, pos, elapsedGameTime,
                    remainingGameTime, timerTick, tickCache);
            LogicOperator operator = previousCondition.logicOperator != null ? previousCondition.logicOperator
                    : LogicOperator.AND;
            result = switch (operator) {
                case AND -> result && currentResult;
                case OR -> result || currentResult;
                case NAND -> !(result && currentResult);
                case NOR -> !(result || currentResult);
            };
        }
        return result;
    }
    private void markClickAsTriggered(ServerPlayer player) {
        UUID playerId = player.getUUID();
        Pair<Boolean, Long> clickData = playerClicks.get(playerId);
        if (clickData != null) {
            long clickTime = clickData.getSecond();
            String clickKey = playerId.toString() + ":" + clickTime;
            triggeredClicks.add(clickKey);
        }
    }
    private boolean checkSingleCondition(TriggerCondition condition, ServerPlayer player, ServerLevel world,
            BlockPos pos, long elapsedGameTime, long remainingGameTime, int timerTick) {
        return checkSingleCondition(condition, -1, player, world, pos, elapsedGameTime, remainingGameTime, timerTick, null);
    }
    private boolean checkSingleCondition(TriggerCondition condition, int conditionIndex, ServerPlayer player, ServerLevel world,
            BlockPos pos, long elapsedGameTime, long remainingGameTime, int timerTick, @Nullable TickEvalCache tickCache) {
        if (tickCache != null && conditionIndex >= 0 && EntityInteractionQueryPlanner.isCacheableWorldCondition(condition.type)) {
            byte cached = tickCache.getCachedResult(conditionIndex);
            if (cached != 0) {
                STAT_REUSED_GLOBAL_CHECKS.incrementAndGet();
                return cached == 2;
            }
        }
        boolean evaluated = switch (condition.type) {
            case PASS_THROUGH -> {
                AABB blockBox = new AABB(pos);
                yield blockBox.intersects(player.getBoundingBox());
            }
            case TIMER -> {
                int intervalTicks = (int) (condition.value * 20);
                yield intervalTicks > 0 && timerTick % intervalTicks == 0;
            }
            case TIME_ANCHOR -> {
                long remainingSeconds = remainingGameTime / 20;
                long targetSeconds = (long) (condition.value * 60);
                yield EntityInteractionQueryPlanner.compareLongValue(remainingSeconds, targetSeconds, condition.comparison);
            }
            case ELAPSED_TIME -> {
                long elapsedSeconds = elapsedGameTime / 20;
                long targetSeconds = (long) (condition.value * 60);
                yield EntityInteractionQueryPlanner.compareLongValue(elapsedSeconds, targetSeconds, condition.comparison);
            }
            case PROXIMITY_SPHERE -> {
                double distance = player.distanceToSqr(Vec3.atCenterOf(pos));
                yield Math.sqrt(distance) <= condition.value;
            }
            case PROXIMITY_LINE -> {
                double dx = player.getX() - (pos.getX() + 0.5);
                double dy = player.getY() - (pos.getY() + 0.5);
                double dz = player.getZ() - (pos.getZ() + 0.5);
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (distance > condition.value) { yield false; }
                LineDirection direction = condition.lineDirection != null ? condition.lineDirection : LineDirection.ALL;
                if (direction == LineDirection.ALL) { yield true; }
                double absDx = Math.abs(dx);
                double absDy = Math.abs(dy);
                double absDz = Math.abs(dz);
                boolean isVertical = absDy >= absDx && absDy >= absDz;
                boolean isEastWest = absDx > absDz;
                yield switch (direction) {
                    case EAST -> dx > 0 && isEastWest;
                    case WEST -> dx < 0 && isEastWest;
                    case SOUTH -> dz > 0 && !isEastWest;
                    case NORTH -> dz < 0 && !isEastWest;
                    case UP -> dy > 0 && isVertical;
                    case DOWN -> dy < 0 && isVertical;
                    case ALL -> true;
                };
            }
            case HAS_ITEM -> {
                String itemId = condition.stringValue;
                if (itemId == null) { yield false; }
                boolean matched = false;
                var items = player.getInventory().items;
                for (int i = 0, n = items.size(); i < n; i++) {
                    var stack = items.get(i);
                    if (!stack.isEmpty()
                            && stack.getItem().builtInRegistryHolder().key().location().toString().equals(itemId)) {
                        matched = true;
                        break;
                    }
                }
                yield matched;
            }
            case CLICK_BLOCK -> {
                AABB blockBox = new AABB(pos).inflate(2);
                if (!blockBox.contains(player.getBoundingBox().getCenter())) { yield false; }
                boolean clickValid = checkPlayerClickCondition(player, false);
                if (!clickValid) { yield false; }
                if (condition.triggerOnce) {
                    String clickKey = player.getUUID().toString() + ":"
                            + playerClicks.get(player.getUUID()).getSecond();
                    if (triggeredClicks.contains(clickKey)) { yield false; }
                }
                yield true;
            }
            case LOOKING_AT -> {
                Vec3 eyePos = player.getEyePosition(1.0f);
                Vec3 lookVec = player.getViewVector(1.0f);
                Vec3 blockCenter = Vec3.atCenterOf(pos);
                double distanceToBlock = eyePos.distanceTo(blockCenter);
                if (distanceToBlock > condition.value)
                    yield false;
                Vec3 toBlock = blockCenter.subtract(eyePos).normalize();
                double dot = lookVec.dot(toBlock);
                yield dot > 0.95;
            }
            case STANDING_ON_BLOCK -> {
                double radius = condition.value;
                String blockId = condition.stringValue;
                AABB checkBox = new AABB(pos).inflate(radius);
                if (!checkBox.intersects(player.getBoundingBox()))
                    yield false;
                BlockPos standingPos = player.blockPosition().below();
                BlockState standingState = world.getBlockState(standingPos);
                yield standingState.getBlock().builtInRegistryHolder().key().location().toString().equals(blockId);
            }
            case DEATH -> { yield false; }
            case USE_ITEM -> { yield false; }
            case SPEAK -> { yield false; }
            case COIN_AMOUNT -> {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                yield compareValue(shop.balance, condition.value, condition.comparison);
            }
            case ROLE_IS -> {
                SRERoleWorldComponent roles = SRERoleWorldComponent.KEY.get(world);
                var role = roles.getRole(player);
                yield role != null && role.identifier().toString().equals(condition.stringValue);
            }
            case ROLE_TEAM -> {
                SRERoleWorldComponent roles = SRERoleWorldComponent.KEY.get(world);
                var role = roles.getRole(player);
                if (role == null)
                    yield false;
                yield switch (condition.teamType) {
                    case ALL -> true;
                    case CIVILIAN -> role.isInnocent() && !role.isVigilanteTeam();
                    case SHERIFF -> role.isVigilanteTeam();
                    case NEUTRAL -> role.isNeutrals();
                    case NEUTRAL_KILLER -> role.isNeutrals() && role.isNeutralForKiller();
                    case NEUTRAL_SPECIAL -> role.isNeutrals() && !role.isNeutralForKiller();
                    case KILLER -> role.canUseKiller() && !role.isNeutrals() && !role.isNeutralForKiller();
                };
            }
            case HAS_KILLED -> {
                SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(world);
                yield gameWorldComponent.getPlayerKills(player.getUUID()) > 0;
            }
            case PLAYER_COUNT -> {
                int playerCount = world.players().size();
                yield compareValue(playerCount, condition.value, condition.comparison);
            }
            case ALIVE_PLAYERS -> {
                int aliveCount;
                if (tickCache != null) {
                    aliveCount = tickCache.getAlivePlayerCount();
                } else {
                    int count = 0;
                    List<ServerPlayer> players = world.players();
                    for (int i = 0, n = players.size(); i < n; i++) {
                        if (GameUtils.isPlayerAliveAndSurvival(players.get(i))) { count++; }
                    }
                    aliveCount = count;
                }
                yield compareValue(aliveCount, condition.value, condition.comparison);
            }
            case IS_SNEAKING -> player.isCrouching();
            case IS_SPRINTING -> player.isSprinting();
            case HAS_EFFECT -> {
                String effectId = condition.stringValue;
                if (effectId == null) { yield false; }
                boolean matched = false;
                for (var effect : player.getActiveEffects()) {
                    if (effect.getEffect().getRegisteredName().equals(effectId)) {
                        matched = true;
                        break;
                    }
                }
                yield matched;
            }
            case PROBABILITY -> {
                double probability = condition.value / 100.0;
                yield world.getRandom().nextDouble() < probability;
            }
            case WORLD_TIME -> EntityInteractionQueryPlanner.matchWorldTime(world.getDayTime(), condition.worldTimeType);
            case ENTITY_COUNT -> {
                STAT_ENTITY_COUNT_QUERIES.incrementAndGet();
                double radius = condition.value;
                String entityId = condition.stringValue;
                int requiredCount = condition.entityCount;
                boolean checkAny = condition.checkAnyCount;
                AABB checkBox = new AABB(pos).inflate(radius);
                int actualCount = 0;
                for (var entity : world.getEntities(null, checkBox)) {
                    boolean matches = false;
                    if ("*".equals(entityId)) {
                        matches = !(entity instanceof ServerPlayer);
                    } else if ("player".equalsIgnoreCase(entityId)) {
                        matches = entity instanceof ServerPlayer;
                    } else if ("*all".equalsIgnoreCase(entityId)) {
                        matches = true;
                    } else {
                        String id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                                .getKey(entity.getType()).toString();
                        matches = id.equals(entityId);
                    }
                    if (matches) {
                        actualCount++;
                        if (checkAny && actualCount > 0) { yield true; }
                    }
                }
                if (checkAny) {
                    yield actualCount > 0;
                } else { yield compareValue(actualCount, requiredCount, condition.comparison); }
            }
            case MOOD_VALUE -> {
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                float moodValue = mood.getMood();
                yield compareFloatValue(moodValue, condition.value, condition.comparison);
            }
            case IS_PSYCHO -> {
                SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
                yield psycho.getPsychoTicks() > 0;
            }
            case IS_POISONED -> {
                SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
                yield poison.getPoisonTicks() > 0;
            }
            case IS_INFECTED -> {
                InfectedPlayerComponent infected = ModComponents.INFECTED.get(player);
                yield infected != null && infected.infectedTicks > 0;
            }
            case ARMOR_AMOUNT -> {
                SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
                SREWeakArmorPlayerComponent weakArmor = SREWeakArmorPlayerComponent.KEY.get(player);
                int totalShield = armor.getArmor() + weakArmor.getWeakArmor();
                yield compareValue(totalShield, condition.value, condition.comparison);
            }
            case HAS_TASK -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                yield !taskComponent.tasks.isEmpty();
            }
            case TASK_STREAK -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                yield compareValue(taskComponent.taskStreak, condition.value, condition.comparison);
            }
            case GAME_RUNNING -> {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
                yield gameWorld.isRunning();
            }
            case PSYCHOS_ACTIVE -> {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
                yield compareValue(gameWorld.getPsychosActive(), condition.value, condition.comparison);
            }
            case IS_BLACKOUT -> {
                SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(world);
                yield blackout.isBlackoutActive();
            }
            case IS_MONITOR_BROKEN -> {
                SREMonitorWorldComponent monitor = SREMonitorWorldComponent.KEY.get(world);
                yield monitor.isBroken();
            }
            case NEED_TASK_TYPE -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                String requiredTaskType = condition.stringValue;
                if (requiredTaskType == null || requiredTaskType.isEmpty()) { yield false; }
                boolean matched = false;
                for (var task : taskComponent.tasks.values()) {
                    String taskType = task.getType().name().toLowerCase();
                    if (requiredTaskType.equals(taskType) || ("random".equals(requiredTaskType) && taskType != null)) {
                        matched = true;
                        break;
                    }
                }
                yield matched;
            }
            case NEED_CUSTOM_TASK -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                String requiredTaskId = condition.stringValue;
                if (requiredTaskId == null || requiredTaskId.isEmpty()) { yield false; }
                boolean matched = false;
                for (var task : taskComponent.tasks.values()) {
                    if (requiredTaskId.equals(task.getCustomTaskId())) {
                        matched = true;
                        break;
                    }
                }
                yield matched;
            }
            case PLAYER_DAMAGED_BY_PLAYER -> {
                double radius = condition.value;
                AABB checkBox = new AABB(pos).inflate(radius);
                if (!checkBox.contains(player.getBoundingBox().getCenter())) { yield false; }
                yield SREPlayerDamageTrackerComponent.hasPlayerDamage(player, elapsedGameTime);
            }
            case PLAYER_DAMAGED_BY_NON_PLAYER -> {
                double radius = condition.value;
                AABB checkBox = new AABB(pos).inflate(radius);
                if (!checkBox.contains(player.getBoundingBox().getCenter())) { yield false; }
                yield SREPlayerDamageTrackerComponent.hasNonPlayerDamage(player, elapsedGameTime);
            }
            case REDSTONE_SIGNAL -> { yield receivedRedstoneSignal; }
            case HAS_MODIFIER -> {
                String modifierId = condition.stringValue;
                if (modifierId == null || modifierId.isEmpty()) { yield false; }
                WorldModifierComponent modifierComponent = WorldModifierComponent.KEY.get(world);
                ResourceLocation modifierRl = ResourceLocation.parse(modifierId);
                SREModifier targetModifier = null;
                var allModifiers = org.agmas.harpymodloader.modifiers.HMLModifiers.MODIFIERS;
                for (int i = 0, n = allModifiers.size(); i < n; i++) {
                    SREModifier m = allModifiers.get(i);
                    if (m.identifier().equals(modifierRl)) {
                        targetModifier = m;
                        break;
                    }
                }
                if (targetModifier == null) { yield false; }
                yield modifierComponent.isModifier(player.getUUID(), targetModifier);
            }
            case FAKE_POISONED -> {
                SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
                yield poison.fakePoison;
            }
            case HAS_WEAK_ARMOR -> {
                SREWeakArmorPlayerComponent weakArmor = SREWeakArmorPlayerComponent.KEY.get(player);
                yield weakArmor.getWeakArmor() > 0;
            }
        };
        if (tickCache != null && conditionIndex >= 0 && EntityInteractionQueryPlanner.isCacheableWorldCondition(condition.type)) {
            tickCache.setCachedResult(conditionIndex, evaluated);
        }
        return evaluated;
    }
    private static boolean compareFloatValue(float actual, double target, ComparisonType comparison) {
        float targetFloat = (float) target;
        return switch (comparison) {
            case EQUALS -> Math.abs(actual - targetFloat) < 0.001f;
            case GREATER -> actual > targetFloat;
            case LESS -> actual < targetFloat;
            case GREATER_EQUAL -> actual >= targetFloat;
            case LESS_EQUAL -> actual <= targetFloat;
        };
    }
    private static boolean compareValue(int actual, double target, ComparisonType comparison) {
        int targetInt = (int) target;
        return switch (comparison) {
            case EQUALS -> actual == targetInt;
            case GREATER -> actual > targetInt;
            case LESS -> actual < targetInt;
            case GREATER_EQUAL -> actual >= targetInt;
            case LESS_EQUAL -> actual <= targetInt;
        };
    }
    private void executeActions(ServerPlayer player, ServerLevel world, BlockPos pos, long currentGameTime) {
        for (TriggerAction action : actions) { executeSingleAction(action, player, world, pos, currentGameTime); }
    }
    private void executeSingleAction(TriggerAction action, ServerPlayer player, ServerLevel world, BlockPos pos,
            long currentGameTime) {
        if (action.type != null && PLAYER_ACTION_TYPES.contains(action.type)) {
            if (action.targetTeamType == TeamType.ALL) {
                executePlayerAction(action, player, world, pos, currentGameTime);
            } else {
                List<ServerPlayer> allPlayers = world.players();
                List<ServerPlayer> eligiblePlayers = new ArrayList<>();
                for (int i = 0, n = allPlayers.size(); i < n; i++) {
                    ServerPlayer p = allPlayers.get(i);
                    if (GameUtils.isPlayerAliveAndSurvival(p) && checkTeamMatch(p, world, action.targetTeamType)) {
                        eligiblePlayers.add(p);
                    }
                }
                for (int i = 0, n = eligiblePlayers.size(); i < n; i++) {
                    executePlayerAction(action, eligiblePlayers.get(i), world, pos, currentGameTime);
                }
            }
            return;
        }
        executeSpecialAction(action, player, world, pos, currentGameTime);
    }
    private void executePlayerAction(TriggerAction action, ServerPlayer player, ServerLevel world, BlockPos pos,
            long currentGameTime) {
        switch (action.type) {
            case POISON -> {
                SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
                int ticks = (int) (action.value * 20);
                poison.setPoisonTicks(ticks, null);
            }
            case CURE_POISON -> {
                SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
                poison.setPoisonTicks(0, null);
            }
            case SET_SHIELD -> {
                SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
                armor.armor = Math.max(0, (int) action.value);
                armor.sync();
            }
            case DAMAGE_DEATH -> {
                ResourceLocation deathReason = GameConstants.DeathReasons.parseOrDefault(action.stringValue);
                GameUtils.killPlayer(player, false, null, deathReason);
            }
            case FORCE_KILL -> {
                ResourceLocation deathReason = GameConstants.DeathReasons.parseOrDefault(action.stringValue);
                GameUtils.forceKillPlayer(player, true, null, deathReason);
            }
            case MOOD_CHANGE -> {
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                float currentMood = mood.getMood();
                mood.setMood((float) Math.max(-1, Math.min(1, currentMood + action.value)));
            }
            case CHANGE_ROLE -> { player.displayClientMessage(Component.literal("未实现。 Not vailid."), true); }
            case CHANGE_TASK -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                taskComponent.tasks.clear();
                taskComponent.parallelTaskTypes.clear();
                taskComponent.parallelTaskGenerated = false;
                taskComponent.currentTaskAge = 0;
                SREPlayerTaskComponent.TrainTask newTask = null;
                if (action.taskType != null && !action.taskType.isEmpty() && !action.taskType.equals("random")) {
                    try {
                        SREPlayerTaskComponent.Task specifiedTask = SREPlayerTaskComponent.Task
                                .valueOf(action.taskType.toUpperCase());
                        newTask = createTaskByType(specifiedTask);
                    } catch (IllegalArgumentException e) { newTask = taskComponent.generateTask(); }
                } else { newTask = taskComponent.generateTask(); }
                if (newTask != null) {
                    taskComponent.tasks.put(newTask.getType(), newTask);
                    taskComponent.timesGotten.putIfAbsent(newTask.getType(), 1);
                    taskComponent.timesGotten.put(newTask.getType(), taskComponent.timesGotten.get(newTask.getType()) + 1);
                    SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                    taskComponent.moodWhenTaskAssigned = mood != null ? mood.getMood() : 1f;
                }
                taskComponent.sync();
            }
            case PSYCHO_MODE -> {
                SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
                psycho.setPsychoTicks(GameConstants.getPsychoTimer());
            }
            case COIN_CHANGE -> {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                shop.award((int) action.value, LedgerCategory.MODIFIER_EFFECT);
            }
            case GIVE_EFFECT -> {
                String effectId = action.stringValue;
                int duration = action.effectDuration > 0 ? action.effectDuration * 20 : 200;
                int amplifier = Math.max(0, action.effectAmplifier);
                net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT
                        .getHolder(net.minecraft.resources.ResourceLocation.parse(effectId)).orElse(null);
                if (effect != null) {
                    player.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect, duration, amplifier));
                }
            }
            case SHOW_TITLE -> {
                String title = action.stringValue;
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                        Component.literal(title)));
            }
            case ITEM_COOLDOWN -> {
                String itemId = action.stringValue;
                int cooldownTicks = (int) (action.value * 20);
                if ("*".equals(itemId)) {
                    player.getCooldowns().addCooldown(player.getMainHandItem().getItem(), cooldownTicks);
                    player.getCooldowns().addCooldown(player.getOffhandItem().getItem(), cooldownTicks);
                } else {
                    net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .get(net.minecraft.resources.ResourceLocation.parse(itemId));
                    if (item != null) { player.getCooldowns().addCooldown(item, cooldownTicks); }
                }
            }
            case SET_MOOD -> {
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                if (action.stringValue != null && action.stringValue.equals("add")) {
                    mood.addMood((float) action.value);
                } else { mood.setMood((float) action.value); }
            }
            case CURE_PSYCHO -> {
                SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
                if (psycho.getPsychoTicks() > 0) { psycho.stopPsychoAndSync(); }
            }
            case INFECT -> {
                int infectionTicks = (int) action.value;
                if (infectionTicks <= 0) { infectionTicks = GameConstants.getInTicks(3, 0); }
                InfectedPlayerComponent infectedComp = ModComponents.INFECTED.get(player);
                if (infectedComp != null) {
                    infectedComp.infectedTicks = infectionTicks;
                    infectedComp.infector = null;
                    infectedComp.sync();
                }
            }
            case CLEAR_TASKS -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                taskComponent.tasks.clear();
                taskComponent.parallelTaskTypes.clear();
                taskComponent.parallelTaskGenerated = false;
                taskComponent.sync();
            }
            case COMPLETE_TASK -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                if (!taskComponent.tasks.isEmpty()) {
                    var firstTask = taskComponent.tasks.values().iterator().next();
                    taskComponent.tasks.remove(firstTask.getType());
                    taskComponent.parallelTaskTypes.remove(firstTask.getType());
                    taskComponent.taskStreak++;
                    if (taskComponent.tasks.isEmpty()) {
                        taskComponent.currentTaskAge = 0;
                        taskComponent.parallelTaskGenerated = false;
                    }
                    taskComponent.sync();
                }
            }
            case ADD_CUSTOM_TASK -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                if (action.clearTasks) {
                    taskComponent.tasks.clear();
                    taskComponent.parallelTaskTypes.clear();
                    taskComponent.parallelTaskGenerated = false;
                    taskComponent.currentTaskAge = 0;
                }
                String taskName = action.customTaskName != null ? action.customTaskName : "自定义任务";
                String taskId = action.customTaskId != null ? action.customTaskId
                        : "custom_" + System.currentTimeMillis();
                SREPlayerTaskComponent.CustomTask customTask = new SREPlayerTaskComponent.CustomTask(taskName, taskId);
                taskComponent.tasks.put(customTask.getType(), customTask);
                taskComponent.timesGotten.putIfAbsent(customTask.getType(), 1);
                taskComponent.timesGotten.put(customTask.getType(), taskComponent.timesGotten.get(customTask.getType()) + 1);
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                taskComponent.moodWhenTaskAssigned = mood != null ? mood.getMood() : 1f;
                taskComponent.sync();
                player.sendSystemMessage(Component.translatable("message.custom_task.added", taskName));
            }
            case ADD_EXTRA_TASK -> {
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                String taskType = action.taskType;
                SREPlayerTaskComponent.TrainTask newTask = null;
                if (taskType != null && !taskType.isEmpty() && !"random".equalsIgnoreCase(taskType)) {
                    try {
                        SREPlayerTaskComponent.Task enumTask = SREPlayerTaskComponent.Task.valueOf(taskType.toUpperCase());
                        newTask = enumTask.setFunction.apply(new CompoundTag());
                    } catch (IllegalArgumentException e) {
                    }
                }
                if (newTask == null) { newTask = generateRandomTask(player); }
                if (newTask != null) {
                    taskComponent.tasks.put(newTask.getType(), newTask);
                    taskComponent.timesGotten.putIfAbsent(newTask.getType(), 1);
                    taskComponent.timesGotten.put(newTask.getType(), taskComponent.timesGotten.get(newTask.getType()) + 1);
                    player.sendSystemMessage(Component.translatable("message.extra_task.added", newTask.getName()));
                }
                taskComponent.sync();
            }
            case COMPLETE_CUSTOM_TASK -> {
                String taskId = action.customTaskId;
                if (taskId == null || taskId.isEmpty()) { return; }
                SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
                var iterator = taskComponent.tasks.entrySet().iterator();
                while (iterator.hasNext()) {
                    var entry = iterator.next();
                    var task = entry.getValue();
                    if (taskId.equals(task.getCustomTaskId())) {
                        iterator.remove();
                        taskComponent.parallelTaskTypes.remove(task.getType());
                        taskComponent.taskStreak++;
                        player.sendSystemMessage(Component.translatable("message.custom_task.completed", task.getName()));
                        break;
                    }
                }
                if (taskComponent.tasks.isEmpty()) {
                    taskComponent.currentTaskAge = 0;
                    taskComponent.parallelTaskGenerated = false;
                }
                taskComponent.sync();
            }
            case NARRATOR -> {
                String narratorText = action.narratorText;
                if (narratorText != null && !narratorText.isEmpty()) {
                    boolean shouldInterrupt = action.narratorInterrupt;
                    Component textComponent = Component.literal(narratorText);
                    ServerPlayNetworking.send(player, new CustomNarratorPacket(textComponent, shouldInterrupt));
                }
            }
            case ADD_MODIFIER -> {
                String modifierId = action.stringValue;
                if (modifierId == null || modifierId.isEmpty()) { return; }
                ResourceLocation modifierRl = ResourceLocation.parse(modifierId);
                SREModifier targetModifier = org.agmas.harpymodloader.modifiers.HMLModifiers.MODIFIERS.stream()
                        .filter(m -> m.identifier().equals(modifierRl)).findFirst().orElse(null);
                if (targetModifier != null) {
                    WorldModifierComponent modifierComponent = WorldModifierComponent.KEY.get(world);
                    modifierComponent.addModifier(player.getUUID(), targetModifier);
                    ModifierAssigned.EVENT.invoker().assignModifier(player, targetModifier);
                }
            }
            case REMOVE_MODIFIER -> {
                String modifierId = action.stringValue;
                if (modifierId == null || modifierId.isEmpty()) { return; }
                ResourceLocation modifierRl = ResourceLocation.parse(modifierId);
                SREModifier targetModifier = org.agmas.harpymodloader.modifiers.HMLModifiers.MODIFIERS.stream()
                        .filter(m -> m.identifier().equals(modifierRl)).findFirst().orElse(null);
                if (targetModifier != null) {
                    WorldModifierComponent modifierComponent = WorldModifierComponent.KEY.get(world);
                    ModifierRemoved.EVENT.invoker().removeModifier(player, targetModifier);
                    modifierComponent.removeModifier(player.getUUID(), targetModifier);
                }
            }
            case SEND_WELCOME -> { RoleUtils.sendWelcomeAnnouncement(player); }
            case TRIGGER_SABOTAGE -> {
                int duration = action.sabotageDuration > 0 ? action.sabotageDuration : 60;
                org.agmas.noellesroles.scene.SceneEventManager.startSabotage(world, duration * 20);
            }
            case SET_TIMED_SHIELD -> {
                SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
                int timedTicks = (int) (action.value * 20);
                armor.addTimedArmor(1, Math.max(0, timedTicks), true);
            }
            case SET_WEAK_SHIELD -> {
                SREWeakArmorPlayerComponent weakArmor = SREWeakArmorPlayerComponent.KEY.get(player);
                int weakTicks = (int) (action.value * 20);
                if (action.stringValue == null || action.stringValue.isEmpty() || action.stringValue.equals("*")) {
                    weakArmor.giveWeakArmor(weakTicks, java.util.Set.of(), true);
                } else {
                    ResourceLocation reason = ResourceLocation.tryParse(action.stringValue);
                    java.util.Set<ResourceLocation> reasons = reason != null ? java.util.Set.of(reason)
                            : java.util.Set.of();
                    weakArmor.giveWeakArmor(weakTicks, reasons, false);
                }
            }
            case TRIGGER_FAKE_POISON -> {
                SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
                int fakeTicks = (int) action.value;
                poison.setFakePoisonTicks(Math.max(1, fakeTicks), null);
            }
            case TRIGGER_MEETING -> {
                String victim = (action.stringValue != null && !action.stringValue.isEmpty()) ? action.stringValue
                        : null;
                net.exmo.sre.meeting.MeetingApi.startMeeting(world, player, victim, action.meetingEmergency);
            }
        }
    }
    private void executeSpecialAction(TriggerAction action, ServerPlayer player, ServerLevel world, BlockPos pos,
            long currentGameTime) {
        switch (action.type) {
            case EXECUTE_COMMAND -> {
                String command = action.stringValue.replace("<player>", player.getGameProfile().getName());
                command = replaceRelativeCoordinates(command, pos);
                world.getServer().getCommands().performPrefixedCommand(world.getServer().createCommandSourceStack()
                                .withPermission(SREConfig.instance().entityInteractionBlockEntityPermission).withLevel(world),
                        command);
            }
            case ENABLE_COLLISION -> {
                this.collisionEnabled = true;
                this.collisionRemainingTicks = action.value < 0 ? -1 : (int) (action.value * 20);
            }
            case BLACKOUT -> {
                SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(world);
                blackout.triggerBlackout(true);
            }
            case MONITOR_BROKEN -> {
                SREMonitorWorldComponent monitor = SREMonitorWorldComponent.KEY.get(world);
                monitor.triggerBroken(true, 600);
            }
            case ADD_TIME -> {
                SREGameTimeComponent time = SREGameTimeComponent.KEY.get(world);
                int seconds = (int) (action.value * 60);
                time.addTime(seconds * 20);
            }
            case SET_TIME -> {
                SREGameTimeComponent time = SREGameTimeComponent.KEY.get(world);
                int seconds = (int) (action.value * 60);
                time.setTime(seconds * 20);
            }
            case GAME_WIN -> {
                String winnerMessage = action.stringValue.isEmpty() ? "custom" : action.stringValue;
                SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(world);
                roundEnd.CustomWinnerID = winnerMessage;
                roundEnd.setRoundEndData(world.players(), GameUtils.WinStatus.CUSTOM);
                GameUtils.stopGame(world);
            }
            case ROLE_CUSTOM_WIN -> {
                String roleId = action.roleWinId != null ? action.roleWinId : "";
                String description = action.roleWinDescription != null ? action.roleWinDescription : "";
                String subtitle = action.roleWinSubtitle != null ? action.roleWinSubtitle : "";
                SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(world);
                ResourceLocation roleRl = ResourceLocation.tryParse(roleId);
                String winnerIdPath;
                int winnerColor = 0xFFFFFF;
                if (roleRl != null) {
                    SRERole role = TMMRoles.ROLES.get(roleRl);
                    if (role != null) {
                        winnerIdPath = role.identifier().getPath();
                        winnerColor = role.color();
                    } else if (!roleRl.getNamespace().equals("minecraft")) {
                        winnerIdPath = roleRl.getPath();
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "§6提示: 未找到职业 '" + roleId + "', 使用默认颜色，路径为 '" + winnerIdPath + "'"));
                    } else { winnerIdPath = roleId; }
                } else { winnerIdPath = roleId.isEmpty() ? "custom" : roleId; }
                roundEnd.CustomWinnerID = winnerIdPath;
                roundEnd.CustomWinnerColor = winnerColor;
                if (!description.isEmpty()) {
                    roundEnd.CustomWinnerTitle = net.minecraft.network.chat.Component.literal(description);
                } else { roundEnd.CustomWinnerTitle = null; }
                if (!subtitle.isEmpty()) {
                    roundEnd.CustomWinnerSubtitle = net.minecraft.network.chat.Component.literal(subtitle);
                } else { roundEnd.CustomWinnerSubtitle = null; }
                GameUtils.WinStatus winStatus = (!description.isEmpty() || !subtitle.isEmpty())
                        ? GameUtils.WinStatus.CUSTOM_COMPONENT
                        : GameUtils.WinStatus.CUSTOM;
                roundEnd.setRoundEndData(world.players(), winStatus);
                roundEnd.sync();
                GameUtils.stopGame(world);
            }
            case BLOCK_COOLDOWN -> {
                int cooldownSeconds = (int) action.value;
                this.setBlockCooldown(cooldownSeconds, currentGameTime);
            }
            case END_BLACKOUT -> {
                SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(world);
                blackout.reset();
            }
            case FIX_MONITOR -> {
                SREMonitorWorldComponent monitor = SREMonitorWorldComponent.KEY.get(world);
                monitor.reset();
            }
            case OUTPUT_REDSTONE -> {
                int strength = (int) action.value;
                strength = Math.max(0, Math.min(15, strength));
                this.setRedstoneOutput(true, strength);
            }
            case TELEPORT -> {
                int targetId = (int) action.value;
                BlockPos targetPos = findTeleportPoint(world, pos, targetId);
                if (targetPos == null) {
                    player.sendSystemMessage(net.minecraft.network.chat.Component
                            .translatable("message.teleport_point_not_found", targetId, MAX_TELEPORT_RANGE));
                    return;
                }
                switch (action.teleportTarget) {
                    case 0 -> {
                        if (action.targetTeamType == TeamType.ALL || checkTeamMatch(player, world, action.targetTeamType)) {
                            player.teleportTo(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
                        }
                    }
                    case 1 -> {
                        List<ServerPlayer> eligiblePlayers = world.players().stream().filter(GameUtils::isPlayerAliveAndSurvival)
                                .filter(p -> action.targetTeamType == TeamType.ALL
                                        || checkTeamMatch(p, world, action.targetTeamType)).toList();
                        if (!eligiblePlayers.isEmpty()) {
                            ServerPlayer randomPlayer = eligiblePlayers.get(world.getRandom().nextInt(eligiblePlayers.size()));
                            randomPlayer.teleportTo(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
                        }
                    }
                    case 2 -> {
                        for (ServerPlayer p : world.players()) {
                            if (GameUtils.isPlayerAliveAndSurvival(p) && (action.targetTeamType == TeamType.ALL
                                    || checkTeamMatch(p, world, action.targetTeamType))) {
                                p.teleportTo(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
                            }
                        }
                    }
                }
            }
            case RESURRECT -> {
                double radius = action.value;
                AABB box = new AABB(pos).inflate(radius);
                List<PlayerBodyEntity> bodies = world.getEntitiesOfClass(PlayerBodyEntity.class, box);
                for (PlayerBodyEntity body : bodies) {
                    ServerPlayer localDead = (ServerPlayer) world.getPlayerByUUID(body.getPlayerUuid());
                    ServerPlayer deadPlayer = (localDead != null || world.getServer() == null)
                            ? localDead
                            : world.getServer().getPlayerList().getPlayer(body.getPlayerUuid());
                    if (deadPlayer == null || !GameUtils.isPlayerSpectator(deadPlayer))
                        continue;
                    if (action.targetTeamType != TeamType.ALL && !checkTeamMatch(deadPlayer, world, action.targetTeamType)) {
                        continue;
                    }
                    deadPlayer.getInventory().clearContent();
                    deadPlayer.teleportTo(world, body.getX(), body.getY(), body.getZ(), deadPlayer.getYRot(), deadPlayer.getXRot());
                    deadPlayer.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                    body.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(deadPlayer);
                    shop.replaceBalance(200, LedgerCategory.MODIFIER_EFFECT);
                    world.players().forEach(p -> {
                        p.playNotifySound(net.minecraft.sounds.SoundEvents.TOTEM_USE, deadPlayer.getSoundSource(), 1.2f, 1.5f);
                    });
                    break;
                }
            }
            case BROADCAST_MESSAGE -> {
                String message = action.stringValue;
                for (ServerPlayer p : world.players()) {
                    if (action.targetTeamType == TeamType.ALL || checkTeamMatch(p, world, action.targetTeamType)) {
                        p.sendSystemMessage(Component.literal(message));
                    }
                }
            }
            case CLEAR_ENTITIES -> {
                double radius = action.value;
                String entityId = action.stringValue;
                AABB checkBox = new AABB(pos).inflate(radius);
                var entitiesToRemove = new ArrayList<net.minecraft.world.entity.Entity>();
                for (var entity : world.getEntities(null, checkBox)) {
                    boolean matches = false;
                    if ("*".equals(entityId)) {
                        matches = !(entity instanceof ServerPlayer);
                    } else if ("player".equalsIgnoreCase(entityId)) {
                        if (entity instanceof ServerPlayer serverPlayer) {
                            matches = action.targetTeamType == TeamType.ALL
                                    || checkTeamMatch(serverPlayer, world, action.targetTeamType);
                        } else { matches = false; }
                    } else if ("*all".equalsIgnoreCase(entityId)) {
                        matches = true;
                    } else {
                        String id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                                .getKey(entity.getType()).toString();
                        matches = id.equals(entityId);
                    }
                    if (matches) { entitiesToRemove.add(entity); }
                }
                for (var entity : entitiesToRemove) { entity.remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED); }
            }
            default -> {
            }
        }
    }
    private static final Map<net.minecraft.resources.ResourceKey<Level>, Map<Integer, java.util.concurrent.CopyOnWriteArrayList<BlockPos>>> TELEPORT_POINT_REGISTRY = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int MAX_TELEPORT_RANGE = 100;
    public static void clearTeleportRegistry() { TELEPORT_POINT_REGISTRY.clear(); }
    public void registerTeleportPoint() {
        if (this.isTeleportPoint && this.teleportPointId >= 0 && this.level != null) {
            TELEPORT_POINT_REGISTRY.computeIfAbsent(this.level.dimension(), k -> new ConcurrentHashMap<>())
                    .computeIfAbsent(this.teleportPointId, k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                    .addIfAbsent(this.worldPosition.immutable());
        }
    }
    public void unregisterTeleportPoint() {
        if (this.level != null) {
            var registry = TELEPORT_POINT_REGISTRY.get(this.level.dimension());
            if (registry != null) {
                var positions = registry.get(this.teleportPointId);
                if (positions != null) {
                    positions.remove(this.worldPosition.immutable());
                    if (positions.isEmpty()) registry.remove(this.teleportPointId);
                }
            }
        }
    }
    public void setTeleportPoint(boolean teleportPoint) {
        if (this.isTeleportPoint) unregisterTeleportPoint();
        this.isTeleportPoint = teleportPoint;
        setChanged();
        if (teleportPoint && this.teleportPointId >= 0) registerTeleportPoint();
    }
    public void setTeleportPointId(int id) {
        if (this.isTeleportPoint) unregisterTeleportPoint();
        this.teleportPointId = id;
        setChanged();
        if (this.isTeleportPoint && id >= 0) registerTeleportPoint();
    }
    private static BlockPos findTeleportPoint(ServerLevel world, BlockPos sourcePos, int targetId) {
        int range = MAX_TELEPORT_RANGE;
        double rangeSq = (double) range * range;
        var registry = TELEPORT_POINT_REGISTRY.get(world.dimension());
        if (registry != null) {
            var positions = registry.get(targetId);
            if (positions != null) {
                for (BlockPos registeredPos : positions) {
                    if (sourcePos.distSqr(registeredPos) <= rangeSq && world.isLoaded(registeredPos)
                            && world.getBlockEntity(registeredPos) instanceof EntityInteractionBlockEntity be
                            && be.isTeleportPoint && be.getTeleportPointId() == targetId) {
                        return registeredPos;
                    }
                }
            }
        }
        int minCx = (sourcePos.getX() - range) >> 4, maxCx = (sourcePos.getX() + range) >> 4;
        int minCz = (sourcePos.getZ() - range) >> 4, maxCz = (sourcePos.getZ() + range) >> 4;
        var cs = world.getChunkSource();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                var chunk = cs.getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof EntityInteractionBlockEntity ebe && ebe.isTeleportPoint && ebe.getTeleportPointId() == targetId) {
                        BlockPos pos = ebe.getBlockPos();
                        if (sourcePos.distSqr(pos) <= rangeSq) {
                            BlockPos res = pos.immutable();
                            TELEPORT_POINT_REGISTRY.computeIfAbsent(world.dimension(), k -> new ConcurrentHashMap<>())
                                    .computeIfAbsent(targetId, k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                                    .addIfAbsent(res);
                            return res;
                        }
                    }
                }
            }
        }
        return null;
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag conditionsTag = new ListTag();
        for (TriggerCondition condition : conditions) { conditionsTag.add(condition.toNbt()); }
        tag.put("Conditions", conditionsTag);
        ListTag actionsTag = new ListTag();
        for (TriggerAction action : actions) { actionsTag.add(action.toNbt()); }
        tag.put("Actions", actionsTag);
        tag.putInt("CooldownTicks", cooldownTicks);
        tag.putBoolean("CollisionEnabled", collisionEnabled);
        tag.putInt("CollisionRemainingTicks", collisionRemainingTicks);
        tag.putBoolean("IsTeleportPoint", isTeleportPoint);
        tag.putInt("TeleportPointId", teleportPointId);
        tag.putInt("BlockCooldownTicks", blockCooldownTicks);
        tag.putInt("BlockCooldownEndGameTime", blockCooldownEndGameTime);
        tag.putBoolean("IsTaskMarker", isTaskMarker);
        tag.putInt("TaskMarkerColor", taskMarkerColor);
        if (taskHighlightCondition != null) { tag.putString("TaskHighlightCondition", taskHighlightCondition.name()); }
        tag.putString("TaskHighlightTaskType", taskHighlightTaskType != null ? taskHighlightTaskType : "*");
        tag.putString("TaskHighlightCustomTaskId", taskHighlightCustomTaskId != null ? taskHighlightCustomTaskId : "");
        tag.putInt("TaskInstinctId", taskInstinctId);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        conditions.clear();
        if (tag.contains("Conditions", ListTag.TAG_LIST)) {
            ListTag conditionsTag = tag.getList("Conditions", ListTag.TAG_COMPOUND);
            for (int i = 0; i < conditionsTag.size(); i++) {
                conditions.add(TriggerCondition.fromNbt(conditionsTag.getCompound(i)));
            }
        }
        actions.clear();
        if (tag.contains("Actions", ListTag.TAG_LIST)) {
            ListTag actionsTag = tag.getList("Actions", ListTag.TAG_COMPOUND);
            for (int i = 0; i < actionsTag.size(); i++) { actions.add(TriggerAction.fromNbt(actionsTag.getCompound(i))); }
        }
        cooldownTicks = tag.getInt("CooldownTicks");
        if (cooldownTicks == 0)
            cooldownTicks = 40;
        collisionEnabled = tag.getBoolean("CollisionEnabled");
        collisionRemainingTicks = tag.getInt("CollisionRemainingTicks");
        isTeleportPoint = tag.getBoolean("IsTeleportPoint");
        teleportPointId = tag.contains("TeleportPointId") ? tag.getInt("TeleportPointId") : -1;
        blockCooldownTicks = tag.getInt("BlockCooldownTicks");
        blockCooldownEndGameTime = tag.getInt("BlockCooldownEndGameTime");
        isTaskMarker = tag.getBoolean("IsTaskMarker");
        taskMarkerColor = tag.contains("TaskMarkerColor") ? tag.getInt("TaskMarkerColor") : 0xFFFFFF;
        if (tag.contains("TaskHighlightCondition")) {
            taskHighlightCondition = TaskHighlightCondition.valueOf(tag.getString("TaskHighlightCondition"));
        } else { taskHighlightCondition = TaskHighlightCondition.NONE; }
        taskHighlightTaskType = tag.getString("TaskHighlightTaskType");
        if (taskHighlightTaskType.isEmpty())
            taskHighlightTaskType = "*";
        taskHighlightCustomTaskId = tag.getString("TaskHighlightCustomTaskId");
        if (taskHighlightCustomTaskId == null)
            taskHighlightCustomTaskId = "";
        taskInstinctId = tag.contains("TaskInstinctId") ? tag.getInt("TaskInstinctId") : 100;
    }
    public enum ConditionType {
        PASS_THROUGH, TIMER, TIME_ANCHOR, PROXIMITY_SPHERE, PROXIMITY_LINE, HAS_ITEM, CLICK_BLOCK, LOOKING_AT, STANDING_ON_BLOCK,
        DEATH, USE_ITEM, SPEAK, COIN_AMOUNT, ROLE_IS, ROLE_TEAM, HAS_KILLED, PLAYER_COUNT, ALIVE_PLAYERS, IS_SNEAKING,
        IS_SPRINTING, HAS_EFFECT, PROBABILITY, WORLD_TIME, ENTITY_COUNT, MOOD_VALUE, IS_PSYCHO, IS_POISONED, IS_INFECTED,
        ARMOR_AMOUNT, HAS_TASK, TASK_STREAK, GAME_RUNNING, PSYCHOS_ACTIVE, IS_BLACKOUT, IS_MONITOR_BROKEN, NEED_TASK_TYPE,
        NEED_CUSTOM_TASK, PLAYER_DAMAGED_BY_PLAYER, PLAYER_DAMAGED_BY_NON_PLAYER, ELAPSED_TIME, REDSTONE_SIGNAL, HAS_MODIFIER,
        FAKE_POISONED, HAS_WEAK_ARMOR
    }
    public enum WorldTimeType {
        DAY, NOON, SUNSET, NIGHT, MIDNIGHT
    }
    public enum ComparisonType {
        EQUALS, GREATER, LESS, GREATER_EQUAL, LESS_EQUAL
    }
    public enum TeamType {
        ALL, CIVILIAN, SHERIFF, NEUTRAL, NEUTRAL_KILLER, NEUTRAL_SPECIAL, KILLER
    }
    public enum LineDirection {
        ALL, EAST, WEST, SOUTH, NORTH, UP, DOWN
    }
    public enum LogicOperator {
        AND, OR, NAND, NOR
    }
    public enum ActionType {
        EXECUTE_COMMAND, POISON, CURE_POISON, SET_SHIELD, DAMAGE_DEATH, FORCE_KILL, ENABLE_COLLISION, MOOD_CHANGE, CHANGE_ROLE,
        CHANGE_TASK, RESURRECT, PSYCHO_MODE, BLACKOUT, MONITOR_BROKEN, ADD_TIME, SET_TIME, GAME_WIN, COIN_CHANGE, GIVE_EFFECT,
        TELEPORT, SHOW_TITLE, BROADCAST_MESSAGE, ITEM_COOLDOWN, BLOCK_COOLDOWN, CLEAR_ENTITIES, SET_MOOD, CURE_PSYCHO,
        CLEAR_TASKS, COMPLETE_TASK, END_BLACKOUT, FIX_MONITOR, ADD_CUSTOM_TASK, ADD_EXTRA_TASK, COMPLETE_CUSTOM_TASK, NARRATOR,
        INFECT, OUTPUT_REDSTONE, ADD_MODIFIER, REMOVE_MODIFIER, ROLE_CUSTOM_WIN, SEND_WELCOME, TRIGGER_SABOTAGE, SET_TIMED_SHIELD,
        SET_WEAK_SHIELD, TRIGGER_FAKE_POISON, TRIGGER_MEETING
    }
    public static class TriggerCondition {
        public ConditionType type;
        public double value;
        public String stringValue;
        public ComparisonType comparison = ComparisonType.EQUALS;
        public TeamType teamType = TeamType.CIVILIAN;
        public LogicOperator logicOperator = LogicOperator.AND;
        public WorldTimeType worldTimeType;
        public int entityCount;
        public boolean checkAnyCount;
        public LineDirection lineDirection = LineDirection.ALL;
        public boolean triggerOnce = false;
        public CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Type", type != null ? type.name() : "PASS_THROUGH");
            tag.putDouble("Value", value);
            tag.putString("StringValue", stringValue != null ? stringValue : "");
            tag.putString("Comparison", comparison != null ? comparison.name() : ComparisonType.EQUALS.name());
            tag.putString("TeamType", teamType != null ? teamType.name() : TeamType.CIVILIAN.name());
            tag.putString("LogicOperator", logicOperator != null ? logicOperator.name() : LogicOperator.AND.name());
            if (worldTimeType != null)
                tag.putString("WorldTimeType", worldTimeType.name());
            tag.putInt("EntityCount", entityCount);
            tag.putBoolean("CheckAnyCount", checkAnyCount);
            if (lineDirection != null)
                tag.putString("LineDirection", lineDirection.name());
            tag.putBoolean("TriggerOnce", triggerOnce);
            return tag;
        }
        public static TriggerCondition fromNbt(CompoundTag tag) {
            TriggerCondition condition = new TriggerCondition();
            condition.type = ConditionType.valueOf(tag.getString("Type"));
            condition.value = tag.getDouble("Value");
            condition.stringValue = tag.getString("StringValue");
            if (condition.stringValue.isEmpty())
                condition.stringValue = null;
            condition.comparison = ComparisonType.valueOf(tag.getString("Comparison"));
            if (tag.contains("TeamType")) { condition.teamType = TeamType.valueOf(tag.getString("TeamType")); }
            if (tag.contains("LogicOperator")) {
                condition.logicOperator = LogicOperator.valueOf(tag.getString("LogicOperator"));
            } else { condition.logicOperator = LogicOperator.AND; }
            if (tag.contains("WorldTimeType")) {
                condition.worldTimeType = WorldTimeType.valueOf(tag.getString("WorldTimeType"));
            }
            condition.entityCount = tag.getInt("EntityCount");
            condition.checkAnyCount = tag.getBoolean("CheckAnyCount");
            if (tag.contains("LineDirection")) {
                condition.lineDirection = LineDirection.valueOf(tag.getString("LineDirection"));
            } else { condition.lineDirection = LineDirection.ALL; }
            condition.triggerOnce = tag.contains("TriggerOnce") && tag.getBoolean("TriggerOnce");
            return condition;
        }
    }
    public static class TriggerAction {
        public ActionType type;
        public double value;
        public String stringValue;
        public String taskType;
        public int effectDuration;
        public int effectAmplifier;
        public String customTaskName;
        public String customTaskId;
        public String narratorText;
        public boolean narratorInterrupt;
        public boolean clearTasks;
        public TeamType targetTeamType = TeamType.ALL;
        public int teleportTarget = 0;
        public String roleWinId = "";
        public String roleWinDescription = "";
        public String roleWinSubtitle = "";
        public int sabotageDuration = 60;
        public boolean meetingEmergency = false;
        public CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Type", type != null ? type.name() : ActionType.EXECUTE_COMMAND.name());
            tag.putDouble("Value", value);
            tag.putString("StringValue", stringValue != null ? stringValue : "");
            tag.putString("TaskType", taskType != null ? taskType : "");
            tag.putInt("EffectDuration", effectDuration);
            tag.putInt("EffectAmplifier", effectAmplifier);
            tag.putString("CustomTaskName", customTaskName != null ? customTaskName : "");
            tag.putString("CustomTaskId", customTaskId != null ? customTaskId : "");
            tag.putString("NarratorText", narratorText != null ? narratorText : "");
            tag.putBoolean("NarratorInterrupt", narratorInterrupt);
            tag.putBoolean("ClearTasks", clearTasks);
            tag.putString("TargetTeamType", targetTeamType != null ? targetTeamType.name() : TeamType.ALL.name());
            tag.putInt("TeleportTarget", teleportTarget);
            tag.putString("RoleWinId", roleWinId != null ? roleWinId : "");
            tag.putString("RoleWinDescription", roleWinDescription != null ? roleWinDescription : "");
            tag.putString("RoleWinSubtitle", roleWinSubtitle != null ? roleWinSubtitle : "");
            tag.putInt("SabotageDuration", sabotageDuration);
            tag.putBoolean("MeetingEmergency", meetingEmergency);
            return tag;
        }
        public static TriggerAction fromNbt(CompoundTag tag) {
            TriggerAction action = new TriggerAction();
            action.type = ActionType.valueOf(tag.getString("Type"));
            action.value = tag.getDouble("Value");
            action.stringValue = tag.getString("StringValue");
            if (action.stringValue.isEmpty())
                action.stringValue = null;
            action.taskType = tag.getString("TaskType");
            if (action.taskType.isEmpty())
                action.taskType = null;
            action.effectDuration = tag.getInt("EffectDuration");
            action.effectAmplifier = tag.getInt("EffectAmplifier");
            action.customTaskName = tag.getString("CustomTaskName");
            if (action.customTaskName.isEmpty())
                action.customTaskName = null;
            action.customTaskId = tag.getString("CustomTaskId");
            if (action.customTaskId.isEmpty())
                action.customTaskId = null;
            action.narratorText = tag.getString("NarratorText");
            if (action.narratorText.isEmpty())
                action.narratorText = null;
            action.narratorInterrupt = tag.getBoolean("NarratorInterrupt");
            action.clearTasks = tag.getBoolean("ClearTasks");
            if (tag.contains("TargetTeamType")) {
                action.targetTeamType = TeamType.valueOf(tag.getString("TargetTeamType"));
            } else { action.targetTeamType = TeamType.ALL; }
            action.teleportTarget = tag.contains("TeleportTarget") ? tag.getInt("TeleportTarget") : 0;
            action.roleWinId = tag.getString("RoleWinId");
            if (action.roleWinId.isEmpty())
                action.roleWinId = "";
            action.roleWinDescription = tag.getString("RoleWinDescription");
            if (action.roleWinDescription.isEmpty())
                action.roleWinDescription = "";
            action.roleWinSubtitle = tag.getString("RoleWinSubtitle");
            if (action.roleWinSubtitle.isEmpty())
                action.roleWinSubtitle = "";
            action.sabotageDuration = tag.contains("SabotageDuration") ? tag.getInt("SabotageDuration") : 60;
            action.meetingEmergency = tag.contains("MeetingEmergency") && tag.getBoolean("MeetingEmergency");
            return action;
        }
    }
    private static SREPlayerTaskComponent.TrainTask generateRandomTask(ServerPlayer player) {
        java.util.List<SREPlayerTaskComponent.Task> availableTasks = SREPlayerTaskComponent.Task.getAvailableTasksList();
        if (availableTasks.isEmpty()) { return null; }
        SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
        java.util.List<SREPlayerTaskComponent.Task> filteredTasks = availableTasks.stream()
                .filter(t -> !taskComponent.tasks.containsKey(t)).collect(java.util.stream.Collectors.toList());
        if (filteredTasks.isEmpty()) { filteredTasks = new java.util.ArrayList<>(availableTasks); }
        var candidates = new java.util.LinkedHashMap<String, Float>();
        for (var task : filteredTasks) candidates.put(task.name(), 1f);
        String selected = io.wifi.starrailexpress.contract.economy.QuestEvents.SELECT_TASK.invoker()
                .choose(player, candidates);
        SREPlayerTaskComponent.Task randomTask = selected == null
                ? filteredTasks.get(player.getRandom().nextInt(filteredTasks.size()))
                : SREPlayerTaskComponent.Task.valueOf(selected);
        return randomTask.setFunction.apply(new net.minecraft.nbt.CompoundTag());
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registryLookup) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registryLookup);
        return tag;
    }
    @Override public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
