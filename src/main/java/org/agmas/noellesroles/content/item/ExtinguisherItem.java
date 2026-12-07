// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import pro.fazeclan.river.stupid_express.constants.SEEffects;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;
import java.util.List;
public class ExtinguisherItem extends Item implements AdventureUsable {
    private static final int MAX_DURABILITY = 5;
    private static final int MAX_USE_DURATION = 5 * 20;
    private static final int EFFECT_DURATION = 30;
    private static final int SPRAY_RANGE = 2;
    public ExtinguisherItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.getDamageValue() >= MAX_DURABILITY) {
            if (!world.isClientSide) {
                player.displayClientMessage(Component.translatable("item.noellesroles.extinguisher.empty")
                                .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        Player target = findTargetPlayer(world, player);
        if (target == null) { return InteractionResultHolder.pass(stack); }
        if (!world.isClientSide) {
            spray(player, target, stack);
        } else { spawnCloudParticles(player, target); }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.CROSSBOW; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return MAX_USE_DURATION; }
    @Override public void onUseTick(Level world, LivingEntity user, ItemStack stack, int remainingUseDuration) {
        if (!(user instanceof Player player)) { return; }
        int ticksPassed = MAX_USE_DURATION - remainingUseDuration;
        if (ticksPassed % 20 == 0 && ticksPassed > 0) {
            if (stack.getDamageValue() >= MAX_DURABILITY) {
                user.stopUsingItem();
                return;
            }
            Player target = findTargetPlayer(world, player);
            if (target != null) {
                if (!world.isClientSide) {
                    spray(player, target, stack);
                } else { spawnCloudParticles(player, target); }
            }
        }
    }
    private Player findTargetPlayer(Level world, Player player) {
        Player closestPlayer = null;
        double closestDistance = Double.MAX_VALUE;
        var viewVector = player.getViewVector(1.0f);
        for (Player target : world.players()) {
            if (target == player) continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target)) continue;
            double distance = player.distanceTo(target);
            if (distance > SPRAY_RANGE) continue;
            var toTarget = target.position().subtract(player.position());
            double dotProduct = viewVector.dot(toTarget.normalize());
            if (dotProduct > 0.5) {
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closestPlayer = target;
                }
            }
        }
        return closestPlayer;
    }
    private void spray(Player player, Player target, ItemStack stack) {
        Level world = player.level();
        if (SRE.REPLAY_MANAGER != null) {
            SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundSource.PLAYERS, 1.0f, 1.2f);
        if (!player.isCreative()) { stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND); }
        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, EFFECT_DURATION, 0, false, false));
        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS,
                EFFECT_DURATION, 0, false, false));
        target.removeEffect(SEEffects.BURNING);
        try {
            var dousedComponent = DousedPlayerComponent.KEY.getNullable(target);
            if (dousedComponent != null && dousedComponent.getDoused()) {
                dousedComponent.setDoused(false);
                if (!world.isClientSide) {
                    SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
                    for (Player p : world.players()) {
                        if (gameWorld.isRole(p, SERoles.ARSONIST)) {
                            var arsonistComp = DousedPlayerComponent.KEY.getNullable(p);
                            if (arsonistComp != null && arsonistComp.dousedCount > 0) {
                                arsonistComp.dousedCount--;
                                arsonistComp.sync();
                            }
                        }
                    }
                    player.displayClientMessage(Component.translatable("item.noellesroles.extinguisher.cleaned_fuel")
                                    .withStyle(ChatFormatting.GREEN), true);
                }
            }
        } catch (Exception e) {
        }
    }
    private void spawnCloudParticles(Player player, Player target) {
        Level world = player.level();
        for (int i = 0; i < 10; i++) {
            double offsetX = (world.random.nextDouble() - 0.5) * 0.5;
            double offsetY = (world.random.nextDouble() - 0.5) * 0.5;
            double offsetZ = (world.random.nextDouble() - 0.5) * 0.5;
            world.addParticle(ParticleTypes.CLOUD, target.getX() + offsetX, target.getY() + 1.0 + offsetY,
                    target.getZ() + offsetZ, 0.0, 0.1, 0.0);
        }
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.extinguisher.tooltip.durability",
                MAX_DURABILITY - stack.getDamageValue(), MAX_DURABILITY).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.extinguisher.tooltip.use").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.noellesroles.extinguisher.tooltip.hold").withStyle(ChatFormatting.AQUA));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
