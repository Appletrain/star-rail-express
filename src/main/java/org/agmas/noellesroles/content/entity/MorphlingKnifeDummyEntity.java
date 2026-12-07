// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModEntities;
import java.util.Optional;
import java.util.UUID;
public class MorphlingKnifeDummyEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> SKIN_UUID = SynchedEntityData.defineId(
            MorphlingKnifeDummyEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final double BASE_SPEED = 0.23D;
    private UUID ownerUuid = null;
    private Player ownerCache = null;
    private int remainingLifetime = 10 * 20;
    private float forwardYaw = 0.0F;
    private int repathTimer = 0;
    public MorphlingKnifeDummyEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setHealth(2.0F);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 2.0).add(Attributes.MOVEMENT_SPEED, BASE_SPEED)
                .add(Attributes.ATTACK_DAMAGE, 0.0);
    }
    @Override protected void registerGoals() {
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN_UUID, Optional.empty());
    }
    public void setup(Player owner, UUID skinPlayerUuid, int lifetimeTicks, float yaw) {
        this.ownerUuid = owner.getUUID();
        this.ownerCache = owner;
        this.entityData.set(SKIN_UUID, Optional.ofNullable(skinPlayerUuid));
        this.remainingLifetime = lifetimeTicks;
        this.forwardYaw = yaw;
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.setYBodyRot(yaw);
        this.setYHeadRot(yaw);
    }
    public UUID getSkinUuid() { return this.entityData.get(SKIN_UUID).orElse(null); }
    public Player getOwner() {
        if (ownerCache != null && !ownerCache.isRemoved() && ownerCache.isAlive() && ownerCache.level() == level()) {
            return ownerCache;
        }
        ownerCache = null;
        if (ownerUuid != null) { ownerCache = level().getPlayerByUUID(ownerUuid); }
        return ownerCache;
    }
    @Override public void tick() {
        super.tick();
        if (this.isRemoved() || !(level() instanceof ServerLevel serverLevel)) { return; }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()) {
            vanish(serverLevel);
            return;
        }
        Player owner = getOwner();
        if (owner == null || owner.isRemoved() || !owner.isAlive() || owner.isSpectator()) {
            vanish(serverLevel);
            return;
        }
        remainingLifetime--;
        if (remainingLifetime <= 0) {
            vanish(serverLevel);
            return;
        }
        spawnTrailParticles(serverLevel);
        if (--repathTimer <= 0 || getNavigation().isDone()) {
            repathTimer = 10;
            double rad = Math.toRadians(forwardYaw);
            double dx = -Math.sin(rad);
            double dz = Math.cos(rad);
            getNavigation().moveTo(getX() + dx * 8.0D, getY(), getZ() + dz * 8.0D, 1.0D);
        }
    }
    private void spawnTrailParticles(ServerLevel serverLevel) {
        if (this.tickCount % 3 != 0) { return; }
        serverLevel.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.0D, getZ(), 1, 0.2D, 0.4D, 0.2D, 0.01D);
    }
    private void vanish(ServerLevel serverLevel) {
        if (this.isRemoved()) { return; }
        serverLevel.sendParticles(ParticleTypes.POOF, getX(), getY() + 1.0D, getZ(), 15, 0.3D, 0.6D, 0.3D, 0.02D);
        serverLevel.playSound(null, blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.6f, 1.4f);
        discard();
    }
    private void burstIntoFlash(ServerLevel serverLevel) {
        if (this.isRemoved()) { return; }
        FlashGrenadeEntity flash = new FlashGrenadeEntity(ModEntities.FLASH_GRENADE, serverLevel);
        Player owner = getOwner();
        if (owner != null) { flash.setOwner(owner); }
        flash.setPosRaw(getX(), getY() + 0.5D, getZ());
        flash.setDeltaMovement(0.0D, -0.2D, 0.0D);
        serverLevel.addFreshEntity(flash);
        serverLevel.playSound(null, blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.6f, 1.2f);
        discard();
    }
    @Override public boolean hurt(DamageSource damageSource, float amount) {
        if (this.isRemoved() || !(level() instanceof ServerLevel serverLevel)) { return false; }
        Entity attacker = damageSource.getEntity();
        if (attacker != null) {
            burstIntoFlash(serverLevel);
        } else { vanish(serverLevel); }
        return true;
    }
    @Override public boolean isPushable() { return false; }
    @Override protected boolean canRide(Entity entity) { return false; }
    @Override public boolean removeWhenFarAway(double distanceToClosestPlayer) { return false; }
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerUuid != null) { tag.putUUID("OwnerUUID", ownerUuid); }
        UUID skin = getSkinUuid();
        if (skin != null) { tag.putUUID("SkinUUID", skin); }
        tag.putInt("RemainingLifetime", remainingLifetime);
        tag.putFloat("ForwardYaw", forwardYaw);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUUID")) { ownerUuid = tag.getUUID("OwnerUUID"); }
        if (tag.hasUUID("SkinUUID")) { this.entityData.set(SKIN_UUID, Optional.of(tag.getUUID("SkinUUID"))); }
        remainingLifetime = tag.contains("RemainingLifetime") ? tag.getInt("RemainingLifetime") : 200;
        forwardYaw = tag.getFloat("ForwardYaw");
    }
}
