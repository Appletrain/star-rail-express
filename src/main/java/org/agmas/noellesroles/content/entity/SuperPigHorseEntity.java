// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.PredecessorHorseArmorItem;
public class SuperPigHorseEntity extends Horse {
    public static final int LIFETIME_TICKS = 120 * 20;
    private int lifeTicks = 0;
    private boolean landed = false;
    public SuperPigHorseEntity(EntityType<? extends Horse> entityType, Level level) {
        super(entityType, level);
        this.setTamed(true);
        io.wifi.starrailexpress.api.WorldInteractionRules.protectRoleEntity(this);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return createBaseHorseAttributes().add(Attributes.MAX_HEALTH, 12.0).add(Attributes.MOVEMENT_SPEED, 0.315)
                .add(Attributes.JUMP_STRENGTH, 0.8);
    }
    public static final double BASE_MAX_HEALTH = 12.0;
    public static final double BASE_MOVEMENT_SPEED = 0.315;
    private void updateArmorAttributes() {
        boolean armored = this.getBodyArmorItem().getItem() instanceof PredecessorHorseArmorItem;
        double maxHealth = armored ? BASE_MAX_HEALTH + 4.0 : BASE_MAX_HEALTH;
        double speed = armored ? BASE_MOVEMENT_SPEED * 1.12 : BASE_MOVEMENT_SPEED;
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(maxHealth);
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);
    }
    @Override public boolean isSaddled() { return true; }
    @Override public boolean isTamed() { return true; }
    @Override protected boolean canAddPassenger(Entity passenger) { return this.getPassengers().size() < 3; }
    @Override protected void positionRider(Entity passenger, MoveFunction moveFunction) {
        super.positionRider(passenger, moveFunction);
        int index = this.getPassengers().indexOf(passenger);
        if (index == 1) {
            Vec3 back = new Vec3(0.0, 0.0, -0.75).yRot(-this.yBodyRot * ((float) Math.PI / 180F));
            moveFunction.accept(passenger, passenger.getX() + back.x, passenger.getY(), passenger.getZ() + back.z);
        } else if (index == 2) {
            Vec3 farBack = new Vec3(-0.35, 0.0, -1.4).yRot(-this.yBodyRot * ((float) Math.PI / 180F));
            moveFunction.accept(passenger, passenger.getX() + farBack.x, passenger.getY(), passenger.getZ() + farBack.z);
        }
    }
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack handItem = player.getItemInHand(hand);
        if (handItem.getItem() instanceof AnimalArmorItem) {
            if (!this.level().isClientSide) {
                ItemStack old = this.getBodyArmorItem();
                this.setBodyArmorItem(handItem.copyWithCount(1));
                handItem.shrink(1);
                if (!old.isEmpty()) { player.getInventory().add(old); }
                updateArmorAttributes();
                if (handItem.getItem() instanceof org.agmas.noellesroles.content.item.PredecessorHorseArmorItem) {
                    this.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.REGENERATION, 200, 0, false, false, true));
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        if (!player.isPassenger() && this.getPassengers().size() < 3) {
            if (!this.level().isClientSide) { player.startRiding(this); }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return InteractionResult.PASS;
    }
    @Override public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) { return false; }
    @Override public void tick() {
        super.tick();
        if (this.level().isClientSide) { return; }
        ServerLevel serverLevel = (ServerLevel) this.level();
        if (!landed) {
            serverLevel.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.0, this.getZ(), 5, 0.5, 0.5, 0.5, 0.02);
            serverLevel.sendParticles(ParticleTypes.FIREWORK,
                    this.getX(), this.getY() + 1.0, this.getZ(), 3, 0.35, 0.55, 0.35, 0.05);
            if (this.onGround() || this.isInWater()) {
                landed = true;
                serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                        this.getX(), this.getY() + 0.5, this.getZ(), 1, 0, 0, 0, 0);
                serverLevel.sendParticles(ParticleTypes.CLOUD,
                        this.getX(), this.getY() + 0.2, this.getZ(), 50, 2.0, 0.4, 2.0, 0.1);
                this.level().playSound(null, this.blockPosition(),
                        SoundEvents.GENERIC_EXPLODE.value(), SoundSource.NEUTRAL, 2.2F, 1.0F);
                this.level().playSound(null, this.blockPosition(), SoundEvents.HORSE_ANGRY, SoundSource.NEUTRAL, 1.7F, 0.9F);
            }
        }
        lifeTicks++;
        int remaining = LIFETIME_TICKS - lifeTicks;
        if (remaining <= 100 && remaining > 0 && remaining % 10 == 0) {
            serverLevel.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 5, 0.5, 0.5, 0.5, 0.01);
        }
        if (remaining <= 0) {
            this.ejectPassengers();
            serverLevel.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 0.8, this.getZ(), 40, 0.8, 0.8, 0.8, 0.05);
            this.level().playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.2F, 0.8F);
            this.discard();
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag compoundTag) {
        super.addAdditionalSaveData(compoundTag);
        compoundTag.putInt("SuperPigLifeTicks", this.lifeTicks);
        compoundTag.putBoolean("SuperPigLanded", this.landed);
    }
    @Override public void readAdditionalSaveData(CompoundTag compoundTag) {
        super.readAdditionalSaveData(compoundTag);
        this.lifeTicks = compoundTag.getInt("SuperPigLifeTicks");
        this.landed = compoundTag.getBoolean("SuperPigLanded");
        updateArmorAttributes();
    }
}
