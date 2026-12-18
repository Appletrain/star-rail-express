// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.Vec3;
import io.wifi.starrailexpress.game.GameConstants;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import java.util.List;
public class DreamMaceItem extends MaceItem implements SREItemProperties.LeftClickHurtable, TrainWeapon {
    public static final ResourceLocation DEATH_REASON = GameConstants.DeathReasons.DREAM_MACE;
    private static final double SMASH_KNOCKBACK_RADIUS = 3.5D;
    private static final float SMASH_KNOCKBACK_POWER = 0.7F;
    public DreamMaceItem(Properties properties) { super(properties); }
    private static boolean canSmash(ServerPlayer attacker) { return attacker.fallDistance > 1.5F && !attacker.isFallFlying(); }
    private static float fallBonusDamage(float fallDistance) {
        if (fallDistance <= 3.0F) { return 4.0F * fallDistance; }
        if (fallDistance <= 8.0F) { return 12.0F + 2.0F * (fallDistance - 3.0F); }
        return 22.0F + fallDistance - 8.0F;
    }
    @Override public boolean onServerAttack(ServerPlayer attacker, ServerPlayer target, ItemStack mainhandItem) {
        if (!GameUtils.isPlayerAliveAndSurvival(attacker) || !GameUtils.isPlayerAliveAndSurvival(target)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (!gameWorld.getRole(attacker).canUseSpVanillaWeapon()) { return false; }
        if (mainhandItem.getMaxDamage() > 0 && mainhandItem.getDamageValue() >= mainhandItem.getMaxDamage()) {
            attacker.displayClientMessage(Component.translatable("item.noellesroles.dream_mace.no_durability")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        float damage = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float charge = attacker.getAttackStrengthScale(0.5F);
        damage *= 0.2F + charge * charge * 0.8F;
        attacker.resetAttackStrengthTicker();
        boolean fullCharge = charge > 0.9F;
        boolean smash = canSmash(attacker);
        if (smash) {
            damage += fallBonusDamage(attacker.fallDistance);
        } else {
            boolean crit = fullCharge && attacker.fallDistance > 0.0F && !attacker.onGround()
                    && !attacker.onClimbable() && !attacker.isInWater()
                    && !attacker.hasEffect(MobEffects.BLINDNESS) && !attacker.isPassenger() && !attacker.isSprinting();
            if (crit) { damage *= 1.5F; }
        }
        if (damage <= 0.0F) { return false; }
        int virtualDamage = Math.max(1, Math.round(damage));
        if (!DreamHealthComponent.KEY.get(target).hurt(attacker, virtualDamage, DEATH_REASON)) { return false; }
        ItemStack smashWeapon = smash ? mainhandItem.copy() : ItemStack.EMPTY;
        mainhandItem.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
        if (GameUtils.isPlayerAliveAndSurvival(target)) {
            target.invulnerableTime = 0;
            target.hurt(target.damageSources().playerAttack(attacker), 1.0F);
        }
        if (smash) {
            net.minecraft.world.item.enchantment.EnchantmentHelper.doPostAttackEffectsWithItemSource(
                    attacker.serverLevel(), target, attacker.damageSources().playerAttack(attacker), smashWeapon);
            attacker.resetFallDistance();
            if (attacker.level() instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND,
                        SoundSource.PLAYERS, 1.0F, 1.0F);
                knockbackNearby(serverLevel, attacker, target);
            }
        } else {
            attacker.level().playSound(null, target.blockPosition(),
                    fullCharge ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK,
                    SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        return false;
    }
    private static void knockbackNearby(ServerLevel level, ServerPlayer attacker, ServerPlayer target) {
        for (ServerPlayer nearby : level.players()) {
            if (nearby == attacker || nearby == target || !GameUtils.isPlayerAliveAndSurvival(nearby)) { continue; }
            double distance = nearby.distanceTo(target);
            if (distance > SMASH_KNOCKBACK_RADIUS) { continue; }
            double dx = nearby.getX() - target.getX();
            double dz = nearby.getZ() - target.getZ();
            double horizontal = Math.max(Math.sqrt(dx * dx + dz * dz), 1.0E-4D);
            float power = SMASH_KNOCKBACK_POWER
                    * (float) ((SMASH_KNOCKBACK_RADIUS - distance) / SMASH_KNOCKBACK_RADIUS);
            Vec3 push = new Vec3(dx / horizontal * power, SMASH_KNOCKBACK_POWER, dz / horizontal * power);
            nearby.push(push.x, push.y, push.z);
            nearby.hurtMarked = true;
        }
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.dream_mace.tooltip").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.noellesroles.dream_mace.tooltip.durability",
                Math.max(0, stack.getMaxDamage() - stack.getDamageValue()), stack.getMaxDamage())
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
