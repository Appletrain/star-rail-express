// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.engineer;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.content.item.CrowbarItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.content.item.AlarmTrapItem;
import org.agmas.noellesroles.content.item.ReinforcementItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(CrowbarItem.class)
public class EngineerCrowbarMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void engineer$interceptCrowbar(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Level world = context.getLevel();
        Player player = context.getPlayer();
        if (player == null || world == null)
            return;
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) {
            cir.setReturnValue(InteractionResult.PASS);
            return;
        }
        if (player.getCooldowns().isOnCooldown(context.getItemInHand().getItem())) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(world);
        if (!player.isCreative()) {
            if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                    || player.hasEffect(ModEffects.SAFE_TIME)
                    || player.hasEffect(ModEffects.USED_BANED)
                    || (player.hasEffect(ModEffects.TIME_STOP)
                            && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
                cir.setReturnValue(InteractionResult.PASS);
                return;
            }
        }
        BlockEntity entity = world.getBlockEntity(context.getClickedPos());
        if (!(entity instanceof DoorBlockEntity)) { entity = world.getBlockEntity(context.getClickedPos().below()); }
        if (entity instanceof DoorBlockEntity door && !door.isBlasted()) {
            if (world.isClientSide) {
                if (ReinforcementItem.isDoorReinforced(door)) {
                    cir.setReturnValue(InteractionResult.SUCCESS);
                }
                return;
            }
            AlarmTrapItem.triggerAlarmTrap(door, world);
            if (ReinforcementItem.consumeReinforcement(door)) {
                world.playSound(null, context.getClickedPos(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0f, 0.8f);
                player.displayClientMessage(Component.translatable("message.noellesroles.engineer.reinforcement_broken")
                                .withStyle(ChatFormatting.YELLOW), true);
                if (!player.isCreative()) {
                    if (SRE.REPLAY_MANAGER != null) {
                        SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(),
                                BuiltInRegistries.ITEM.getKey(context.getItemInHand().getItem()));
                    }
                    int baseCooldown = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.CROWBAR, 45 * 20);
                    int cooldown;
                    if (gameWorldComponent != null && gameWorldComponent.isRole(player, TMMRoles.LOOSE_END)) {
                        cooldown = baseCooldown / 4;
                    } else if (gameWorldComponent != null && gameWorldComponent.isRole(player, RedHouseRoles.FURANDORU)) {
                        cooldown = baseCooldown / 6;
                    } else { cooldown = baseCooldown; }
                    player.getCooldowns().addCooldown(context.getItemInHand().getItem(), cooldown);
                }
                cir.setReturnValue(InteractionResult.SUCCESS);
            } else {
                BlockPos lockEntityPos = (LockEntityManager.getInstance()
                        .getNearByLockPos(door.getBlockPos().above(), world));
                if (lockEntityPos != null) {
                    LockEntityManager.getInstance().removeLockEntity(lockEntityPos);
                    LockEntityManager.setDoorLocked(world, door, false);
                }
            }
        }
    }
}
