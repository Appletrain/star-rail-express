package io.wifi.starrailexpress.contract.economy;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 服务端余额与购买事件。先执行限制和修正，再按实际余额变化通知观察者。
 * 购买成功后才触发 {@link #PURCHASE_COMMITTED}，免费购买也会触发。
 */
public final class EconomyEvents {

    public static final ResourceLocation ADDITION = ResourceLocation.fromNamespaceAndPath("starrailexpress", "add");
    public static final ResourceLocation REPLACEMENT = ResourceLocation.fromNamespaceAndPath("starrailexpress", "set");

    public static final ResourceLocation PHASE_RESTRICTION =
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "10_restriction");
    public static final ResourceLocation PHASE_MODIFIER =
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "20_modifier");
    public static final ResourceLocation PHASE_LEDGER_AUDIT =
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "90_ledger_audit");

    private EconomyEvents() {}

    /** 标准化流水科目：直接满足 habitrain-lottery MatchDetailRecorder 细粒度对账需求 */
    public enum LedgerCategory {
        INITIAL_GRANT,
        QUEST_REWARD,
        MINIGAME_REWARD,
        NATURAL_PASSIVE_INCOME,
        ROLE_PASSIVE_INCOME,
        KILL_BOUNTY,
        GOLD_INGOT_PICKUP,
        SHOP_PURCHASE,
        ROLE_SKILL_COST,
        THEFT_OR_ROBBERY,
        BANK_PASSBOOK_TRANSFER,
        MODIFIER_EFFECT,
        ADMIN_OR_REFUND
    }

    public record BalanceMutationContext(
            ServerPlayer player,
            int oldBalance,
            int requestedDelta,
            int defaultMinBalanceFloor,
            LedgerCategory category,
            ResourceLocation sourceId,
            @Nullable ServerPlayer counterparty
    ) {}

    public record BalanceMutationPlan(int adjustedDelta, int minBalanceFloor) {
        public int applyTo(int balance) {
            return Math.clamp((long) balance + adjustedDelta, minBalanceFloor, Integer.MAX_VALUE);
        }
        public BalanceMutationPlan withDelta(int newDelta) {
            return new BalanceMutationPlan(newDelta, minBalanceFloor);
        }

        public BalanceMutationPlan withMinFloor(int newMinFloor) {
            return new BalanceMutationPlan(adjustedDelta, newMinFloor);
        }
    }

    /**
     * 余额变更前修正器：
     * - 紫苑 (Shion)：当 category != BANK_PASSBOOK_TRANSFER 且 adjustedDelta > 0 时可归零，或放开 minBalanceFloor = -9999
     * - 贪婪 / 富豪 / 会计：按 category 对正收入乘算系数
     * - 银行存折保护：当 category == THEFT_OR_ROBBERY 时限制最大可盗取现金
     */
    @FunctionalInterface
    public interface ModifyBalanceMutation {
        BalanceMutationPlan modifyMutation(BalanceMutationContext ctx, BalanceMutationPlan current);
    }

    /**
     * 余额落账后的权威只读流水通知（仅在 appliedDelta != 0 时触发）。
     */
    @FunctionalInterface
    public interface BalanceCommitted {
        void onBalanceCommitted(BalanceMutationContext ctx, int appliedDelta, int newBalance);
    }

    public static final Event<ModifyBalanceMutation> MODIFY_BALANCE_MUTATION = EventFactory.createArrayBacked(
            ModifyBalanceMutation.class,
            listeners -> (ctx, initial) -> {
                BalanceMutationPlan current = initial;
                for (ModifyBalanceMutation listener : listeners) {
                    current = listener.modifyMutation(ctx, current);
                }
                return current;
            }
    );

    public static final Event<BalanceCommitted> BALANCE_COMMITTED = EventFactory.createArrayBacked(
            BalanceCommitted.class,
            listeners -> (ctx, appliedDelta, newBalance) -> {
                for (BalanceCommitted listener : listeners) {
                    listener.onBalanceCommitted(ctx, appliedDelta, newBalance);
                }
            }
    );

    // =========================================================================
    // 商店购买前置拦截与即时生效商品协议
    // =========================================================================

    /** Marker for the actual offer. The contract stays independent of the game implementation. */
    public interface Offer {}

    public record ShopPurchaseContext(
            ServerPlayer buyer,
            ResourceLocation shopEntryId,
            int slotIndex,
            int basePrice,
            ItemStack previewStack,
            long serverGameTime,
            Offer offer,
            java.util.function.Consumer<Runnable> afterSuccess
    ) {}

    public interface PurchaseGate {
        boolean allow(ShopPurchaseContext ctx, int finalPrice);
    }
    public interface PurchaseCommitted {
        void committed(ShopPurchaseContext ctx, int finalPrice);
    }

    public static final Event<PurchaseGate> ALLOW_PURCHASE = EventFactory.createArrayBacked(
            PurchaseGate.class, listeners -> (ctx, price) -> {
                for (var listener : listeners) if (!listener.allow(ctx, price)) return false;
                return true;
            });
    public static final Event<PurchaseCommitted> PURCHASE_COMMITTED = EventFactory.createArrayBacked(
            PurchaseCommitted.class, listeners -> (ctx, price) -> {
                for (var listener : listeners) listener.committed(ctx, price);
            });

    /** Fallible effects can veto the debit when activation fails after the offer has been validated. */
    @FunctionalInterface
    public interface CheckedEffect extends Runnable {
        boolean activate();
        @Override default void run() { activate(); }
    }

    public sealed interface ShopPurchaseVerdict
            permits ShopPurchaseVerdict.AllowStandardItem,
                    ShopPurchaseVerdict.AllowInstantEffect,
                    ShopPurchaseVerdict.Deny {

        default int finalPrice() {
            return switch (this) {
                case AllowStandardItem item -> item.finalPrice();
                case AllowInstantEffect effect -> effect.finalPrice();
                case Deny denied -> throw new IllegalStateException("No price for a denied purchase");
            };
        }
        default int postPurchaseCooldownTicks() {
            return switch (this) {
                case AllowStandardItem item -> item.postPurchaseCooldownTicks();
                case AllowInstantEffect effect -> effect.postPurchaseCooldownTicks();
                case Deny denied -> throw new IllegalStateException("No cooldown for a denied purchase");
            };
        }

        /** 正常扣除 finalPrice 并发放堆栈至背包 */
        record AllowStandardItem(int finalPrice, ItemStack grantedStack, int postPurchaseCooldownTicks)
                implements ShopPurchaseVerdict {}

        /** 扣除 finalPrice 但不塞入实体物品，立即执行服务端效果回调（替代 habi-role-port ShopEntryInstantEffectMixin 反射） */
        record AllowInstantEffect(int finalPrice, Runnable instantServerEffect, int postPurchaseCooldownTicks)
                implements ShopPurchaseVerdict {}

        /** 拒绝购买（如典狱长封锁商店冷却期、榜样能量不足、色欲/节制限制） */
        record Deny(@Nullable String denialReasonTranslationKey, boolean triggerClientDenialShake)
                implements ShopPurchaseVerdict {}
    }

    @FunctionalInterface
    public interface BeforeShopPurchase {
        ShopPurchaseVerdict onBeforePurchase(ShopPurchaseContext ctx, ShopPurchaseVerdict.AllowStandardItem current);
    }

    public static final Event<BeforeShopPurchase> BEFORE_SHOP_PURCHASE = EventFactory.createArrayBacked(
            BeforeShopPurchase.class,
            listeners -> (ctx, initial) -> {
                ShopPurchaseVerdict.AllowStandardItem acc = initial;
                for (BeforeShopPurchase listener : listeners) {
                    ShopPurchaseVerdict verdict = listener.onBeforePurchase(ctx, acc);
                    if (!(verdict instanceof ShopPurchaseVerdict.AllowStandardItem updatedStandard)) {
                        return verdict;
                    }
                    acc = updatedStandard;
                }
                return acc;
            }
    );

    static {
        BEFORE_SHOP_PURCHASE.addPhaseOrdering(PHASE_RESTRICTION, PHASE_MODIFIER);
        BEFORE_SHOP_PURCHASE.addPhaseOrdering(PHASE_MODIFIER, Event.DEFAULT_PHASE);
        MODIFY_BALANCE_MUTATION.addPhaseOrdering(PHASE_RESTRICTION, PHASE_MODIFIER);
        MODIFY_BALANCE_MUTATION.addPhaseOrdering(PHASE_MODIFIER, Event.DEFAULT_PHASE);
        BALANCE_COMMITTED.addPhaseOrdering(Event.DEFAULT_PHASE, PHASE_LEDGER_AUDIT);
    }
}
