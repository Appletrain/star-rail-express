package io.wifi.starrailexpress.contract.combat;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 服务端枪械与近战事件。安全检查先于角色改写，拒绝后停止派发。
 * 已结算的枪击仅通过 {@link #AFTER_GUN_FIRED} 通知观察者。
 */
public final class WeaponCombatEvents {

    /** 阶段 1：安全校验、假道具拦截、决斗外锁定、技能目标守卫（最高优先级短路） */
    public static final ResourceLocation PHASE_SECURITY_GUARD =
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "10_security_guard");

    /** 阶段 2：角色机制改写（黑警消音、赏金左轮重定向、狂暴/处决者掉枪覆写、蓄力倍率修正） */
    public static final ResourceLocation PHASE_ROLE_MECHANIC =
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "20_role_mechanic");

    /** 阶段 3：默认业务扩展阶段 */
    public static final ResourceLocation PHASE_DEFAULT = Event.DEFAULT_PHASE;

    /** 阶段 4：只读遥测采集（habitrain-core 3D 回放录制、habitrain-skins 命中/击杀表现统计） */
    public static final ResourceLocation PHASE_TELEMETRY =
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "90_telemetry");

    private WeaponCombatEvents() {}

    /** Server-side ordinary and tipped arrows after safety checks. Returning true consumes
     * the hit. SRE discards the arrow and skips all remaining role and vanilla handling. */
    public interface ArrowHit {
        boolean handle(ServerPlayer shooter, ServerPlayer target, net.minecraft.world.entity.projectile.Arrow arrow);
    }

    public static final Event<ArrowHit> ARROW_HIT = EventFactory.createArrayBacked(
            ArrowHit.class, listeners -> (shooter, target, arrow) -> {
                for (var listener : listeners) if (listener.handle(shooter, target, arrow)) return true;
                return false;
            });

    /**
     * Determines whether a player is permitted to load, shoot, or trigger a poison arrow
     * ({@code minecraft:tipped_arrow} carrying {@code minecraft:poison}).
     *
     * <p>Evaluated on both client (draw/load ammo selection) and server (authoritative
     * firing and impact guards). Built-in roles (Elf, Hunter) are granted by SRE; addon
     * roles (e.g. Changhong Xian) register here.</p>
     */
    @FunctionalInterface
    public interface PoisonArrowPermission {
        boolean allow(net.minecraft.world.entity.player.Player shooter, ItemStack arrowStack);
    }

    public static final Event<PoisonArrowPermission> ALLOW_POISON_ARROW = EventFactory.createArrayBacked(
            PoisonArrowPermission.class, listeners -> (shooter, arrowStack) -> {
                for (var listener : listeners) if (listener.allow(shooter, arrowStack)) return true;
                return false;
            });

    // =========================================================================
    // 1. 远程枪械开火契约 (Revolver / Sniper / Bandit / 015 / Executioner / ShortShotgun)
    // =========================================================================

    public enum GunKind { REVOLVER, SNIPER, BANDIT, ZERO_ONE_FIVE, EXECUTIONER, SHORT_SHOTGUN }

    public record GunFireContext(
            ServerPlayer shooter,
            InteractionHand hand,
            ItemStack weaponStack,
            ResourceLocation weaponTypeId,
            Vec3 muzzleOrigin,
            Vec3 lookDirection,
            @Nullable Entity initialRaytracedTarget,
            long serverGameTime,
            GunKind kind,
            double fanRange
    ) {}

    /**
     * Java 21 代数数据类型：明确表达放行（支持链式不可变改写）或服务端权威拒绝。
     */
    public sealed interface FireVerdict permits FireVerdict.Proceed, FireVerdict.Cancel {

        record Proceed(
                @Nullable Entity resolvedTarget,
                boolean suppressSound,
                boolean suppressMuzzleFlash,
                boolean suppressTracer,
                boolean consumeAmmoOrDurability,
                float cooldownMultiplier,
                boolean dropBrokenWeaponOnMiss
        ) implements FireVerdict {

            public static Proceed defaults(@Nullable Entity target) {
                return new Proceed(target, false, false, false, true, 1.0f, false);
            }

            /** 黑警消音器专用快捷构造：一键静默开火音效、枪口火光与服务端弹道轨迹 */
            public Proceed withSuppressedAudioAndVisuals() {
                return new Proceed(
                        resolvedTarget,
                        true,
                        true,
                        true,
                        consumeAmmoOrDurability,
                        cooldownMultiplier,
                        dropBrokenWeaponOnMiss
                );
            }

            public Proceed withTarget(@Nullable Entity newTarget) {
                return new Proceed(
                        newTarget,
                        suppressSound,
                        suppressMuzzleFlash,
                        suppressTracer,
                        consumeAmmoOrDurability,
                        cooldownMultiplier,
                        dropBrokenWeaponOnMiss
                );
            }

            public Proceed withCooldownMultiplier(float multiplier) {
                return new Proceed(
                        resolvedTarget,
                        suppressSound,
                        suppressMuzzleFlash,
                        suppressTracer,
                        consumeAmmoOrDurability,
                        Math.max(0.0f, multiplier),
                        dropBrokenWeaponOnMiss
                );
            }
        }

        /**
         * 权威拦截本次开火（如表演者假道具枪、决斗期攻击局外人、时停/目标守卫拦截）。
         *
         * @param stillApplyCooldown 是否依然进入武器冷却（假道具枪为 true 以维持伪装表现）
         * @param playDryFireClick   是否向射手客户端播放空仓卡壳反馈音效
         * @param dropBrokenWeapon   是否强制掉落损毁武器
         * @param rejectTranslationKey 可选拒绝提示翻译键（null 则静默拦截）
         */
        record Cancel(
                boolean stillApplyCooldown,
                boolean playDryFireClick,
                boolean dropBrokenWeapon,
                @Nullable String rejectTranslationKey
        ) implements FireVerdict {
            public static Cancel silentBlock() {
                return new Cancel(false, false, false, null);
            }

            public static Cancel fakePropDisarm() {
                return new Cancel(true, true, false, null);
            }
        }
    }

    @FunctionalInterface
    public interface BeforeGunFire {
        FireVerdict onBeforeGunFire(GunFireContext ctx, FireVerdict.Proceed current);
    }

    @FunctionalInterface
    public interface AfterGunFired {
        void onAfterGunFired(GunFireContext ctx, FireVerdict.Proceed appliedVerdict, boolean targetEliminated);
    }

    public static final Event<BeforeGunFire> BEFORE_GUN_FIRE = EventFactory.createArrayBacked(
            BeforeGunFire.class,
            listeners -> (ctx, initial) -> {
                FireVerdict.Proceed acc = initial;
                for (BeforeGunFire listener : listeners) {
                    FireVerdict next = listener.onBeforeGunFire(ctx, acc);
                    if (next instanceof FireVerdict.Cancel cancel) {
                        return cancel;
                    }
                    if (next instanceof FireVerdict.Proceed updated) {
                        acc = updated;
                    }
                }
                return acc;
            }
    );

    public static final Event<AfterGunFired> AFTER_GUN_FIRED = EventFactory.createArrayBacked(
            AfterGunFired.class,
            listeners -> (ctx, applied, eliminated) -> {
                for (AfterGunFired listener : listeners) {
                    listener.onAfterGunFired(ctx, applied, eliminated);
                }
            }
    );

    // =========================================================================
    // 2. 近战刺杀 / 飞刀投掷 / 球棒挥击契约 (KnifeStabPayload / ThrowingKnife / Bat)
    // =========================================================================

    /** A non-player target can own stab resolution, including validating hand, cooldown and durability. */
    public interface KnifeTarget {
        void stab(ServerPlayer attacker);
    }

    /** Only dispatched for a server-validated shot. These targets own their hit response. */
    public interface GunTarget {}

    public enum MeleeActionKind {
        KNIFE_STAB,
        KNIFE_CHARGE_START,
        THROWING_KNIFE_LAUNCH,
        BLUNT_STRIKE
    }

    public record MeleeCombatContext(
            ServerPlayer attacker,
            InteractionHand hand,
            ItemStack weaponStack,
            MeleeActionKind actionKind,
            @Nullable Entity target,
            int baseCooldownTicks,
            long serverGameTime
    ) {}

    public sealed interface StabVerdict permits StabVerdict.Proceed, StabVerdict.Cancel {
        record Proceed(
                @Nullable Entity resolvedTarget,
                int resolvedCooldownTicks,
                boolean consumeWeaponStack,
                boolean bypassMeleeImmunity
        ) implements StabVerdict {
            public static Proceed defaults(@Nullable Entity target, int cooldownTicks) {
                return new Proceed(target, cooldownTicks, false, false);
            }
        }

        record Cancel(boolean resetChargeState, int penaltyCooldownTicks, @Nullable String rejectTranslationKey)
                implements StabVerdict {}
    }

    @FunctionalInterface
    public interface BeforeMeleeCombat {
        StabVerdict onBeforeMelee(MeleeCombatContext ctx, StabVerdict.Proceed current);
    }

    public static final Event<BeforeMeleeCombat> BEFORE_MELEE_COMBAT = EventFactory.createArrayBacked(
            BeforeMeleeCombat.class,
            listeners -> (ctx, initial) -> {
                StabVerdict.Proceed acc = initial;
                for (BeforeMeleeCombat listener : listeners) {
                    StabVerdict next = listener.onBeforeMelee(ctx, acc);
                    if (next instanceof StabVerdict.Cancel cancel) {
                        return cancel;
                    }
                    if (next instanceof StabVerdict.Proceed updated) {
                        acc = updated;
                    }
                }
                return acc;
            }
    );

    static {
        BEFORE_GUN_FIRE.addPhaseOrdering(PHASE_SECURITY_GUARD, PHASE_ROLE_MECHANIC);
        BEFORE_GUN_FIRE.addPhaseOrdering(PHASE_ROLE_MECHANIC, PHASE_DEFAULT);
        BEFORE_GUN_FIRE.addPhaseOrdering(PHASE_DEFAULT, PHASE_TELEMETRY);

        AFTER_GUN_FIRED.addPhaseOrdering(PHASE_SECURITY_GUARD, PHASE_ROLE_MECHANIC);
        AFTER_GUN_FIRED.addPhaseOrdering(PHASE_ROLE_MECHANIC, PHASE_DEFAULT);
        AFTER_GUN_FIRED.addPhaseOrdering(PHASE_DEFAULT, PHASE_TELEMETRY);
        BEFORE_MELEE_COMBAT.addPhaseOrdering(PHASE_SECURITY_GUARD, PHASE_ROLE_MECHANIC);
        BEFORE_MELEE_COMBAT.addPhaseOrdering(PHASE_ROLE_MECHANIC, PHASE_DEFAULT);
        BEFORE_MELEE_COMBAT.addPhaseOrdering(PHASE_DEFAULT, PHASE_TELEMETRY);
    }
}
