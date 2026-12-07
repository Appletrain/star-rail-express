// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.roles.killer.dream.DreamPlayerComponent;
import java.util.List;
public class DreamAxeItem extends Item implements SREItemProperties.LeftClickHurtable, TrainWeapon {
    private static final int JUMP_COOLDOWN_TICKS = 4;
    private static final int JUMP_PENALTY_COOLDOWN_TICKS = 30;
    private static final double MAX_JUMP_GROUND_DISTANCE = 3.0d;
    public DreamAxeItem(Properties properties) { super(properties); }
    @Override public boolean onServerAttack(ServerPlayer attacker, ServerPlayer target, ItemStack mainhandItem) {
        if (!GameUtils.isPlayerAliveAndSurvival(attacker) || !GameUtils.isPlayerAliveAndSurvival(target)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (!gameWorld.getRole(attacker).canUseSpVanillaWeapon()) { return false; }
        if (attacker.getAttackStrengthScale(0.5F) < 1f) { return false; }
        if (mainhandItem.getMaxDamage() > 0 && mainhandItem.getDamageValue() >= mainhandItem.getMaxDamage()) {
            attacker.displayClientMessage(Component.translatable("item.noellesroles.dream_axe.no_durability")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        var config = NoellesRolesConfig.HANDLER.instance();
        boolean berserk = DreamPlayerComponent.isBerserk(attacker);
        boolean crit = attacker.fallDistance > 0.0F && !attacker.onGround() && !attacker.isPassenger();
        int damage;
        if (berserk) {
            damage = crit ? config.dreamAxeBerserkCritDamage : config.dreamAxeBerserkDamage;
        } else { damage = crit ? config.dreamAxeCritDamage : config.dreamAxeDamage; }
        if (!DreamHealthComponent.KEY.get(target).hurt(attacker, damage, DreamPlayerComponent.DEATH_REASON_DREAM_AXE)) {
            return false;
        }
        attacker.resetAttackStrengthTicker();
        mainhandItem.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
        if (GameUtils.isPlayerAliveAndSurvival(target)) {
            target.invulnerableTime = 0;
            target.hurt(target.damageSources().playerAttack(attacker), 1.0F);
            double stunSeconds = berserk ? config.dreamBerserkStunSeconds : config.dreamAxeStunSeconds;
            DreamPlayerComponent.applyStun(target, (int) Math.round(stunSeconds * 20), berserk ? 1 : 0);
        }
        attacker.level().playSound(null, target.blockPosition(),
                crit ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG,
                SoundSource.PLAYERS, 1.0f, crit ? 0.9f : 1.0f);
        return false;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this) || player.isSpectator()) { return InteractionResultHolder.fail(stack); }
        if (!isNearGround(level, player)) {
            player.getCooldowns().addCooldown(this, JUMP_PENALTY_COOLDOWN_TICKS);
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            Vec3 movement = player.getDeltaMovement();
            player.setDeltaMovement(movement.x, Math.max(movement.y, 0.42d), movement.z);
        }
        player.getCooldowns().addCooldown(this, JUMP_COOLDOWN_TICKS);
        player.playSound(SoundEvents.HORSE_JUMP, 0.4f, 1.6f);
        return InteractionResultHolder.consume(stack);
    }
    private static boolean isNearGround(Level level, Player player) {
        if (player.onGround()) { return true; }
        Vec3 from = player.position();
        Vec3 to = from.subtract(0.0d, MAX_JUMP_GROUND_DISTANCE, 0.0d);
        ClipContext context = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        return level.clip(context).getType() != HitResult.Type.MISS;
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        var config = NoellesRolesConfig.HANDLER.instance();
        tooltip.add(Component.translatable("item.noellesroles.dream_axe.tooltip.attack",
                config.dreamAxeDamage, config.dreamAxeCritDamage).withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.noellesroles.dream_axe.tooltip.jump").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.noellesroles.dream_axe.tooltip.durability",
                Math.max(0, stack.getMaxDamage() - stack.getDamageValue()), stack.getMaxDamage())
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
