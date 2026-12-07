// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import java.util.Optional;
import java.util.UUID;
public class YouluAnchorEntity extends Entity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            YouluAnchorEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final double GRAVITY = 0.06D;
    private float forwardYaw = 0.0F;
    private double speed = 0.25D;
    private boolean stopped = false;
    private int remainingLifetime = 60 * 20;
    public YouluAnchorEntity(EntityType<? extends YouluAnchorEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = false;
    }
    public void setup(UUID ownerUuid, float yaw, double speed, int lifetimeTicks) {
        this.entityData.set(OWNER_UUID, Optional.ofNullable(ownerUuid));
        this.forwardYaw = yaw;
        this.speed = speed;
        this.remainingLifetime = lifetimeTicks;
        this.setYRot(yaw);
    }
    public UUID getOwnerUuid() { return this.entityData.get(OWNER_UUID).orElse(null); }
    public boolean isVisibleTo(Player viewer) {
        UUID owner = getOwnerUuid();
        return owner != null && owner.equals(viewer.getUUID());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_UUID, Optional.empty());
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            discard();
            return;
        }
        UUID owner = getOwnerUuid();
        Player ownerPlayer = owner != null ? level().getPlayerByUUID(owner) : null;
        if (ownerPlayer == null || !ownerPlayer.isAlive() || ownerPlayer.isSpectator()) {
            discard();
            return;
        }
        if (--remainingLifetime <= 0) {
            discard();
            return;
        }
        double vy = getDeltaMovement().y - GRAVITY;
        double dx = 0, dz = 0;
        if (!stopped) {
            double rad = Math.toRadians(forwardYaw);
            dx = -Math.sin(rad) * speed;
            dz = Math.cos(rad) * speed;
        }
        setDeltaMovement(dx, vy, dz);
        double oldX = getX();
        double oldZ = getZ();
        move(MoverType.SELF, getDeltaMovement());
        if (horizontalCollision && !stopped) {
            double actualDx = getX() - oldX;
            double actualDz = getZ() - oldZ;
            boolean blockedX = Math.abs(actualDx) < Math.abs(dx) * 0.3 && Math.abs(dx) > 0.001;
            boolean blockedZ = Math.abs(actualDz) < Math.abs(dz) * 0.3 && Math.abs(dz) > 0.001;
            double slideDx = 0, slideDz = 0;
            if (blockedX && !blockedZ) {
                slideDz = dz > 0 ? speed : -speed;
                forwardYaw = dz > 0 ? 0 : 180;
            } else if (blockedZ && !blockedX) {
                slideDx = dx > 0 ? speed : -speed;
                forwardYaw = dx > 0 ? -90 : 90;
            }
            if (blockedX != blockedZ) {
                setYRot(forwardYaw);
                setDeltaMovement(slideDx, getDeltaMovement().y, slideDz);
                move(MoverType.SELF, getDeltaMovement());
            } else { stopped = true; }
        }
        if (onGround()) { setDeltaMovement(getDeltaMovement().x, 0, getDeltaMovement().z); }
    }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("OwnerUUID")) { this.entityData.set(OWNER_UUID, Optional.of(tag.getUUID("OwnerUUID"))); }
        forwardYaw = tag.getFloat("ForwardYaw");
        speed = tag.getDouble("Speed");
        stopped = tag.getBoolean("Stopped");
        remainingLifetime = tag.getInt("RemainingLifetime");
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        UUID owner = getOwnerUuid();
        if (owner != null) { tag.putUUID("OwnerUUID", owner); }
        tag.putFloat("ForwardYaw", forwardYaw);
        tag.putDouble("Speed", speed);
        tag.putBoolean("Stopped", stopped);
        tag.putInt("RemainingLifetime", remainingLifetime);
    }
}
