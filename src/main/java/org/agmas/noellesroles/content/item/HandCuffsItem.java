// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.contract.combat.WeaponUsePredicates;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.ExtraSlotComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
public class HandCuffsItem extends Item {
    public static final int MAX_DAMAGE = 10;
    public HandCuffsItem(Item.Properties settings) { super(settings.durability(10)); }
    public static final ResourceLocation SLOT_HANDCUFFS = SRE.id("handcuffs");
    public static void putOnHandCuff(Player player, ItemStack stack) {
        ExtraSlotComponent.setSlot(player, SLOT_HANDCUFFS, stack);
    }
    public static ItemStack getHandCuffItemStack(Player player) { return ExtraSlotComponent.getSlot(player, SLOT_HANDCUFFS); }
    public static ItemStack putOffHandCuff(Player player) { return ExtraSlotComponent.removeSlot(player, SLOT_HANDCUFFS); }
    public static ItemStack breakHandCuff(Player player) {
        var stack = ExtraSlotComponent.getSlot(player, SLOT_HANDCUFFS);
        if(stack.is(ModItems.HANDCUFFS)){
            ExtraSlotComponent.hurtAndBreak(player,stack,MAX_DAMAGE,SLOT_HANDCUFFS);
            return ExtraSlotComponent.removeSlot(player, SLOT_HANDCUFFS);
        }
        return ItemStack.EMPTY;
    }
    public static boolean hasHandCuff(Player player) {
        if (RoleBehaviorEvents.HANDCUFF_IMMUNITY.invoker().immune(player, null)) return false;
        ItemStack stack = ExtraSlotComponent.getSlot(player, SLOT_HANDCUFFS);
        return !stack.isEmpty() && stack.is(ModItems.HANDCUFFS);
    }
    private static boolean canUseHandCuffs(Player user) {
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(user)) {
            return false;
        }
        if (user.isCreative()) {
            return true;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(user.level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            return false;
        }
        return !user.hasEffect(ModEffects.SAFE_TIME)
                && !user.hasEffect(ModEffects.USED_BANED)
                && (!user.hasEffect(ModEffects.TIME_STOP)
                        || TimeStopEffect.canMovePlayers.contains(user.getUUID()));
    }
    @Override public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int slot, boolean bl) {
        if (slot >= 0 || !itemStack.is(ModItems.HANDCUFFS)) {
            return;
        }
        if (entity instanceof Player player && hasHandCuff(player) && itemStack == getHandCuffItemStack(player)) {
            if (!player.isSpectator()) {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3, false, true, true));
            }
            if (!level.isClientSide && player.isShiftKeyDown() && level.getGameTime() % 20 == 0) {
                ExtraSlotComponent.hurtAndBreak(player, itemStack, 1, SLOT_HANDCUFFS);
                if (itemStack.isEmpty()) {
                    ExtraSlotComponent.removeSlot(player, SLOT_HANDCUFFS);
                }
            }
        }
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand interactionHand) {
        if (!WeaponUsePredicates.ALLOW_HANDCUFFS.invoker().allow(user, user.getItemInHand(interactionHand)))
            return InteractionResultHolder.fail(user.getItemInHand(interactionHand));
        if (hasHandCuff(user) || !canUseHandCuffs(user))
            return InteractionResultHolder.pass(user.getItemInHand(interactionHand));
        if (user.getCooldowns().isOnCooldown(ModItems.HANDCUFFS))
            return InteractionResultHolder.pass(user.getItemInHand(interactionHand));
        user.getCooldowns().addCooldown(ModItems.HANDCUFFS, 20);
        return super.use(level, user, interactionHand);
    }
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand) {
        if (!WeaponUsePredicates.ALLOW_HANDCUFFS.invoker().allow(user, stack)
                || (entity instanceof Player target && RoleBehaviorEvents.HANDCUFF_IMMUNITY.invoker().immune(target, user)))
            return InteractionResult.FAIL;
        if (hasHandCuff(user) || !canUseHandCuffs(user))
            return InteractionResult.PASS;
        if (user.getCooldowns().isOnCooldown(ModItems.HANDCUFFS))
            return InteractionResult.PASS;
        if (!(entity instanceof Player target) || target == user
                || !GameUtils.isPlayerAliveAndSurvival(target)
                || target.hasEffect(ModEffects.SAFE_TIME)) {
            return InteractionResult.PASS;
        }
        if (user.level().isClientSide)
            return InteractionResult.SUCCESS;
        if (hasHandCuff(target)) {
            user.displayClientMessage(Component.translatable("item.noellesroles.handcuffs.failed", target.getName())
                            .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        putOnHandCuff(target, stack.copyWithCount(1));
        if (!user.isCreative()) {
            stack.shrink(1);
            user.getCooldowns().addCooldown(ModItems.HANDCUFFS, 20);
        }
        user.displayClientMessage(Component.translatable("item.noellesroles.handcuffs.put", target.getName())
                .withStyle(ChatFormatting.GOLD), true);
        target.displayClientMessage(Component.translatable("item.noellesroles.handcuffs.recieved", user.getName())
                        .withStyle(ChatFormatting.RED), true);
        return InteractionResult.SUCCESS;
    }
}
