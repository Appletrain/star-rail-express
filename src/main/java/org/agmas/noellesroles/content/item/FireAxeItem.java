// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.FireAxeStabPayload;
import java.util.List;
public class FireAxeItem extends Item implements AdventureUsable {
    private static final int MAX_DURABILITY = 3;
    private static final int PRY_COOLDOWN = 30 * 20;
    private static final int CHARGE_TIME = 2 * 20;
    @SuppressWarnings("unused")
    private static final int KILL_COOLDOWN = 60 * 20;
    public static final ResourceLocation DEATH_REASON_FIRE_AXE = GameConstants.DeathReasons.FIRE_AXE;
    public FireAxeItem(Properties settings) { super(settings); }
    private static boolean canUseFireAxe(Level world, Player player) {
        if (player == null || !GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) {
            return false;
        }
        if (player.isCreative()) {
            return true;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(world);
        if (gameWorld == null || !gameWorld.isRunning()) {
            return false;
        }
        return !player.hasEffect(ModEffects.SAFE_TIME)
                && !player.hasEffect(ModEffects.USED_BANED)
                && (!player.hasEffect(ModEffects.TIME_STOP)
                        || TimeStopEffect.canMovePlayers.contains(player.getUUID()));
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        Level world = context.getLevel();
        Player player = context.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            if (!canUseFireAxe(world, player)) {
                return InteractionResult.PASS;
            }
            BlockEntity entity = world.getBlockEntity(context.getClickedPos());
            if (!(entity instanceof DoorBlockEntity)) { entity = world.getBlockEntity(context.getClickedPos().below()); }
            if (entity instanceof DoorBlockEntity door && !door.isBlasted()) {
                ItemStack stack = context.getItemInHand();
                if (stack.getDamageValue() >= MAX_DURABILITY) {
                    if (!world.isClientSide) {
                        player.displayClientMessage(Component.translatable("item.noellesroles.fire_axe.no_durability")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                    return InteractionResult.FAIL;
                }
                if (player.getCooldowns().isOnCooldown(this)) {
                    if (!world.isClientSide) {
                        player.displayClientMessage(Component.translatable("item.noellesroles.fire_axe.on_cooldown")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                    return InteractionResult.FAIL;
                }
                if (world.isClientSide) {
                    player.swing(context.getHand(), true);
                    return InteractionResult.SUCCESS;
                }
                EquipmentSlot slot = context.getHand() == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
                if (!player.isCreative()) {
                    player.getCooldowns().addCooldown(this, PRY_COOLDOWN);
                    stack.hurtAndBreak(1, player, slot);
                }
                player.swing(context.getHand(), true);
                AlarmTrapItem.triggerAlarmTrap(door, world);
                if (ReinforcementItem.consumeReinforcement(door)) {
                    if (SRE.REPLAY_MANAGER != null) {
                        SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                    }
                    world.playSound(null, context.getClickedPos(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0f, 0.8f);
                    player.displayClientMessage(Component.translatable("message.noellesroles.engineer.reinforcement_broken")
                                    .withStyle(ChatFormatting.YELLOW), true);
                    return InteractionResult.SUCCESS;
                }
                world.playSound(null, context.getClickedPos(), TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.5f, 1f);
                BlockPos lockEntityPos = LockEntityManager.getInstance()
                        .getNearByLockPos(door.getBlockPos().above(), world);
                if (lockEntityPos != null) {
                    LockEntityManager.getInstance().removeLockEntity(lockEntityPos);
                    LockEntityManager.lockNearByDoors(door, world, false);
                }
                if (SRE.REPLAY_MANAGER != null) {
                    SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                }
                door.blast();
                return InteractionResult.SUCCESS;
            }
        }
        return super.useOn(context);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() || !canUseFireAxe(world, player)) { return InteractionResultHolder.pass(stack); }
        if (stack.getDamageValue() > 0) {
            if (!world.isClientSide) {
                player.displayClientMessage(Component.translatable("item.noellesroles.fire_axe.not_full_durability")
                                .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            if (!world.isClientSide) {
                player.displayClientMessage(Component.translatable("item.noellesroles.fire_axe.on_cooldown")
                                .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        player.playSound(TMMSounds.ITEM_KNIFE_PREPARE, 1.0F, 1.0F);
        return InteractionResultHolder.consume(stack);
    }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPEAR; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return CHARGE_TIME; }
    @Override public void onUseTick(Level world, LivingEntity user, ItemStack stack, int remainingUseDuration) {
        if (stack.getDamageValue() > 0 && !world.isClientSide) { user.stopUsingItem(); }
    }
    @Override public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (remainingUseTicks >= this.getUseDuration(stack, user) - 8)
            return;
        performChargeAttack(world, user);
    }
    private void performChargeAttack(Level world, LivingEntity user) {
        if (!(user instanceof Player attacker) || !world.isClientSide || !canUseFireAxe(world, attacker))
            return;
        performClientChargeAttack(attacker);
    }
    @Environment(EnvType.CLIENT)
    private void performClientChargeAttack(Player attacker) {
        HitResult collision = getFireAxeTarget(attacker);
        if (collision instanceof EntityHitResult entityHitResult) {
            Entity target = entityHitResult.getEntity();
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(attacker.getUUID(), BuiltInRegistries.ITEM.getKey(this));
            }
            ClientPlayNetworking.send(new FireAxeStabPayload(target.getId()));
        }
    }
    public static HitResult getFireAxeTarget(Player user) {
        return ProjectileUtil.getHitResultOnViewVector(user, entity -> entity instanceof Player player && GameUtils.isPlayerAliveAndSurvival(player), 3f);
    }
    @Override public ItemStack finishUsingItem(ItemStack stack, Level world, LivingEntity user) {
        performChargeAttack(world, user);
        return stack;
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.fire_axe.tooltip.durability",
                MAX_DURABILITY - stack.getDamageValue(), MAX_DURABILITY).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.fire_axe.tooltip.pry").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.noellesroles.fire_axe.tooltip.kill").withStyle(ChatFormatting.RED));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
