// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
public class KuiXiPuppetEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            KuiXiPuppetEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private Player ownerCache = null;
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER_UUID, Optional.empty());
    }
    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.FOLLOW_RANGE, 16.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 0.0);
    }
    private GameProfile skinProfile = null;
    private static final int PUPPET_LIFETIME = 20 * 20;
    private int remainingLifetime = PUPPET_LIFETIME;
    private String ownerName = "";
    private int moveTimer = 0;
    public KuiXiPuppetEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setHealth(1.0F);
    }
    @Override protected void registerGoals() {
        this.goalSelector.addGoal(1, new RandomStrollGoal(this, 0.6D));
        this.goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }
    public void setOwner(Player owner) {
        this.ownerName = owner.getName().getString();
        if (owner instanceof ServerPlayer serverPlayer) { this.skinProfile = serverPlayer.getGameProfile(); }
        this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));
    }
    public UUID getOwnerUuid() { return this.entityData.get(OWNER_UUID).orElse(null); }
    public Player getOwner() {
        if (ownerCache != null && ownerCache.isAlive()) { return ownerCache; }
        UUID ownerUuid = getOwnerUuid();
        if (ownerUuid != null) {
            ownerCache = level().getPlayerByUUID(ownerUuid);
            return ownerCache;
        }
        return null;
    }
    @Override public void tick() {
        super.tick();
        remainingLifetime--;
        if (remainingLifetime <= 0) {
            disappear();
            return;
        }
        moveTimer++;
        if (moveTimer >= 100) {
            moveTimer = 0;
            randomMove();
        }
        if (this.level() instanceof ServerLevel sl) {
            if (remainingLifetime % 20 == 0) {
                UUID ownerUuid = getOwnerUuid();
                Player owner = sl.getPlayerByUUID(ownerUuid);
                if (owner == null || !owner.isAlive()) {
                    disappear();
                    return;
                }
            }
        }
    }
    @SuppressWarnings("deprecation")
    private void randomMove() {
        if (level().isClientSide)
            return;
        Random random = new Random();
        if (random.nextFloat() < 0.3f) { return; }
        BlockPos currentPos = this.blockPosition();
        int x = currentPos.getX() + random.nextInt(17) - 8;
        int z = currentPos.getZ() + random.nextInt(17) - 8;
        int y = currentPos.getY();
        BlockPos targetPos = new BlockPos(x, y, z);
        for (int dy = -2; dy <= 2; dy++) {
            BlockPos testPos = targetPos.offset(0, dy, 0);
            if (level().getBlockState(testPos).isAir() && level().getBlockState(testPos.below()).isSolid()) {
                targetPos = testPos;
                break;
            }
        }
        this.getNavigation().moveTo(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5, 0.6D);
    }
    @Override public boolean hurt(DamageSource damageSource, float amount) {
        disappear();
        return true;
    }
    private void disappear() {
        if (level().isClientSide)
            return;
        level().playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.5F, 1.5F);
        this.discard();
    }
    public GameProfile getSkinProfile() { return skinProfile; }
    @Override public void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        UUID ownerUuid = getOwnerUuid();
        if (ownerUuid != null)
            compound.putUUID("OwnerUUID", ownerUuid);
        compound.putInt("RemainingLifetime", remainingLifetime);
        compound.putInt("MoveTimer", moveTimer);
        compound.putString("OwnerName", ownerName);
    }
    @Override public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        if (compound.contains("OwnerUUID")) { this.entityData.set(OWNER_UUID, Optional.of(compound.getUUID("OwnerUUID"))); }
        remainingLifetime = compound.getInt("RemainingLifetime");
        moveTimer = compound.getInt("MoveTimer");
        ownerName = compound.getString("OwnerName");
    }
    @Override public boolean isPushable() { return false; }
    @Override protected boolean canRide(net.minecraft.world.entity.Entity entity) { return false; }
    public float getRemainingLifetimeSeconds() { return remainingLifetime / 20.0f; }
    public String getOwnerName() { return ownerName; }
}
