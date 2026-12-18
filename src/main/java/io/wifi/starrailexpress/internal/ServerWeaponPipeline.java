// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.internal;

import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Validates the packet's candidate before dispatch and validates any replacement before settlement. */
public final class ServerWeaponPipeline {
    private ServerWeaponPipeline() {}

    public record Shot(GunFireContext context, FireVerdict.Proceed verdict) {
        public int cooldown(int base) {
            return Math.max(0, Math.round(base * verdict.cooldownMultiplier()));
        }
        public void finish() {
            Entity hit = verdict.resolvedTarget();
            if (hit == null && verdict.dropBrokenWeaponOnMiss()) breakGun(context);
            WeaponCombatEvents.AFTER_GUN_FIRED.invoker().onAfterGunFired(context, verdict,
                    hit instanceof Player player && GameUtils.isPlayerEliminated(player));
        }
    }

    private static void breakGun(GunFireContext ctx) {
        ServerPlayer shooter = ctx.shooter();
        var stack = shooter.getItemInHand(ctx.hand());
        if (stack.isEmpty() || stack.getItem() != ctx.weaponStack().getItem()) return;
        stack.shrink(1);
        BrokenGunDropUtils.dropBrokenGun(shooter, false);
    }

    private static @Nullable Entity validate(ServerPlayer player, Entity hit, GunKind kind) {
        if (hit == null || hit == player || hit.isRemoved() || hit.level() != player.level()) return null;
        if (hit instanceof Player target && !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)) return null;
        double range = switch (kind) {
            case SNIPER -> 200;
            case EXECUTIONER -> hit instanceof WeaponCombatEvents.GunTarget ? 30 : 16;
            case REVOLVER -> hit instanceof Player || hit instanceof WeaponCombatEvents.GunTarget ? 30 : 65;
            default -> 30;
        };
        return WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, hit, range, kind == GunKind.SNIPER)
                ? hit : null;
    }

    public static @Nullable Shot begin(ServerPlayer player, ItemStack stack, GunKind kind,
            @Nullable Entity candidate, int cooldown, double fanRange) {
        if (!player.serverLevel().getServer().isSameThread()) throw new IllegalStateException("Off-thread shot");
        Entity target = validate(player, candidate, kind);
        var hand = stack == player.getOffhandItem() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        var ctx = new GunFireContext(player, hand, stack.copy(), BuiltInRegistries.ITEM.getKey(stack.getItem()),
                player.getEyePosition(), player.getLookAngle(), target, player.level().getGameTime(), kind, fanRange);
        var verdict = WeaponCombatEvents.BEFORE_GUN_FIRE.invoker().onBeforeGunFire(ctx, FireVerdict.Proceed.defaults(target));
        if (verdict instanceof FireVerdict.Cancel cancel) {
            if (cancel.stillApplyCooldown() && cooldown > 0) player.getCooldowns().addCooldown(stack.getItem(), cooldown);
            if (cancel.playDryFireClick()) player.playNotifySound(TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, .5f, 1);
            if (cancel.rejectTranslationKey() != null) player.displayClientMessage(Component.translatable(cancel.rejectTranslationKey()), true);
            if (cancel.dropBrokenWeapon()) breakGun(ctx);
            return null;
        }
        var applied = (FireVerdict.Proceed) verdict;
        if (applied.resolvedTarget() != target) applied = applied.withTarget(validate(player, applied.resolvedTarget(), kind));
        return new Shot(ctx, applied);
    }

    public static @Nullable StabVerdict.Proceed melee(ServerPlayer player, InteractionHand hand, MeleeActionKind action,
            @Nullable Entity target, int cooldown) {
        if (!player.serverLevel().getServer().isSameThread()) throw new IllegalStateException("Off-thread melee");
        var stack = player.getItemInHand(hand);
        var ctx = new MeleeCombatContext(player, hand, stack, action, target, cooldown, player.level().getGameTime());
        var initial = new StabVerdict.Proceed(target, cooldown, action == MeleeActionKind.THROWING_KNIFE_LAUNCH, false);
        var verdict = WeaponCombatEvents.BEFORE_MELEE_COMBAT.invoker().onBeforeMelee(ctx, initial);
        if (verdict instanceof StabVerdict.Cancel cancel) {
            if (cancel.resetChargeState()) player.stopUsingItem();
            if (cancel.penaltyCooldownTicks() > 0) player.getCooldowns().addCooldown(stack.getItem(), cancel.penaltyCooldownTicks());
            if (cancel.rejectTranslationKey() != null) player.displayClientMessage(Component.translatable(cancel.rejectTranslationKey()), true);
            return null;
        }
        return (StabVerdict.Proceed) verdict;
    }
}
