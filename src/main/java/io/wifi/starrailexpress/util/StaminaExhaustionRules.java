// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;

/**
 * 体力耗尽后的「20% 力竭滞回（Exhaustion Hysteresis）」状态机与双端共用规则。
 *
 * <ul>
 *   <li>正常未耗尽时，玩家在任意 {@code > 0} 体力区间（含 0–20%）均可自由起跑或继续疾跑；</li>
 *   <li>一旦体力归零，即进入力竭锁定态并打断疾跑，必须恢复至最大体力的 {@value #EXHAUSTION_RECOVERY_RATIO}（20%）以上方可重新起跑；</li>
 *   <li>大厅、非对局、非存活生存态、无限体力角色/药效或重置哨兵（{@code < 0}）均会立即解除力竭锁定。</li>
 * </ul>
 */
public final class StaminaExhaustionRules {

    /** 力竭解锁阈值比例（与默认体力条最左侧第一格 20% 严格对齐）。 */
    public static final float EXHAUSTION_RECOVERY_RATIO = 0.20f;

    /** 浮点累加容差，避免如 0.4f 累加 50 次在 20.0 处因精度误差多卡 1 tick。 */
    private static final float THRESHOLD_EPSILON = 1.0e-4f;

    /** 单 tick 状态推进结果。 */
    public record StepResult(float stamina, boolean exhausted, boolean stopSprinting) {
    }

    private StaminaExhaustionRules() {
    }

    /** 计算给定有限最大体力对应的力竭解锁阈值；无限或无效上限返回 {@code 0f}。 */
    public static float unlockThreshold(float maxStamina) {
        if (!Float.isFinite(maxStamina) || maxStamina <= 0f || maxStamina >= Integer.MAX_VALUE) {
            return 0f;
        }
        return maxStamina * EXHAUSTION_RECOVERY_RATIO;
    }

    /** 判断当前体力值是否已恢复到力竭解锁线（≥ 20%）以上。 */
    public static boolean hasRecoveredFromExhaustion(float stamina, float maxStamina) {
        float threshold = unlockThreshold(maxStamina);
        if (threshold <= 0f) {
            return true;
        }
        return Float.isFinite(stamina) && (stamina + THRESHOLD_EPSILON) >= threshold;
    }

    /**
     * 推进单 tick 体力与力竭状态（纯函数，双端共用且可直接无头单测）。
     */
    public static StepResult step(float currentStamina, boolean currentlyExhausted, boolean sprinting,
                                  float maxStamina, float recoveryRate) {
        if (!Float.isFinite(maxStamina) || maxStamina <= 0f || maxStamina >= Integer.MAX_VALUE) {
            return new StepResult(currentStamina, false, false);
        }
        // -1 等负值哨兵表示刚完成对局/角色重置，初始化为满体力且非力竭
        if (!Float.isFinite(currentStamina) || currentStamina < 0f) {
            return new StepResult(maxStamina, false, false);
        }

        float clamped = Math.min(Math.max(currentStamina, 0f), maxStamina);
        float safeRecovery = (Float.isFinite(recoveryRate) && recoveryRate > 0f) ? recoveryRate : 0f;

        if (currentlyExhausted) {
            float nextStamina = Math.min(clamped + safeRecovery, maxStamina);
            boolean stillExhausted = !hasRecoveredFromExhaustion(nextStamina, maxStamina);
            return new StepResult(nextStamina, stillExhausted, sprinting);
        }

        if (sprinting) {
            float nextStamina = Math.max(clamped - 1f, 0f);
            boolean enteredExhaustion = nextStamina <= 0f;
            return new StepResult(nextStamina, enteredExhaustion, enteredExhaustion);
        }

        float nextStamina = Math.min(clamped + safeRecovery, maxStamina);
        return new StepResult(nextStamina, false, false);
    }

    /**
     * 处理外部写入体力值（指令、技能扣体/回体、滑索、士力架、重置等）后的力竭状态迁移。
     */
    public static boolean resolveExhaustedAfterExternalSet(float newStamina, boolean currentlyExhausted,
                                                           float maxStamina, boolean finiteStaminaActive) {
        if (!finiteStaminaActive || !Float.isFinite(maxStamina) || maxStamina <= 0f || maxStamina >= Integer.MAX_VALUE) {
            return false;
        }
        if (!Float.isFinite(newStamina) || newStamina < 0f) {
            return false;
        }
        if (newStamina <= 0f) {
            return true;
        }
        if (currentlyExhausted && hasRecoveredFromExhaustion(newStamina, maxStamina)) {
            return false;
        }
        return currentlyExhausted;
    }

    /**
     * 解析玩家当前是否处于受有限体力池约束的局内状态；若是则返回有效最大体力（含药效倍率），否则返回 {@code 0f}。
     */
    public static float resolveActiveFiniteMaxStamina(Player player) {
        if (player == null || player.level() == null || SRE.isLobby) {
            return 0f;
        }
        SREGameWorldComponent gameComponent = CollisionRuntimeCache.getGameWorld(player);
        if (gameComponent == null || !gameComponent.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return 0f;
        }
        SRERole role = CollisionRuntimeCache.getPlayerRole(player);
        if (role == null) {
            return 0f;
        }
        int baseMax = role.getMaxSprintTime(player);
        if (baseMax <= 0 || baseMax == Integer.MAX_VALUE || ModEffects.hasInfiniteStamina(player)) {
            return 0f;
        }
        float max = baseMax * ModEffects.getStaminaCapacityMultiplier(player);
        return (Float.isFinite(max) && max > 0f) ? max : 0f;
    }

    /**
     * 判断玩家当前是否因体力力竭而被禁止起跑/维持疾跑（具备陈旧状态自愈能力）。
     */
    public static boolean isSprintBlockedByExhaustion(Player player) {
        if (!(player instanceof PlayerStaminaGetter getter)) {
            return false;
        }
        if (!getter.starrailexpress$isStaminaExhausted()) {
            return false;
        }
        float maxStamina = resolveActiveFiniteMaxStamina(player);
        if (maxStamina <= 0f) {
            getter.starrailexpress$setStaminaExhausted(false);
            return false;
        }
        float current = getter.starrailexpress$getStamina();
        if (current < 0f || hasRecoveredFromExhaustion(current, maxStamina)) {
            getter.starrailexpress$setStaminaExhausted(false);
            return false;
        }
        return true;
    }
}
