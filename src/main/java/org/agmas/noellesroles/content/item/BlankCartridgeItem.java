// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.slippery_ghost.SlipperyGhostPlayerComponent;
public class BlankCartridgeItem extends Item {
    private static final int GUN_COOLDOWN_TICKS = 600;
    private static final int AIR_USE_COOLDOWN_TICKS = 20;
    public BlankCartridgeItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.getCooldowns().addCooldown(this, AIR_USE_COOLDOWN_TICKS);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand) {
        if (user.level().isClientSide) { return InteractionResult.SUCCESS; }
        if (!(entity instanceof ServerPlayer target)) { return InteractionResult.PASS; }
        SlipperyGhostPlayerComponent ghostComp = ModComponents.PRANKSTER.get(user);
        if (ghostComp.isBlankCartridgeOnCooldown()) {
            user.displayClientMessage(Component
                            .translatable("item.blank_cartridge.cooldown", ghostComp.getBlankCartridgeCooldownSeconds())
                            .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(target)) { return InteractionResult.FAIL; }
        ItemStack targetMainHand = target.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack targetOffHand = target.getItemInHand(InteractionHand.OFF_HAND);
        boolean appliedCooldown = false;
        if (isGun(targetMainHand)) {
            target.getCooldowns().addCooldown(targetMainHand.getItem(), GUN_COOLDOWN_TICKS);
            appliedCooldown = true;
        }
        if (isGun(targetOffHand)) {
            target.getCooldowns().addCooldown(targetOffHand.getItem(), GUN_COOLDOWN_TICKS);
            appliedCooldown = true;
        }
        if (appliedCooldown) {
            user.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0F, 0.5F);
            target.displayClientMessage(
                    Component.translatable("item.blank_cartridge.effect.active.other").withStyle(ChatFormatting.RED), true);
            user.displayClientMessage(Component.translatable("item.blank_cartridge.effect.active.info", target.getName())
                            .withStyle(ChatFormatting.GREEN), true);
            stack.consume(1, user);
            ghostComp.setBlankCartridgeCooldown();
            return InteractionResult.SUCCESS;
        } else {
            user.displayClientMessage(
                    Component.translatable("item.blank_cartridge.failed.no_gun.info").withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.FAIL;
        }
    }
    private boolean isGun(ItemStack stack) {
        if (stack.isEmpty())
            return false;
        return stack.is(TMMItemTags.GUNS);
    }
}
