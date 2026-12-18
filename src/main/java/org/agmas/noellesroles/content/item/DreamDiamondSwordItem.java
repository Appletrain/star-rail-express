// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import io.wifi.starrailexpress.game.GameConstants;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import java.util.List;
public class DreamDiamondSwordItem extends SwordItem implements SREItemProperties.LeftClickHurtable, TrainWeapon {
    public static final ResourceLocation DEATH_REASON = GameConstants.DeathReasons.DREAM_DIAMOND_SWORD;
    private static final net.minecraft.world.item.Tier LOW_DURABILITY_DIAMOND = new net.minecraft.world.item.Tier() {
        @Override public int getUses() { return 12; }
        @Override public float getSpeed() { return Tiers.DIAMOND.getSpeed(); }
        @Override public float getAttackDamageBonus() { return Tiers.DIAMOND.getAttackDamageBonus(); }
        @Override public net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> getIncorrectBlocksForDrops() {
            return Tiers.DIAMOND.getIncorrectBlocksForDrops();
        }
        @Override public int getEnchantmentValue() { return Tiers.DIAMOND.getEnchantmentValue(); }
        @Override public net.minecraft.world.item.crafting.Ingredient getRepairIngredient() {
            return Tiers.DIAMOND.getRepairIngredient();
        }
    };
    public DreamDiamondSwordItem(Properties properties) { super(LOW_DURABILITY_DIAMOND, properties); }
    @Override public boolean onServerAttack(ServerPlayer attacker, ServerPlayer target, ItemStack mainhandItem) {
        if (!GameUtils.isPlayerAliveAndSurvival(attacker) || !GameUtils.isPlayerAliveAndSurvival(target)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (!gameWorld.getRole(attacker).canUseSpVanillaWeapon()) { return false; }
        if (mainhandItem.getMaxDamage() > 0 && mainhandItem.getDamageValue() >= mainhandItem.getMaxDamage()) {
            attacker.displayClientMessage(Component.translatable("item.noellesroles.dream_diamond_sword.no_durability")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        float damage = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE)
                + org.agmas.noellesroles.game.roles.killer.dream.DreamPlayerComponent.swordBonus(attacker);
        float charge = attacker.getAttackStrengthScale(0.5F);
        damage *= 0.2F + charge * charge * 0.8F;
        attacker.resetAttackStrengthTicker();
        if (damage <= 0.0F) { return false; }
        boolean fullCharge = charge > 0.9F;
        boolean crit = fullCharge && attacker.fallDistance > 0.0F && !attacker.onGround()
                && !attacker.onClimbable() && !attacker.isInWater()
                && !attacker.hasEffect(MobEffects.BLINDNESS) && !attacker.isPassenger() && !attacker.isSprinting();
        if (crit) { damage *= 1.5F; }
        boolean sweep = fullCharge && !crit && !attacker.isSprinting() && attacker.onGround()
                && (attacker.walkDist - attacker.walkDistO) < attacker.getSpeed();
        int virtualDamage = Math.max(1, Math.round(damage));
        if (!DreamHealthComponent.KEY.get(target).hurt(attacker, virtualDamage, DEATH_REASON)) { return false; }
        mainhandItem.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
        if (GameUtils.isPlayerAliveAndSurvival(target)) {
            target.invulnerableTime = 0;
            target.hurt(target.damageSources().playerAttack(attacker), 1.0F);
        }
        if (attacker.level() instanceof ServerLevel serverLevel) {
            if (sweep) {
                for (ServerPlayer nearby : serverLevel.players()) {
                    if (nearby == attacker || nearby == target || !GameUtils.isPlayerAliveAndSurvival(nearby)) { continue; }
                    if (!target.getBoundingBox().inflate(1.0D, 0.25D, 1.0D).intersects(nearby.getBoundingBox())
                            || attacker.distanceToSqr(nearby) >= 9.0D) { continue; }
                    if (DreamHealthComponent.KEY.get(nearby).hurt(attacker, 1, DEATH_REASON)
                            && GameUtils.isPlayerAliveAndSurvival(nearby)) {
                        nearby.knockback(0.4F, Math.sin(attacker.getYRot() * (Math.PI / 180.0D)),
                                -Math.cos(attacker.getYRot() * (Math.PI / 180.0D)));
                    }
                }
                attacker.sweepAttack();
                serverLevel.playSound(null, attacker.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.PLAYERS, 1.0F, 1.0F);
            } else if (crit) {
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        target.getX(), target.getY(0.5D), target.getZ(), 10, 0.3D, 0.3D, 0.3D, 0.2D);
                serverLevel.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT,
                        SoundSource.PLAYERS, 1.0F, 1.0F);
            } else {
                serverLevel.playSound(null, target.blockPosition(),
                        fullCharge ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK,
                        SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        }
        return false;
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.dream_diamond_sword.tooltip").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.noellesroles.dream_diamond_sword.tooltip.durability",
                Math.max(0, stack.getMaxDamage() - stack.getDamageValue()), stack.getMaxDamage())
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
