// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
public class DefibrillatorItem extends Item {
    public DefibrillatorItem(Item.Properties properties) { super(properties); }
    private static boolean canUseDefibrillator(Level level, Player player) {
        if (player == null || !GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) {
            return false;
        }
        if (player.isCreative()) {
            return true;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(level);
        if (gameWorld == null || !gameWorld.isRunning()) {
            return false;
        }
        return !player.hasEffect(ModEffects.SAFE_TIME)
                && !player.hasEffect(ModEffects.USED_BANED)
                && (!player.hasEffect(ModEffects.TIME_STOP)
                        || TimeStopEffect.canMovePlayers.contains(player.getUUID()));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack itemStack = player.getItemInHand(usedHand);
        if (!canUseDefibrillator(level, player)) {
            return InteractionResultHolder.pass(itemStack);
        }
        player.startUsingItem(usedHand);
        return InteractionResultHolder.consume(itemStack);
    }
    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeCharged) {
        if (!level.isClientSide && user instanceof Player player) {
            if (!canUseDefibrillator(level, player)) {
                return;
            }
            if (this.getUseDuration(stack, user) - timeCharged >= 10) {
                net.minecraft.world.phys.HitResult hitResult = getDefibrillatorTarget(player);
                if (hitResult instanceof net.minecraft.world.phys.EntityHitResult entityHitResult) {
                    if (entityHitResult.getEntity() instanceof Player target) {
                        if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                            player.displayClientMessage(
                                    Component.translatable("message.noellesroles.defibrillator.must_target_alive"), true);
                            return;
                        }
                        DefibrillatorComponent component = ModComponents.DEFIBRILLATOR.getNullable(target);
                        if (component == null) {
                            return;
                        }
                        if (component.hasProtection()) {
                            player.displayClientMessage(
                                    Component.translatable("message.noellesroles.defibrillator.already_protected"), true);
                            return;
                        }
                        component.setProtection(120 * 20);
                        component.defibrillatorMark = true;
                        player.displayClientMessage(Component.translatable("message.noellesroles.defibrillator.used",
                                        target.getName()), true);
                        target.displayClientMessage(Component.translatable("message.noellesroles.defibrillator.protected"), true);
                        if (!player.isCreative()) { stack.shrink(1); }
                    }
                }
            }
        }
    }
    public static net.minecraft.world.phys.HitResult getDefibrillatorTarget(Player user) {
        return net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(user, (entity) ->
                entity instanceof Player target && target != user && !target.isSpectator() && target.isAlive(), 3.0F);
    }
    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
}
