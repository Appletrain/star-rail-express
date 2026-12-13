// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.block_entity;

import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ActionType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ComparisonType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ConditionType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.LogicOperator;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.TriggerAction;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.TriggerCondition;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.WorldTimeType;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Sound static/per-tick query planner for {@link EntityInteractionBlockEntity}.
 *
 * <p>Evaluates the left-associative {@code AND / OR / NAND / NOR} condition chain over a
 * two-range abstract domain {@code (trueRange, falseRange)} where each range is either
 * {@link #IMPOSSIBLE} ({@code -1.0}) or an upper bound on {@code new AABB(pos).inflate(range)}
 * within {@code [0.0, MAX_RANGE]}.</p>
 *
 * <p>Soundness invariant: for any player {@code p} inside {@code new AABB(pos).inflate(MAX_RANGE)}
 * in the tick-start world state {@code W0}, if the full condition chain evaluates to {@code true}
 * for {@code p}, then {@code plan.trueRange >= 0.0} and {@code p.getBoundingBox()} is guaranteed
 * to intersect {@code new AABB(pos).inflate(plan.trueRange)}.</p>
 */
public final class EntityInteractionQueryPlanner {
    public static final double IMPOSSIBLE = -1.0;

    private EntityInteractionQueryPlanner() {}

    public interface WorldSnapshot {
        boolean isGameRunning();
        int getPsychosActive();
        boolean isBlackoutActive();
        boolean isMonitorBroken();
        long getDayTime();
        int getPlayerCount();
        int getAlivePlayerCount();
        boolean hasAnyValidRightClick(boolean triggerOnce);
        boolean isReceivedRedstoneSignal();
    }

    public record Plan(
            double trueRange,
            double falseRange,
            boolean hasClickBlockTriggerOnce,
            boolean hasMutableWorldCondition) {
        public boolean canTriggerAnyPlayer() {
            return trueRange >= 0.0;
        }

        public boolean isNarrowed(double maxRange) {
            return trueRange >= 0.0 && trueRange < maxRange;
        }
    }

    public static Plan planTick(
            List<TriggerCondition> conditions,
            long elapsedGameTime,
            long remainingGameTime,
            int timerTick,
            double maxRange,
            WorldSnapshot world,
            @Nullable byte[] cachedGlobalResults) {
        if (conditions == null || conditions.isEmpty()) {
            return new Plan(IMPOSSIBLE, maxRange, false, false);
        }

        boolean hasClickTriggerOnce = false;
        boolean hasMutableWorldCondition = false;

        double accTrue = 0.0;
        double accFalse = 0.0;

        for (int i = 0, n = conditions.size(); i < n; i++) {
            TriggerCondition c = conditions.get(i);
            if (c.type == ConditionType.CLICK_BLOCK && c.triggerOnce) {
                hasClickTriggerOnce = true;
            }
            if (isMutableWorldCondition(c.type)) {
                hasMutableWorldCondition = true;
            }

            double curTrue;
            double curFalse;
            ConditionType type = c.type;
            if (type == null) {
                curTrue = IMPOSSIBLE;
                curFalse = maxRange;
            } else {
                switch (type) {
                    case DEATH, USE_ITEM, SPEAK -> {
                        curTrue = IMPOSSIBLE;
                        curFalse = maxRange;
                    }
                    case PASS_THROUGH -> {
                        curTrue = 0.0;
                        curFalse = maxRange;
                    }
                    case PROXIMITY_SPHERE, PROXIMITY_LINE -> {
                        if (Double.isNaN(c.value) || c.value < 0.0) {
                            curTrue = IMPOSSIBLE;
                            curFalse = maxRange;
                        } else {
                            curTrue = Math.min(maxRange, c.value);
                            curFalse = maxRange;
                        }
                    }
                    case LOOKING_AT -> {
                        if (Double.isNaN(c.value) || c.value < 0.0) {
                            curTrue = IMPOSSIBLE;
                            curFalse = maxRange;
                        } else {
                            curTrue = Math.min(maxRange, c.value + 1.0);
                            curFalse = maxRange;
                        }
                    }
                    case CLICK_BLOCK -> {
                        if (!world.hasAnyValidRightClick(c.triggerOnce)) {
                            curTrue = IMPOSSIBLE;
                            curFalse = maxRange;
                        } else {
                            curTrue = Math.min(maxRange, 2.0);
                            curFalse = maxRange;
                        }
                    }
                    case STANDING_ON_BLOCK, PLAYER_DAMAGED_BY_PLAYER, PLAYER_DAMAGED_BY_NON_PLAYER -> {
                        if (!Double.isNaN(c.value) && c.value >= 0.0) {
                            curTrue = Math.min(maxRange, c.value);
                            curFalse = maxRange;
                        } else {
                            curTrue = maxRange;
                            curFalse = maxRange;
                        }
                    }
                    case TIMER -> {
                        int intervalTicks = (int) (c.value * 20);
                        boolean matched = intervalTicks > 0 && timerTick % intervalTicks == 0;
                        storeCached(cachedGlobalResults, i, matched);
                        curTrue = matched ? maxRange : IMPOSSIBLE;
                        curFalse = matched ? IMPOSSIBLE : maxRange;
                    }
                    case TIME_ANCHOR -> {
                        if (c.comparison == null) {
                            curTrue = maxRange;
                            curFalse = maxRange;
                        } else {
                            long remainingSeconds = remainingGameTime / 20;
                            long targetSeconds = (long) (c.value * 60);
                            boolean matched = compareLongValue(remainingSeconds, targetSeconds, c.comparison);
                            storeCached(cachedGlobalResults, i, matched);
                            curTrue = matched ? maxRange : IMPOSSIBLE;
                            curFalse = matched ? IMPOSSIBLE : maxRange;
                        }
                    }
                    case ELAPSED_TIME -> {
                        if (c.comparison == null) {
                            curTrue = maxRange;
                            curFalse = maxRange;
                        } else {
                            long elapsedSeconds = elapsedGameTime / 20;
                            long targetSeconds = (long) (c.value * 60);
                            boolean matched = compareLongValue(elapsedSeconds, targetSeconds, c.comparison);
                            storeCached(cachedGlobalResults, i, matched);
                            curTrue = matched ? maxRange : IMPOSSIBLE;
                            curFalse = matched ? IMPOSSIBLE : maxRange;
                        }
                    }
                    case REDSTONE_SIGNAL -> {
                        boolean matched = world.isReceivedRedstoneSignal();
                        storeCached(cachedGlobalResults, i, matched);
                        curTrue = matched ? maxRange : IMPOSSIBLE;
                        curFalse = matched ? IMPOSSIBLE : maxRange;
                    }
                    case WORLD_TIME -> {
                        if (c.worldTimeType == null) {
                            curTrue = maxRange;
                            curFalse = maxRange;
                        } else {
                            boolean matched = matchWorldTime(world.getDayTime(), c.worldTimeType);
                            storeCached(cachedGlobalResults, i, matched);
                            curTrue = matched ? maxRange : IMPOSSIBLE;
                            curFalse = matched ? IMPOSSIBLE : maxRange;
                        }
                    }
                    case GAME_RUNNING -> {
                        boolean matched = world.isGameRunning();
                        storeCached(cachedGlobalResults, i, matched);
                        curTrue = matched ? maxRange : IMPOSSIBLE;
                        curFalse = matched ? IMPOSSIBLE : maxRange;
                    }
                    case PSYCHOS_ACTIVE -> {
                        if (c.comparison == null) {
                            curTrue = maxRange;
                            curFalse = maxRange;
                        } else {
                            boolean matched = compareIntValue(world.getPsychosActive(), c.value, c.comparison);
                            storeCached(cachedGlobalResults, i, matched);
                            curTrue = matched ? maxRange : IMPOSSIBLE;
                            curFalse = matched ? IMPOSSIBLE : maxRange;
                        }
                    }
                    case IS_BLACKOUT -> {
                        boolean matched = world.isBlackoutActive();
                        storeCached(cachedGlobalResults, i, matched);
                        curTrue = matched ? maxRange : IMPOSSIBLE;
                        curFalse = matched ? IMPOSSIBLE : maxRange;
                    }
                    case IS_MONITOR_BROKEN -> {
                        boolean matched = world.isMonitorBroken();
                        storeCached(cachedGlobalResults, i, matched);
                        curTrue = matched ? maxRange : IMPOSSIBLE;
                        curFalse = matched ? IMPOSSIBLE : maxRange;
                    }
                    case PLAYER_COUNT -> {
                        if (c.comparison == null) {
                            curTrue = maxRange;
                            curFalse = maxRange;
                        } else {
                            boolean matched = compareIntValue(world.getPlayerCount(), c.value, c.comparison);
                            storeCached(cachedGlobalResults, i, matched);
                            curTrue = matched ? maxRange : IMPOSSIBLE;
                            curFalse = matched ? IMPOSSIBLE : maxRange;
                        }
                    }
                    case ALIVE_PLAYERS -> {
                        if (c.comparison == null) {
                            curTrue = maxRange;
                            curFalse = maxRange;
                        } else {
                            boolean matched = compareIntValue(world.getAlivePlayerCount(), c.value, c.comparison);
                            storeCached(cachedGlobalResults, i, matched);
                            curTrue = matched ? maxRange : IMPOSSIBLE;
                            curFalse = matched ? IMPOSSIBLE : maxRange;
                        }
                    }
                    default -> {
                        // Player-dependent, probabilistic, or expensive ENTITY_COUNT: stay sound.
                        curTrue = maxRange;
                        curFalse = maxRange;
                    }
                }
            }

            if (i == 0) {
                accTrue = curTrue;
                accFalse = curFalse;
            } else {
                LogicOperator op = conditions.get(i - 1).logicOperator;
                if (op == null) {
                    op = LogicOperator.AND;
                }
                double nextTrue;
                double nextFalse;
                switch (op) {
                    case AND -> {
                        nextTrue = intersectRange(accTrue, curTrue);
                        nextFalse = unionRange(accFalse, curFalse);
                    }
                    case OR -> {
                        nextTrue = unionRange(accTrue, curTrue);
                        nextFalse = intersectRange(accFalse, curFalse);
                    }
                    case NAND -> {
                        nextTrue = unionRange(accFalse, curFalse);
                        nextFalse = intersectRange(accTrue, curTrue);
                    }
                    case NOR -> {
                        nextTrue = intersectRange(accFalse, curFalse);
                        nextFalse = unionRange(accTrue, curTrue);
                    }
                    default -> {
                        nextTrue = maxRange;
                        nextFalse = maxRange;
                    }
                }
                accTrue = nextTrue;
                accFalse = nextFalse;
            }
        }

        return new Plan(accTrue, accFalse, hasClickTriggerOnce, hasMutableWorldCondition);
    }

    public static boolean actionsRequireMidTickExpansion(List<TriggerAction> actions, boolean hasMutableWorldCondition) {
        if (actions == null || actions.isEmpty()) {
            return false;
        }
        for (int i = 0, n = actions.size(); i < n; i++) {
            TriggerAction action = actions.get(i);
            if (action == null || action.type == null) {
                continue;
            }
            ActionType type = action.type;
            if (type == ActionType.EXECUTE_COMMAND || type == ActionType.RESURRECT) {
                return true;
            }
            if (type == ActionType.TELEPORT && action.teleportTarget != 0) {
                return true;
            }
            if (hasMutableWorldCondition && canMutateWorldCondition(type)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isCacheableWorldCondition(@Nullable ConditionType type) {
        if (type == null) {
            return false;
        }
        return switch (type) {
            case TIMER, TIME_ANCHOR, ELAPSED_TIME, REDSTONE_SIGNAL, WORLD_TIME,
                    GAME_RUNNING, PSYCHOS_ACTIVE, IS_BLACKOUT, IS_MONITOR_BROKEN,
                    PLAYER_COUNT, ALIVE_PLAYERS, ENTITY_COUNT -> true;
            default -> false;
        };
    }

    private static boolean isMutableWorldCondition(@Nullable ConditionType type) {
        if (type == null) {
            return false;
        }
        return switch (type) {
            case REDSTONE_SIGNAL, WORLD_TIME, GAME_RUNNING, PSYCHOS_ACTIVE,
                    IS_BLACKOUT, IS_MONITOR_BROKEN, PLAYER_COUNT, ALIVE_PLAYERS,
                    ENTITY_COUNT -> true;
            default -> false;
        };
    }

    private static boolean canMutateWorldCondition(ActionType type) {
        return switch (type) {
            case EXECUTE_COMMAND, FORCE_KILL, DAMAGE_DEATH, RESURRECT, PSYCHO_MODE, CURE_PSYCHO,
                    BLACKOUT, END_BLACKOUT, MONITOR_BROKEN, FIX_MONITOR, CLEAR_ENTITIES,
                    OUTPUT_REDSTONE, GAME_WIN, ROLE_CUSTOM_WIN, TRIGGER_SABOTAGE -> true;
            default -> false;
        };
    }

    private static void storeCached(@Nullable byte[] cache, int index, boolean value) {
        if (cache != null && index >= 0 && index < cache.length) {
            cache[index] = value ? (byte) 2 : (byte) 1;
        }
    }

    static double intersectRange(double a, double b) {
        if (a < 0.0 || b < 0.0) {
            return IMPOSSIBLE;
        }
        return Math.min(a, b);
    }

    static double unionRange(double a, double b) {
        if (a < 0.0) {
            return b;
        }
        if (b < 0.0) {
            return a;
        }
        return Math.max(a, b);
    }

    public static boolean matchWorldTime(long dayTime, WorldTimeType worldTimeType) {
        long time = dayTime % 24000;
        return switch (worldTimeType) {
            case DAY -> time >= 0 && time < 12000;
            case NOON -> time >= 5000 && time < 7000;
            case SUNSET -> time >= 12000 && time < 13000;
            case NIGHT -> time >= 13000 || time < 0;
            case MIDNIGHT -> time >= 17000 && time < 19000;
        };
    }

    public static boolean compareLongValue(long actual, long target, ComparisonType comparison) {
        return switch (comparison) {
            case EQUALS -> actual == target;
            case GREATER -> actual > target;
            case LESS -> actual < target;
            case GREATER_EQUAL -> actual >= target;
            case LESS_EQUAL -> actual <= target;
        };
    }

    public static boolean compareIntValue(int actual, double target, ComparisonType comparison) {
        int targetInt = (int) target;
        return switch (comparison) {
            case EQUALS -> actual == targetInt;
            case GREATER -> actual > targetInt;
            case LESS -> actual < targetInt;
            case GREATER_EQUAL -> actual >= targetInt;
            case LESS_EQUAL -> actual <= targetInt;
        };
    }
}
