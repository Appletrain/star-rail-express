// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.contract.match.RoleBalancePreset.Role;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
public class BoneStaffHandler {
    public static void register() { AttackEntityCallback.EVENT.register(BoneStaffHandler::onEntityDamaged); }
    private static InteractionResult onEntityDamaged(Player attacker, Level level, InteractionHand hand, Entity entity,
            EntityHitResult hitResult) {
        if (level.isClientSide()) { return InteractionResult.PASS; }
        if (!(attacker instanceof ServerPlayer serverAttacker)) { return InteractionResult.PASS; }
        ItemStack stack = serverAttacker.getItemInHand(hand);
        if (!stack.is(ModItems.BONE_STAFF)) { return InteractionResult.PASS; }
        if (!(entity instanceof ServerPlayer target)) { return InteractionResult.PASS; }
        if (target.getUUID().equals(serverAttacker.getUUID())) { return InteractionResult.PASS; }
        if (!GameUtils.isPlayerAliveAndSurvival(serverAttacker) || !GameUtils.isPlayerAliveAndSurvival(target)) {
            return InteractionResult.PASS;
        }
        if (serverAttacker.hasEffect(ModEffects.SAFE_TIME)
                || serverAttacker.hasEffect(ModEffects.USED_BANED)
                || (serverAttacker.hasEffect(ModEffects.TIME_STOP)
                        && !TimeStopEffect.canMovePlayers.contains(serverAttacker.getUUID()))
                || target.hasEffect(ModEffects.SAFE_TIME)) {
            return InteractionResult.PASS;
        }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(level);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(serverAttacker, ModRoles.UNDEAD_LORD)
                || gameWorldComponent.isKillerTeam(target)) {
            return InteractionResult.PASS;
        }
        UndeadLordPlayerComponent comp = UndeadLordPlayerComponent.KEY.maybeGet(serverAttacker).orElse(null);
        if (comp == null) { return InteractionResult.PASS; }
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        int max = BoneStaffItem.maxDurability();
        if (serverAttacker.getCooldowns().isOnCooldown(ModItems.BONE_STAFF)) {
            serverAttacker.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.bone_staff_recharging",
                            config.undeadLordBoneStaffRechargeSeconds).withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        double amount = ProductionBalance.active(serverAttacker, Role.UNDEAD_LORD) ? 35 : config.undeadLordBoneStaffInfection;
        comp.addInfection(target, (float) amount);
        if (!serverAttacker.isCreative()) {
            if (stack.getDamageValue() >= max) { stack.setDamageValue(0); }
            int next = stack.getDamageValue() + 1;
            if (next >= max) {
                stack.setDamageValue(max);
                serverAttacker.getCooldowns().addCooldown(ModItems.BONE_STAFF, config.undeadLordBoneStaffRechargeSeconds * 20);
            } else { stack.setDamageValue(next); }
        }
        serverAttacker.serverLevel().playSound(null, serverAttacker.blockPosition(), SoundEvents.SOUL_ESCAPE.value(),
                SoundSource.PLAYERS, 0.7f, 0.9f);
        serverAttacker.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.bone_staff_hit",
                        (int) amount).withStyle(ChatFormatting.DARK_PURPLE), true);
        return InteractionResult.SUCCESS;
    }
}
