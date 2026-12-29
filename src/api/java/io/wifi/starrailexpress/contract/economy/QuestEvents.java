package io.wifi.starrailexpress.contract.economy;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;

public final class QuestEvents {
    private QuestEvents() {}

    /** Choose an eligible task by name, or return null for normal selection.
     * Weights include mood and prior modifiers. Interaction blocks supply equal weights. */
    public interface TaskSelection {
        String choose(Player player, java.util.Map<String, Float> candidates);
    }
    public static final Event<TaskSelection> SELECT_TASK = EventFactory.createArrayBacked(
            TaskSelection.class, listeners -> (player, candidates) -> {
                var view = java.util.Collections.unmodifiableMap(candidates);
                for (var listener : listeners) {
                    String task = listener.choose(player, view);
                    if (task != null && candidates.containsKey(task)) return task;
                }
                return null;
            });

    public interface RoundQuest { void accept(ServerPlayer player, String quest); }
    public static final Event<RoundQuest> ROUND_QUEST = EventFactory.createArrayBacked(
            RoundQuest.class, listeners -> (player, quest) -> {
                for (var listener : listeners) listener.accept(player, quest);
            });

    public interface Weight { float weight(Player player, String task, float current); }
    public interface Reward { int modify(Player player, String task, int current); }
    public interface Gate { boolean allow(Player player); }
    public interface Complete { void complete(ServerPlayer player); }
    public interface Finish { void finish(Player player, String quest, int streak, boolean parallel); }
    public interface Takeover { boolean handled(Player player, String quest, int streak, boolean parallel); }
    public interface Minigame { void complete(ServerPlayer player, BlockPos pos, int reward, String id); }

    public static final Event<RoundQuest> TASK_FULFILLED = EventFactory.createArrayBacked(
            RoundQuest.class, listeners -> (player, task) -> {
                for (var listener : listeners) listener.accept(player, task);
            });
    public static final Event<Weight> MODIFY_TASK_WEIGHT = EventFactory.createArrayBacked(
            Weight.class, listeners -> (player, task, weight) -> {
                for (var listener : listeners) weight = listener.weight(player, task, weight);
                return Float.isFinite(weight) ? Math.max(0, weight) : 0;
            });
    public static final Event<Reward> MODIFY_QUEST_REWARD = EventFactory.createArrayBacked(
            Reward.class, listeners -> (player, task, reward) -> {
                for (var listener : listeners) reward = listener.modify(player, task, reward);
                return reward;
            });

    // A successful takeover owns all side effects, including its own post-settlement callbacks.
    public static final Event<Takeover> TAKE_OVER_QUEST = EventFactory.createArrayBacked(
            Takeover.class, listeners -> (player, task, streak, parallel) -> {
                for (var listener : listeners) if (listener.handled(player, task, streak, parallel)) return true;
                return false;
            });
    public static final Event<Finish> AFTER_QUEST = EventFactory.createArrayBacked(
            Finish.class, listeners -> (player, task, streak, parallel) -> {
                for (var listener : listeners) listener.finish(player, task, streak, parallel);
            });
    public static final Event<Complete> NEARBY_TASK_COMPLETE = EventFactory.createArrayBacked(
            Complete.class, listeners -> player -> {
                for (var listener : listeners) listener.complete(player);
            });
    public static final Event<Minigame> AFTER_MINIGAME = EventFactory.createArrayBacked(
            Minigame.class, listeners -> (player, pos, reward, id) -> {
                for (var listener : listeners) listener.complete(player, pos, reward, id);
            });

    public static final Event<Gate> ALLOW_MINIGAME = gate();
    public static final Event<Gate> ALLOW_KILLER_MINIGAME_REWARD = gate();
    public static final Event<Gate> ALLOW_SKILL_USE = gate();

    private static Event<Gate> gate() {
        return EventFactory.createArrayBacked(Gate.class, listeners -> player -> {
            for (var listener : listeners) if (!listener.allow(player)) return false;
            return true;
        });
    }

    public interface RewardRule { int adjust(Player player, String task, int amount, boolean parallel); }
    public static final Event<RewardRule> ADJUST_REWARD = EventFactory.createArrayBacked(RewardRule.class,
            listeners -> (player, task, amount, parallel) -> {
                for (var listener : listeners) amount = listener.adjust(player, task, amount, parallel);
                return amount;
            });
}
