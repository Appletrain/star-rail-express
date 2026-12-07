// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
public class YouluSmokeWaveEntity extends Entity {
    private UUID ownerUuid = null;
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(
            YouluSmokeWaveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MAX_DISTANCE = SynchedEntityData.defineId(
            YouluSmokeWaveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> REMAINING_DISTANCE = SynchedEntityData.defineId(
            YouluSmokeWaveEntity.class, EntityDataSerializers.FLOAT);
    private Vec3 direction = new Vec3(0, 0, 1);
    private double speed = 0.5D;
    private double hitRadius = 4.0D;
    private int blindTicks = 8 * 20;
    private double remainingDistance = 12.0D;
    public YouluSmokeWaveEntity(EntityType<? extends YouluSmokeWaveEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
    }
    public void setup(UUID ownerUuid, Vec3 direction, double speed, double rangeBlocks,
            double hitRadius, int blindTicks, float renderRadius) {
        this.ownerUuid = ownerUuid;
        this.direction = direction.normalize();
        this.speed = speed;
        this.remainingDistance = rangeBlocks;
        this.hitRadius = hitRadius;
        this.blindTicks = blindTicks;
        this.entityData.set(RADIUS, renderRadius);
        this.entityData.set(MAX_DISTANCE, (float) rangeBlocks);
        this.entityData.set(REMAINING_DISTANCE, (float) remainingDistance);
    }
    public float getRadius() { return this.entityData.get(RADIUS); }
    public float getMaxDistance() { return this.entityData.get(MAX_DISTANCE); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RADIUS, 3.6F);
        builder.define(MAX_DISTANCE, 30.0F);
        builder.define(REMAINING_DISTANCE, 30.0F);
    }
    public double getRemainingDistance() { return this.entityData.get(REMAINING_DISTANCE); }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel serverLevel)) {
            spawnClientParticles();
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            discard();
            return;
        }
        double step = Math.min(speed, remainingDistance);
        setPos(getX() + direction.x * step, getY() + direction.y * step, getZ() + direction.z * step);
        remainingDistance -= step;
        this.entityData.set(REMAINING_DISTANCE, (float) remainingDistance);
        applyToPlayersInRange(serverLevel);
        if (remainingDistance <= 1.0e-4) { discard(); }
    }
    private void applyToPlayersInRange(ServerLevel serverLevel) {
        double r = hitRadius;
        AABB box = new AABB(getX() - r, getY() - r, getZ() - r, getX() + r, getY() + r, getZ() + r);
        for (ServerPlayer p : serverLevel.getEntitiesOfClass(ServerPlayer.class, box, GameUtils::isPlayerAliveAndSurvival)) {
            if (ownerUuid != null && ownerUuid.equals(p.getUUID())) continue;
            if (p.getEyePosition().distanceTo(position()) > r && p.position().distanceTo(position()) > r) continue;
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, blindTicks, 0, false, false, true));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, blindTicks, 0, false, false, true));
        }
    }
    private void spawnClientParticles() {
        for (int i = 0; i < 2; i++) {
            double ox = (random.nextDouble() * 2 - 1) * 1.2;
            double oy = (random.nextDouble() * 2 - 1) * 0.8;
            double oz = (random.nextDouble() * 2 - 1) * 1.2;
            level().addParticle(ParticleTypes.SMOKE, getX() + ox, getY() + oy, getZ() + oz, 0, 0.02, 0);
        }
        if (tickCount % 5 == 0) { level().addParticle(ParticleTypes.LARGE_SMOKE, getX(), getY(), getZ(), 0, 0.02, 0); }
    }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("OwnerUUID")) ownerUuid = tag.getUUID("OwnerUUID");
        direction = new Vec3(tag.getDouble("DirX"), tag.getDouble("DirY"), tag.getDouble("DirZ"));
        speed = tag.getDouble("Speed");
        hitRadius = tag.getDouble("HitRadius");
        blindTicks = tag.getInt("BlindTicks");
        remainingDistance = tag.getDouble("RemainingDistance");
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) tag.putUUID("OwnerUUID", ownerUuid);
        tag.putDouble("DirX", direction.x);
        tag.putDouble("DirY", direction.y);
        tag.putDouble("DirZ", direction.z);
        tag.putDouble("Speed", speed);
        tag.putDouble("HitRadius", hitRadius);
        tag.putInt("BlindTicks", blindTicks);
        tag.putDouble("RemainingDistance", remainingDistance);
    }
}
