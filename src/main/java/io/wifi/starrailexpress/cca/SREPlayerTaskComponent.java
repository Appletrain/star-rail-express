// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.api.TaskGenerationPolicy;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks;
import io.wifi.starrailexpress.contract.economy.QuestEvents;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.block.ToiletBlock;
import io.wifi.starrailexpress.content.block.entity.SeatEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMBlockTags;
import io.wifi.starrailexpress.network.original.TaskCompletePayload;
import io.wifi.starrailexpress.util.BlockTypeChecker;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.ModifierEffects;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.scene.SceneTaskManager;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.*;
import java.util.function.Function;
import static io.wifi.starrailexpress.SRE.isSkyVisible;
import static io.wifi.starrailexpress.SRE.isSkyVisibleAdjacent;
public class SREPlayerTaskComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREPlayerTaskComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("task"),
            SREPlayerTaskComponent.class);
    private static volatile TaskGenerationPolicy generationPolicy;

    public static synchronized void installGenerationPolicy(TaskGenerationPolicy policy) {
        if (generationPolicy != null && generationPolicy != policy) throw new IllegalStateException("Task policy already installed");
        generationPolicy = java.util.Objects.requireNonNull(policy);
    }
    public static boolean isExerciseFloor(net.minecraft.world.level.block.Block block) {
        return generationPolicy == null ? block == Blocks.BLACK_CONCRETE : generationPolicy.exerciseFloor(block);
    }
    public static void onTaskBlocksReady(net.minecraft.server.level.ServerLevel level, AreasWorldComponent areas) {
        if (generationPolicy != null) generationPolicy.taskBlocksReady(level, areas);
    }
    public static void onMapLoaded(net.minecraft.server.level.ServerLevel level, boolean success) {
        if (generationPolicy != null) generationPolicy.mapLoaded(level, success);
    }
    private final Player player;
    public final Map<Task, TrainTask> tasks = new HashMap<>();
    public final Map<Task, Integer> timesGotten = new HashMap<>();
    public int nextTaskTimer = 0;
    public long refreshStartTick = -1;
    public int taskStreak = 0;
    public int currentTaskAge = 0;
    public float moodWhenTaskAssigned = 1f;
    public boolean parallelTaskGenerated = false;
    public final Set<Task> parallelTaskTypes = new HashSet<>();
    public SREPlayerMoodComponent playerMoodComponent;
    public SREPlayerTaskComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return this.player; }
    public void sync() { KEY.sync(this.player); }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    private static volatile boolean sceneCallbackRegistered = false;
    @Override public void init() {
        if (generationPolicy != null) generationPolicy.reset(player);
        if (playerMoodComponent == null) { playerMoodComponent = SREPlayerMoodComponent.KEY.get(player); }
        boolean dirty = !this.tasks.isEmpty() || !this.timesGotten.isEmpty() || this.taskStreak != 0
                || this.currentTaskAge != 0 || this.moodWhenTaskAssigned != 1f
                || this.parallelTaskGenerated || !this.parallelTaskTypes.isEmpty();
        this.tasks.clear();
        this.timesGotten.clear();
        this.taskStreak = 0;
        this.currentTaskAge = 0;
        this.moodWhenTaskAssigned = 1f;
        this.parallelTaskGenerated = false;
        this.parallelTaskTypes.clear();
        this.nextTaskTimer = GameConstants.TIME_TO_FIRST_TASK;
        this.refreshStartTick = -1;
        SceneTaskManager.clear(this.player);
        if (dirty) {
            this.sync();
        }
        if (!sceneCallbackRegistered) {
            sceneCallbackRegistered = true;
            SceneTaskManager.registerCompletionCallback((sp, sceneType) -> {
                Task taskType = switch (sceneType) {
                    case LIGHT_STOVE -> Task.LIGHT_STOVE;
                    case CLEAN_DUST -> Task.CLEAN_DUST;
                    case TRANSPORT -> Task.TRANSPORT;
                    case PRAY -> Task.PRAY;
                    case PRUNE_BUSH -> Task.PRUNE_BUSH;
                    case HARVEST_CROP -> Task.HARVEST_CROP;
                    default -> null;
                };
                if (taskType != null) {
                    SREPlayerTaskComponent comp = KEY.get(sp);
                    if (comp != null && comp.tasks.get(taskType) instanceof SceneTriggeredTask stt) {
                        stt.setFulfilled(true);
                        comp.sync();
                    }
                }
            });
        }
    }
    /** Replace the current assignment without resetting the player's streak, history or refresh timer. */
    public void assignForcedSleep() {
        for (Task type : tasks.keySet()) clearSceneTask(type);
        tasks.clear();
        parallelTaskTypes.clear();
        currentTaskAge = 0;
        parallelTaskGenerated = false;
        if (playerMoodComponent == null) playerMoodComponent = SREPlayerMoodComponent.KEY.get(player);
        moodWhenTaskAssigned = playerMoodComponent != null ? playerMoodComponent.getMood() : 1f;
        tasks.put(Task.SLEEP, new ForcedSleepTask());
        sync();
    }

    // The distinction is server-only. Sync as a normal sleep task and drop the constraint
    // automatically when this specific assignment is completed, cleared or replaced.
    private static final class ForcedSleepTask extends SleepTask {
        private ForcedSleepTask() { super(GameConstants.SLEEP_TASK_DURATION); }
    }

    @Override public void clear() { this.init(); }
    @Override public void clientTick() {
        if (playerMoodComponent == null) { playerMoodComponent = SREPlayerMoodComponent.KEY.get(player); }
        if (!SREGameWorldComponent.KEY.get(this.player.level()).isRunning() || !SREClient.isPlayerAliveAndInSurvival())
            return;
    }
    @Override public void serverTick() {
        for (var rotation : rotations) rotation.tick(this);
        if (generationPolicy != null) generationPolicy.tick(player);
        if (playerMoodComponent == null) { playerMoodComponent = SREPlayerMoodComponent.KEY.get(player); }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gameWorldComponent.isRunning() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(this.player))
            return;
        if (gameWorldComponent.getModeRuntime().isRoleSelectionPending())
            return;
        boolean shouldSync = false;
        if (!isTaskRefreshPausedBySafeTime(gameWorldComponent)) {
            BuiltinRoleModuleHooks.get().refreshTask(this);
            this.nextTaskTimer--;
            if (this.nextTaskTimer <= 0) {
                boolean minigameDispatched = false;
                SREPlayerMinigameTaskComponent minigameComponent = null;
                boolean rotationActive = false;
                boolean parallelMinigame = SREConfig.instance().minigameTaskParallelMode;
                if (this.player instanceof ServerPlayer sp && sp.level() instanceof net.minecraft.server.level.ServerLevel serverLevel
                        && SREPlayerMinigameTaskComponent.isRotationModeActive(serverLevel)) {
                    rotationActive = true;
                    minigameComponent = SREPlayerMinigameTaskComponent.KEY.get(sp);
                    if (parallelMinigame || this.tasks.isEmpty()) {
                        if (minigameComponent.shouldReplaceNormalTask(sp)) {
                            minigameDispatched = minigameComponent.dispatchRotationTask(sp, serverLevel);
                        }
                    }
                }
                if (!minigameDispatched || parallelMinigame) {
                    TrainTask task = this.generateTask();
                    if (task != null) {
                        this.tasks.put(task.getType(), task);
                        this.timesGotten.putIfAbsent(task.getType(), 1);
                        this.timesGotten.put(task.getType(), this.timesGotten.get(task.getType()) + 1);
                        this.moodWhenTaskAssigned = (playerMoodComponent != null) ? playerMoodComponent.getMood() : 1f;
                        this.currentTaskAge = 0;
                        this.parallelTaskGenerated = false;
                        if (this.player instanceof ServerPlayer sp && minigameComponent != null) {
                            minigameComponent.onNormalTaskGenerated(sp);
                        }
                    }
                }
                SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(this.player.level());
                long gameElapsedTicks = Math.max(0, gameTimeComponent.getResetTime() - gameTimeComponent.getTime());
                AreasWorldComponent areas = AreasWorldComponent.KEY.get(this.player.level());
                boolean minigameQuestEnabled = areas != null && areas.areasSettings.minigameQuestEnabled;
                boolean classicMurderMode = isClassicMurderMode(gameWorldComponent);
                this.nextTaskTimer = computeNextTaskCooldownTicks(
                        gameElapsedTicks, this.player.getRandom().nextFloat(),
                        rotationActive, parallelMinigame, classicMurderMode, minigameQuestEnabled);
                shouldSync = true;
            }
        }
        if (!this.tasks.isEmpty() && !this.parallelTaskGenerated && !(tasks.get(Task.SLEEP) instanceof ForcedSleepTask)) {
            this.currentTaskAge++;
            if (this.currentTaskAge >= GameConstants.PARALLEL_TASK_THRESHOLD) {
                float currentMood = (playerMoodComponent != null) ? playerMoodComponent.getMood() : 1f;
                float moodDrop = this.moodWhenTaskAssigned - currentMood;
                if (moodDrop >= GameConstants.PARALLEL_TASK_MOOD_DROP) {
                    TrainTask parallelTask = this.generateParallelTask();
                    if (parallelTask != null) {
                        this.tasks.put(parallelTask.getType(), parallelTask);
                        this.parallelTaskTypes.add(parallelTask.getType());
                        this.timesGotten.putIfAbsent(parallelTask.getType(), 1);
                        this.timesGotten.put(parallelTask.getType(), this.timesGotten.get(parallelTask.getType()) + 1);
                        this.parallelTaskGenerated = true;
                        shouldSync = true;
                    }
                }
            }
        }
        List<TrainTask> removals = null;
        if (!this.tasks.isEmpty()) {
            for (TrainTask task : this.tasks.values()) {
                task.tick(this.player);
                if (task.isFulfilled(this.player)) {
                    if (this.player instanceof ServerPlayer serverPlayer) {
                        QuestEvents.TASK_FULFILLED.invoker().accept(serverPlayer, task.getType().name());
                    }
                    if (removals == null) {
                        removals = new ArrayList<>(2);
                    }
                    removals.add(task);
                    float moodGain = GameConstants.MOOD_GAIN;
                    if (this.parallelTaskGenerated) { moodGain += GameConstants.PARALLEL_TASK_COMPLETION_BONUS; }
                    this.playerMoodComponent.addMood(moodGain);
                    if (this.player instanceof ServerPlayer tempPlayer)
                        ServerPlayNetworking.send(tempPlayer, new TaskCompletePayload());
                    shouldSync = true;
                }
            }
        }
        if (removals != null) {
            List<TrainTask> dismissed = null;
            if (this.parallelTaskGenerated && this.tasks.size() > removals.size()) {
                for (TrainTask task : this.tasks.values()) {
                    if (!removals.contains(task)) {
                        if (dismissed == null) {
                            dismissed = new ArrayList<>(2);
                        }
                        dismissed.add(task);
                    }
                }
            }
            for (int i = 0, n = removals.size(); i < n; i++) {
                TrainTask task = removals.get(i);
                this.tasks.remove(task.getType());
                this.parallelTaskTypes.remove(task.getType());
                if (this.player instanceof ServerPlayer) {
                    io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnFinishQuest(this.player, task.getName(),
                            this.taskStreak, false);
                }
                this.taskStreak++;
                if (task.getType() == Task.EAT && this.player instanceof ServerPlayer sp) {
                    ModifierEffects.onBigEaterTaskComplete(sp);
                }
                if (this.player instanceof ServerPlayer sp) { notifyNearbyTaskComplete(sp); }
            }
            if (dismissed != null) {
                for (int i = 0, n = dismissed.size(); i < n; i++) {
                    TrainTask task = dismissed.get(i);
                    this.tasks.remove(task.getType());
                    this.parallelTaskTypes.remove(task.getType());
                    clearSceneTask(task.getType());
                    shouldSync = true;
                }
            }
        }
        if (this.tasks.isEmpty()) {
            this.currentTaskAge = 0;
            this.parallelTaskGenerated = false;
            this.parallelTaskTypes.clear();
        }
        if (playerMoodComponent != null && playerMoodComponent.isLowerThanDepressed()) { this.taskStreak = 0; }
        if (shouldSync)
            this.sync();
    }
    private boolean isTaskRefreshPausedBySafeTime(SREGameWorldComponent gameWorldComponent) {
        if (BuiltinRoleModuleHooks.get().safeTime(this.player)) {
            return true;
        }
        return this.player.level() instanceof net.minecraft.server.level.ServerLevel serverLevel
                && gameWorldComponent.getModeRuntime().isInOpeningSafeTime(serverLevel);
    }
    private static boolean isClassicMurderMode(SREGameWorldComponent gameWorldComponent) {
        io.wifi.starrailexpress.api.GameMode mode = gameWorldComponent.getGameMode();
        return mode != null && io.wifi.starrailexpress.api.SREGameModes.MURDER_ID.equals(mode.identifier);
    }
    static int computeNextTaskCooldownTicks(long gameElapsedTicks, float random01,
            boolean rotationActive, boolean parallelMinigame,
            boolean classicMurderMode, boolean minigameQuestEnabled) {
        return io.wifi.starrailexpress.internal.TaskRefreshSchedule.computeNextCooldownTicks(
                gameElapsedTicks, random01, rotationActive, parallelMinigame,
                classicMurderMode, minigameQuestEnabled);
    }
    public boolean completeManicTask() {
        TrainTask task = this.tasks.get(Task.MANIC);
        if (task == null || !(this.player instanceof ServerPlayer sp))
            return false;
        if (this.playerMoodComponent == null) { this.playerMoodComponent = SREPlayerMoodComponent.KEY.get(this.player); }
        float moodGain = GameConstants.MOOD_GAIN;
        if (this.parallelTaskGenerated) { moodGain += GameConstants.PARALLEL_TASK_COMPLETION_BONUS; }
        if (this.playerMoodComponent != null) { this.playerMoodComponent.addMood(moodGain); }
        ServerPlayNetworking.send(sp, new TaskCompletePayload());
        this.tasks.remove(Task.MANIC);
        this.parallelTaskTypes.remove(Task.MANIC);
        io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnFinishQuest(this.player, task.getName(), this.taskStreak, false);
        this.taskStreak++;
        if (this.tasks.isEmpty()) {
            this.currentTaskAge = 0;
            this.parallelTaskGenerated = false;
            this.parallelTaskTypes.clear();
        }
        notifyNearbyTaskComplete(sp);
        this.sync();
        return true;
    }
    private static void notifyNearbyTaskComplete(ServerPlayer completingPlayer) {
        QuestEvents.NEARBY_TASK_COMPLETE.invoker().complete(completingPlayer);
        var worldModifiers = WorldModifierComponent.KEY.get(completingPlayer.level());
        if (worldModifiers != null) {
            for (Player nearby : completingPlayer.level().players()) {
                if (nearby != completingPlayer && nearby.distanceToSqr(completingPlayer) <= 121.0
                        && nearby instanceof ServerPlayer nearbySp && GameUtils.isPlayerAliveAndSurvival(nearbySp)
                        && worldModifiers.isModifier(nearbySp.getUUID(), TraitorAndModifiers.MANIC)) {
                    ModifierEffects.onNearbyTaskComplete(nearbySp, completingPlayer);
                }
            }
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(completingPlayer.level());
        if (gameWorld != null) {
            for (Player nearby : completingPlayer.level().players()) {
                if (nearby != completingPlayer && nearby.distanceToSqr(completingPlayer) <= RavenPlayerComponent.CHARGE_RADIUS
                                * RavenPlayerComponent.CHARGE_RADIUS && nearby instanceof ServerPlayer nearbySp
                        && GameUtils.isPlayerAliveAndSurvival(nearbySp) && gameWorld.isRole(nearbySp, ModRoles.RAVEN)) {
                    ModComponents.RAVEN.get(nearbySp).onNearbyTaskComplete();
                }
            }
        }
    }
    private Set<String> getDisabledTasks() {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(this.player.level());
        if (areas != null) { return areas.getDisabledTasks(); }
        return Set.of();
    }
    private Set<String> getEnabledSceneTasks() {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(this.player.level());
        if (areas != null) { return areas.getEnabledSceneTasks(); }
        return Set.of();
    }
    public @Nullable TrainTask generateTask() {
        try {
            if (!this.tasks.isEmpty())
                return null;
            if (isManicPlayer() && (generationPolicy == null || !generationPolicy.forceSleep(player))) return new ManicTask();
            return generateTaskInternal();
        } finally {
            for (var rotation : rotations) rotation.complete(player);
        }
    }
    public @Nullable TrainTask generateParallelTask() {
        if (tasks.get(Task.SLEEP) instanceof ForcedSleepTask) return null;
        if (isManicPlayer() && (generationPolicy == null || !generationPolicy.forceSleep(player))) return new ManicTask();
        return generateTaskInternal();
    }
    private boolean isManicPlayer() {
        if (this.player instanceof ServerPlayer sp && this.player.level().isClientSide == false) {
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(this.player.level());
            if (modifiers != null && modifiers.isModifier(sp.getUUID(), TraitorAndModifiers.MANIC)) { return true; }
        }
        return false;
    }
    public interface TaskRotation {
        void tick(SREPlayerTaskComponent component);
        Task excluded(Player player);
        void complete(Player player);
    }
    private static final java.util.List<TaskRotation> rotations = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerRotation(TaskRotation rotation) { rotations.add(rotation); }
    private static final java.util.List<TaskBias> preferredTasks = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerPreferredTask(TaskBias bias) { preferredTasks.add(bias); }
    private static java.util.function.Predicate<Player> dreamDrink = player -> false;
    public static void registerDreamDrink(java.util.function.Predicate<Player> rule) { dreamDrink = dreamDrink.or(rule); }

    public @Nullable TrainTask generateTaskInternal() {
        Set<String> disabled = getDisabledTasks();
        Set<String> scenes = getEnabledSceneTasks();
        for (var rotation : rotations) {
            var excluded = rotation.excluded(player);
            if (excluded == null) continue;
            disabled = new java.util.HashSet<>(disabled);
            disabled.add(excluded.name());
            scenes = new java.util.HashSet<>(scenes);
            scenes.remove(excluded.name());
        }
        for (var bias : preferredTasks) {
            Task selected = bias.choose(player, java.util.Collections.unmodifiableSet(tasks.keySet()), disabled);
            if (selected != null && !disabled.contains(selected.name())) return createTaskInstance(selected);
        }
        if (generationPolicy != null) {
            if (generationPolicy.forceSleep(player)) return tasks.isEmpty() ? createTaskInstance(Task.SLEEP) : null;
            return applyTaskBias(generationPolicy.select(this, disabled, scenes, this::createTaskInstance), disabled);
        }
        return applyTaskBias(selectGeneratedTask(disabled, scenes), disabled);
    }

    private @Nullable TrainTask applyTaskBias(@Nullable TrainTask chosen, Set<String> disabled) {
        if (chosen == null) return null;
        if (TASK_BIASES.isEmpty()) return chosen;
        for (var bias : TASK_BIASES) {
            var replacement = bias.choose(player, java.util.Collections.unmodifiableSet(tasks.keySet()), disabled);
            if (replacement != null && !disabled.contains(replacement.name())) return createTaskInstance(replacement);
        }
        return chosen;
    }
    public interface TaskBias { Task choose(Player player, Set<Task> active, Set<String> disabled); }
    private static final java.util.List<TaskBias> TASK_BIASES = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerTaskBias(TaskBias bias) { TASK_BIASES.add(bias); }
    private @Nullable TrainTask selectGeneratedTask(Set<String> disabledTasks, Set<String> enabledSceneTasks) {
        HashMap<Task, Float> map = new HashMap<>();
        float total = 0f;
        float currentMood = (playerMoodComponent != null) ? playerMoodComponent.getMood() : 1f;
        io.wifi.starrailexpress.api.SRERole role = SREGameWorldComponent.KEY.get(this.player.level()).getRole(this.player);
        for (Task task : Task.getAvailableTasksList()) {
            if (this.tasks.containsKey(task))
                continue;
            if (disabledTasks.contains(task.name()))
                continue;
            if (role != null && !role.canRefreshTask(this.player, task))
                continue;
            float weight = 1f / this.timesGotten.getOrDefault(task, 1);
            weight = QuestEvents.MODIFY_TASK_WEIGHT.invoker().weight(player, task.name(), applyMoodWeight(weight, task.category, currentMood));
            if (weight <= 0) continue;
            map.put(task, weight);
            total += weight;
        }
        if (!enabledSceneTasks.isEmpty()) {
            for (Task task : Task.getSceneTasksList()) {
                if (this.tasks.containsKey(task))
                    continue;
                if (!enabledSceneTasks.contains(task.name()))
                    continue;
                if (role != null && !role.canRefreshTask(this.player, task))
                    continue;
                float weight = 1f / this.timesGotten.getOrDefault(task, 1);
                weight = QuestEvents.MODIFY_TASK_WEIGHT.invoker().weight(player, task.name(), applyMoodWeight(weight, task.category, currentMood));
                if (weight <= 0) continue;
                map.put(task, weight);
                total += weight;
            }
        }
        if (total <= 0)
            return null;
        var candidates = new HashMap<String, Float>();
        map.forEach((task, weight) -> candidates.put(task.name(), weight));
        String selected = QuestEvents.SELECT_TASK.invoker().choose(player, candidates);
        if (selected != null) return createTaskInstance(Task.valueOf(selected));
        float random = this.player.getRandom().nextFloat() * total;
        var entries = new ArrayList<>(map.entrySet());
        Collections.shuffle(entries);
        for (Map.Entry<Task, Float> entry : entries) {
            random -= entry.getValue();
            if (random <= 0) { return createTaskInstance(entry.getKey()); }
        }
        return null;
    }
    private static float applyMoodWeight(float weight, Task.TaskCategory category, float currentMood) {
        if (currentMood < GameConstants.MID_MOOD_THRESHOLD) {
            if (category == Task.TaskCategory.SOOTHING) { weight *= 2f; }
            if (category == Task.TaskCategory.ACTIVE) { weight *= 0.5f; }
        } else if (currentMood > GameConstants.ANGRY_MOOD_THRESHOLD) {
            if (category == Task.TaskCategory.ACTIVE) { weight *= 1.5f; }
            if (category == Task.TaskCategory.STATIC || category == Task.TaskCategory.SOOTHING) { weight *= 0.5f; }
        }
        return weight;
    }
    private static volatile java.util.function.ToDoubleFunction<Player> durationScale = player -> 1.0;

    public static void setInteractionDurationScale(java.util.function.ToDoubleFunction<Player> scale) {
        durationScale = java.util.Objects.requireNonNull(scale);
    }

    private int interactionDuration(int ticks) {
        if (player == null || ticks <= 0) return ticks;
        return Math.max(1, (int) Math.round(ticks * durationScale.applyAsDouble(player)));
    }

    private @Nullable TrainTask createTaskInstance(Task taskType) {
        return switch (taskType) {
            case SLEEP -> new SleepTask(interactionDuration(GameConstants.SLEEP_TASK_DURATION));
            case OUTSIDE -> {
                OutsideTask outside = new OutsideTask(GameConstants.OUTSIDE_TASK_DURATION);
                outside.timer = interactionDuration(outside.timer);
                yield outside;
            }
            case RAED_BOOK -> new ReadBookTask(interactionDuration(GameConstants.READ_BOOK_TASK_DURATION));
            case EAT -> new EatTask();
            case DRINK -> new DrinkTask();
            case EXERCISE -> new ExerciseTask(interactionDuration(GameConstants.EXERCISE_TASK_DURATION));
            case MEDITATE -> new MeditateTask(interactionDuration(GameConstants.MEDITATE_TASK_DURATION));
            case BATHE -> new BatheTask(interactionDuration(GameConstants.BATHE_TASK_DURATION));
            case NOTE_BLOCK -> new NoteBlockTask(GameConstants.NOTE_BLOCK_TASK_CLICK_COUNTS);
            case TOILET -> new ToiletTask(interactionDuration(GameConstants.TOILET_TASK_DURATION));
            case CHAIR -> new ChairTask(interactionDuration(GameConstants.CHAIR_TASK_DURATION));
            case BREATHE -> new BreatheTask(interactionDuration(GameConstants.BREATHE_TASK_DURATION));
            case BE_ALONE -> new BeAloneTask(interactionDuration(GameConstants.BE_ALONE_TASK_DURATION));
            case LIGHT_STOVE -> createSceneTriggeredTask(SceneTaskManager.Type.LIGHT_STOVE, "light_stove");
            case CLEAN_DUST -> createSceneTriggeredTask(SceneTaskManager.Type.CLEAN_DUST, "clean_dust");
            case TRANSPORT -> createSceneTriggeredTask(SceneTaskManager.Type.TRANSPORT, "transport");
            case PRAY -> createSceneTriggeredTask(SceneTaskManager.Type.PRAY, "pray");
            case PRUNE_BUSH -> createSceneTriggeredTask(SceneTaskManager.Type.PRUNE_BUSH, "prune_bush");
            case HARVEST_CROP -> createSceneTriggeredTask(SceneTaskManager.Type.HARVEST_CROP, "harvest_crop");
            case MANIC -> new ManicTask();
            default -> null;
        };
    }
    private TrainTask createSceneTriggeredTask(SceneTaskManager.Type sceneType, String name) {
        if (this.player instanceof ServerPlayer sp) { SceneTaskManager.assign(sp, sceneType); }
        return new SceneTriggeredTask(name);
    }
    private void clearSceneTask(Task taskType) {
        SceneTaskManager.Type sceneType = switch (taskType) {
            case LIGHT_STOVE -> SceneTaskManager.Type.LIGHT_STOVE;
            case CLEAN_DUST -> SceneTaskManager.Type.CLEAN_DUST;
            case TRANSPORT -> SceneTaskManager.Type.TRANSPORT;
            case PRAY -> SceneTaskManager.Type.PRAY;
            case PRUNE_BUSH -> SceneTaskManager.Type.PRUNE_BUSH;
            case HARVEST_CROP -> SceneTaskManager.Type.HARVEST_CROP;
            default -> null;
        };
        if (sceneType != null) { SceneTaskManager.clear(this.player, sceneType); }
    }
    public void eatFood() {
        if (this.tasks.get(Task.EAT) instanceof EatTask eatTask)
            eatTask.fulfilled = true;
    }
    public void playNoteBlock() {
        if (this.tasks.get(Task.NOTE_BLOCK) instanceof NoteBlockTask noteBlockTask)
            noteBlockTask.trigger();
    }
    public void drinkCocktail() {
        if ((RoleUtils.isPlayerTheJob(player, ModRoles.DREAM) || dreamDrink.test(player))) {
            player.addEffect(ModEffects.of(ModEffects.USED_BANED, 10 * 20, 1, false, false, true));
        }
        if (this.tasks.get(Task.DRINK) instanceof DrinkTask drinkTask)
            drinkTask.fulfilled = true;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
        ListTag tasks = new ListTag();
        for (TrainTask task : this.tasks.values())
            tasks.add(task.toNbt());
        tag.put("tasks", tasks);
        tag.putInt("taskStreak", this.taskStreak);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
        this.tasks.clear();
        if (tag.contains("tasks", Tag.TAG_LIST)) {
            for (Tag element : tag.getList("tasks", Tag.TAG_COMPOUND)) {
                if (element instanceof CompoundTag compound && compound.contains("type")) {
                    int type = compound.getInt("type");
                    if (type < 0 || type >= Task.values().length)
                        continue;
                    Task typeEnum = Task.values()[type];
                    this.tasks.put(typeEnum, typeEnum.setFunction.apply(compound));
                }
            }
        }
        this.taskStreak = tag.contains("taskStreak", Tag.TAG_INT) ? tag.getInt("taskStreak") : 0;
    }
    public enum Task {
        SLEEP(nbt -> new SleepTask(nbt.getInt("timer")), TaskCategory.SOOTHING),
        OUTSIDE(nbt -> new OutsideTask(nbt.getInt("timer")), TaskCategory.ACTIVE),
        RAED_BOOK(nbt -> new ReadBookTask(nbt.getInt("timer")), TaskCategory.STATIC),
        EAT(nbt -> new EatTask(), TaskCategory.ACTIVE), DRINK(nbt -> new DrinkTask(), TaskCategory.ACTIVE),
        EXERCISE(nbt -> new ExerciseTask(nbt.getInt("timer")), TaskCategory.ACTIVE),
        MEDITATE(nbt -> new MeditateTask(nbt.getInt("timer")), TaskCategory.SOOTHING),
        BATHE(nbt -> new BatheTask(nbt.getInt("timer")), TaskCategory.STATIC),
        TOILET(nbt -> new ToiletTask(nbt.getInt("timer")), TaskCategory.STATIC),
        CHAIR(nbt -> new ChairTask(nbt.getInt("timer")), TaskCategory.SOOTHING),
        NOTE_BLOCK(nbt -> new NoteBlockTask(nbt.getInt("timer")), TaskCategory.ACTIVE),
        BE_ALONE(nbt -> new BeAloneTask(nbt.getInt("timer")), TaskCategory.STATIC),
        BREATHE(nbt -> new BreatheTask(nbt.getInt("timer")), TaskCategory.ACTIVE),
        LIGHT_STOVE(nbt -> new SceneTriggeredTask("light_stove"), TaskCategory.SOOTHING),
        CLEAN_DUST(nbt -> new SceneTriggeredTask("clean_dust"), TaskCategory.ACTIVE),
        TRANSPORT(nbt -> new SceneTriggeredTask("transport"), TaskCategory.ACTIVE),
        PRAY(nbt -> new SceneTriggeredTask("pray"), TaskCategory.SOOTHING),
        PRUNE_BUSH(nbt -> new SceneTriggeredTask("prune_bush"), TaskCategory.ACTIVE),
        HARVEST_CROP(nbt -> new SceneTriggeredTask("harvest_crop"), TaskCategory.ACTIVE),
        CUSTOM(nbt -> new CustomTask(nbt.getString("customName"), nbt.getString("customId")), TaskCategory.NON_REFRESHABLE),
        MANIC(nbt -> new ManicTask(), TaskCategory.NON_REFRESHABLE);
        public enum TaskCategory {
            SOOTHING, ACTIVE, STATIC, NON_REFRESHABLE
        }
        public boolean isSceneTask() {
            if (this.category == TaskCategory.NON_REFRESHABLE)
                return true;
            return switch (this) {
                case BREATHE, LIGHT_STOVE, CLEAN_DUST, TRANSPORT, PRAY, PRUNE_BUSH, HARVEST_CROP -> true;
                default -> false;
            };
        }
        public final @NotNull Function<CompoundTag, TrainTask> setFunction;
        public final TaskCategory category;
        Task(@NotNull Function<CompoundTag, TrainTask> function, TaskCategory category) {
            this.setFunction = function;
            this.category = category;
        }
        private static final List<Task> availableTasksList = List.of(SLEEP, RAED_BOOK, EAT, DRINK, EXERCISE, MEDITATE, BATHE,
                CHAIR, NOTE_BLOCK, TOILET, BE_ALONE);
        public static List<Task> getAvailableTasksList() { return availableTasksList; }
        private static final List<Task> sceneTasksList = List.of(
                BREATHE, LIGHT_STOVE, CLEAN_DUST, TRANSPORT, PRAY, PRUNE_BUSH, HARVEST_CROP);
        public static List<Task> getSceneTasksList() { return sceneTasksList; }
    }
    public static class SleepTask implements TrainTask {
        private int timer;
        public SleepTask(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (player.isSleeping() && this.timer > 0)
                this.timer--;
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "sleep"; }
        @Override public Task getType() { return Task.SLEEP; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.SLEEP.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class BeAloneTask implements TrainTask {
        private int timer;
        public BeAloneTask(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (this.timer > 0) {
                double radius = 4.0;
                net.minecraft.world.phys.AABB selfBox = player.getBoundingBox();
                double minX = selfBox.minX - radius;
                double minY = selfBox.minY - 3.0;
                double minZ = selfBox.minZ - radius;
                double maxX = selfBox.maxX + radius;
                double maxY = selfBox.maxY + 3.0;
                double maxZ = selfBox.maxZ + radius;
                List<? extends Player> players = player.level().players();
                boolean someoneNear = false;
                for (int i = 0, n = players.size(); i < n; i++) {
                    Player other = players.get(i);
                    if (other != player && !other.isSpectator() && other.isAlive()
                            && other.getBoundingBox().intersects(minX, minY, minZ, maxX, maxY, maxZ)) {
                        someoneNear = true;
                        break;
                    }
                }
                if (!someoneNear) { this.timer--; }
            }
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "be_alone"; }
        @Override public Task getType() { return Task.BE_ALONE; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.BE_ALONE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class OutsideTask implements TrainTask {
        private int timer;
        public OutsideTask(int time) { this.timer = (time <= 0 ? GameConstants.OUTSIDE_TASK_DURATION : time) + 6; }
        @Override public void tick(@NotNull Player player) {
            if (isSkyVisibleAdjacent(player) && this.timer > 0)
                this.timer--;
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "outside"; }
        @Override public Task getType() { return Task.OUTSIDE; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.OUTSIDE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class ReadBookTask implements TrainTask {
        private int timer;
        public ReadBookTask(int time) { this.timer = time; }
        public void setTimer(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (player.containerMenu instanceof LecternMenu && this.timer > 0) { this.timer--; }
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "read_book"; }
        @Override public Task getType() { return Task.RAED_BOOK; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.RAED_BOOK.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class EatTask implements TrainTask {
        public boolean fulfilled = false;
        @Override public boolean isFulfilled(@NotNull Player player) { return this.fulfilled; }
        @Override public String getName() { return "eat"; }
        @Override public Task getType() { return Task.EAT; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.EAT.ordinal());
            return nbt;
        }
    }
    public static class DrinkTask implements TrainTask {
        public boolean fulfilled = false;
        @Override public boolean isFulfilled(@NotNull Player player) { return this.fulfilled; }
        @Override public String getName() { return "drink"; }
        @Override public Task getType() { return Task.DRINK; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.DRINK.ordinal());
            return nbt;
        }
    }
    public static class ExerciseTask implements TrainTask {
        public int timer;
        private final BlockPos.MutableBlockPos posCursor = new BlockPos.MutableBlockPos();
        public ExerciseTask(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (this.timer <= 0) {
                return;
            }
            BlockPos base = player.blockPosition();
            this.posCursor.set(base.getX(), base.getY() - 1, base.getZ());
            if (isExerciseFloor(player.level().getBlockState(this.posCursor).getBlock())) {
                this.timer--;
            }
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "exercise"; }
        @Override public Task getType() { return Task.EXERCISE; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.EXERCISE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class MeditateTask implements TrainTask {
        private int timer;
        public MeditateTask(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (player.isCrouching() && player.getDeltaMovement().lengthSqr() < 0.01 && this.timer > 0) { this.timer--; }
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "meditate"; }
        @Override public Task getType() { return Task.MEDITATE; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.MEDITATE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class NoteBlockTask implements TrainTask {
        private int timer;
        public NoteBlockTask(int time) { this.timer = time; }
        public void trigger() {
            if (this.timer > 0)
                this.timer--;
        }
        @Override public void tick(@NotNull Player player) {
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "note_block"; }
        @Override public Task getType() { return Task.NOTE_BLOCK; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.NOTE_BLOCK.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class ChairTask implements TrainTask {
        private int timer;
        public ChairTask(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (this.timer > 0) {
                var vehicleE = player.getVehicle();
                if (vehicleE != null) {
                    if (isSeat(vehicleE)) { this.timer--; }
                }
            }
        }
        private static boolean isSeat(Entity vehicleE) { return BlockTypeChecker.isSeatEntity(vehicleE); }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "chair"; }
        @Override public Task getType() { return Task.CHAIR; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.CHAIR.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class ToiletTask implements TrainTask {
        private int timer;
        public ToiletTask(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (this.timer > 0) {
                var vehicleE = player.getVehicle();
                if (vehicleE != null) {
                    if (vehicleE instanceof SeatEntity entity) {
                        var seatPos = entity.getSeatPos();
                        if (seatPos != null) {
                            BlockState seatBlockState = player.level().getBlockState(seatPos);
                            if (seatBlockState.getBlock() instanceof ToiletBlock) { this.timer--; }
                        }
                    }
                }
            }
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "toilet"; }
        @Override public Task getType() { return Task.TOILET; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.TOILET.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class BatheTask implements TrainTask {
        private int timer;
        private final BlockPos.MutableBlockPos posCursor = new BlockPos.MutableBlockPos();
        public BatheTask(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (this.timer <= 0) {
                return;
            }
            if (player.isInWater()) {
                this.timer--;
            } else {
                BlockPos base = player.blockPosition();
                int x = base.getX();
                int y0 = base.getY();
                int z = base.getZ();
                for (int y = 0; y < 4; y++) {
                    this.posCursor.set(x, y0 + y, z);
                    if (player.level().getBlockState(this.posCursor).is(TMMBlockTags.SPRINKLERS)) {
                        this.timer--;
                        break;
                    }
                }
            }
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "bathe"; }
        @Override public Task getType() { return Task.BATHE; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.BATHE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class BreatheTask implements TrainTask {
        private int timer;
        public BreatheTask(int time) { this.timer = time; }
        @Override public void tick(@NotNull Player player) {
            if (isSkyVisible(player) && this.timer > 0) { this.timer--; }
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.timer <= 0; }
        @Override public String getName() { return "breathe"; }
        @Override public Task getType() { return Task.BREATHE; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.BREATHE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }
    public static class SceneTriggeredTask implements TrainTask {
        private final String name;
        private final Task taskType;
        private boolean fulfilled;
        public SceneTriggeredTask(String name) {
            this.name = name;
            this.taskType = Task.valueOf(name.toUpperCase(Locale.ROOT));
            this.fulfilled = false;
        }
        public void setFulfilled(boolean fulfilled) { this.fulfilled = fulfilled; }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.fulfilled; }
        @Override public String getName() { return name; }
        @Override public Task getType() { return this.taskType; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", this.taskType.ordinal());
            nbt.putString("name", name);
            nbt.putBoolean("fulfilled", fulfilled);
            return nbt;
        }
    }
    public static class CustomTask implements TrainTask {
        private final String customName;
        private final String customId;
        private boolean fulfilled = false;
        public CustomTask(String customName, String customId) {
            this.customName = customName != null ? customName : "自定义任务";
            this.customId = customId != null ? customId : "custom_" + System.currentTimeMillis();
        }
        @Override public boolean isFulfilled(@NotNull Player player) { return this.fulfilled; }
        public void setFulfilled(boolean fulfilled) { this.fulfilled = fulfilled; }
        @Override public String getName() { return this.customName; }
        public String getCustomTaskId() { return this.customId; }
        @Override public Task getType() { return Task.CUSTOM; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.CUSTOM.ordinal());
            nbt.putString("customName", this.customName);
            nbt.putString("customId", this.customId);
            nbt.putBoolean("fulfilled", this.fulfilled);
            return nbt;
        }
    }
    public static class ManicTask implements TrainTask {
        @Override public boolean isFulfilled(Player player) { return false; }
        @Override public String getName() { return "task.manic.name"; }
        @Override public Task getType() { return Task.MANIC; }
        @Override public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.MANIC.ordinal());
            return nbt;
        }
    }
    public interface TrainTask {
        public boolean finishByOther = false;
        default void tick(@NotNull Player player) {
        }
        boolean isFulfilled(Player player);
        String getName();
        default String getCustomTaskId() { return null; }
        Task getType();
        CompoundTag toNbt();
    }
}
