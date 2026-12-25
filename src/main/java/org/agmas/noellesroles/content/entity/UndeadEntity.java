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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
public class UndeadEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> SKIN_UUID = SynchedEntityData.defineId(
            UndeadEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> FLICKERING = SynchedEntityData.defineId(
            UndeadEntity.class, EntityDataSerializers.BOOLEAN);
    public static final int DEFAULT_LIFETIME = 90 * 20;
    private static final int WARNING_FADE_TICKS = 30 * 20;
    private static final int WARNING_FLICKER_TICKS = 10 * 20;
    private static final double PERCEPTION_RANGE = 40.0D;
    private static final int ATTACK_INTERVAL = 30;
    private static final double TOUCH_RANGE = 1.6D;
    private static final float INFECTION_PER_HIT = 16.56f;
    private static final double BASE_SPEED = 0.22D;
    private static final double GHOST_SPEED_FACTOR = 0.55;
    private static final int RETARGET_INTERVAL = 10;
    private UUID ownerUuid = null;
    private Player ownerCache = null;
    private int remainingLifetime = DEFAULT_LIFETIME;
    private int attackCooldown = 0;
    private boolean slowedNearEnd = false;
    private UUID currentTargetUuid = null;
    private int retargetCooldown = 0;
    public UndeadEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.setHealth(this.getMaxHealth());
    }
    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.FOLLOW_RANGE, PERCEPTION_RANGE).add(Attributes.MOVEMENT_SPEED, BASE_SPEED)
                .add(Attributes.ATTACK_DAMAGE, 0.0);
    }
    @Override protected void registerGoals() {
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6D));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN_UUID, Optional.empty());
        builder.define(FLICKERING, false);
    }
    public void setup(Player owner, UUID skinPlayerUuid, int lifetimeTicks) {
        this.ownerUuid = owner.getUUID();
        this.ownerCache = owner;
        this.entityData.set(SKIN_UUID, Optional.ofNullable(skinPlayerUuid));
        this.remainingLifetime = lifetimeTicks;
    }
    public UUID getSkinUuid() { return this.entityData.get(SKIN_UUID).orElse(null); }
    public boolean isFlickering() { return this.entityData.get(FLICKERING); }
    public UUID getOwnerUuid() { return ownerUuid; }
    public Player getOwner() {
        if (ownerCache != null && !ownerCache.isRemoved() && ownerCache.isAlive() && ownerCache.level() == level()) {
            return ownerCache;
        }
        ownerCache = null;
        if (ownerUuid != null) { ownerCache = level().getPlayerByUUID(ownerUuid); }
        return ownerCache;
    }
    public void addLifetime(int ticks) { this.remainingLifetime += ticks; }
    public void setLifetime(int ticks) { this.remainingLifetime = ticks; }
    public int getRemainingLifetime() { return remainingLifetime; }
    @Override public void tick() {
        super.tick();
        if (this.isRemoved() || !(level() instanceof ServerLevel serverLevel)) { return; }
        this.noPhysics = true;
        this.setNoGravity(true);
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()) {
            disappear(serverLevel, false);
            return;
        }
        Player owner = getOwner();
        if (owner == null || owner.isRemoved() || !owner.isAlive() || owner.isSpectator()) {
            disappear(serverLevel, false);
            return;
        }
        remainingLifetime--;
        if (remainingLifetime <= 0) {
            disappear(serverLevel, true);
            return;
        }
        if (!slowedNearEnd && remainingLifetime <= WARNING_FADE_TICKS) {
            slowedNearEnd = true;
            var attr = this.getAttribute(Attributes.MOVEMENT_SPEED);
            if (attr != null) { attr.setBaseValue(BASE_SPEED * 0.9D); }
        }
        boolean flicker = remainingLifetime <= WARNING_FLICKER_TICKS;
        if (flicker != this.entityData.get(FLICKERING)) {
            this.entityData.set(FLICKERING, flicker);
            if (flicker) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.2f, 0.5f);
            }
        }
        spawnMistParticles(serverLevel);
        if (attackCooldown > 0) { attackCooldown--; }
        if (retargetCooldown > 0) { retargetCooldown--; }
        ServerPlayer victim = resolveCurrentTarget(serverLevel, gameWorldComponent);
        if (victim == null || retargetCooldown <= 0) {
            retargetCooldown = RETARGET_INTERVAL;
            ServerPlayer reselected = selectBestTarget(serverLevel, gameWorldComponent);
            if (reselected != null) {
                victim = reselected;
                currentTargetUuid = reselected.getUUID();
            } else if (victim == null) { currentTargetUuid = null; }
        }
        if (victim != null) {
            setTarget(victim);
            getLookControl().setLookAt(victim);
            ghostChase(victim);
            if (attackCooldown <= 0 && this.distanceToSqr(victim) <= TOUCH_RANGE * TOUCH_RANGE) {
                performAttack(serverLevel, owner, victim);
            }
        } else { setTarget(null); }
    }
    private void ghostChase(ServerPlayer victim) {
        getNavigation().stop();
        Vec3 selfCenter = this.position().add(0, this.getBbHeight() * 0.5, 0);
        Vec3 targetCenter = victim.position().add(0, victim.getBbHeight() * 0.5, 0);
        Vec3 dir = targetCenter.subtract(selfCenter);
        double dist = dir.length();
        if (dist > 0.05) {
            var attr = this.getAttribute(Attributes.MOVEMENT_SPEED);
            double speed = (attr != null ? attr.getValue() : BASE_SPEED) * GHOST_SPEED_FACTOR;
            Vec3 step = dir.scale(Math.min(speed, dist) / dist);
            this.move(MoverType.SELF, step);
        }
        this.setDeltaMovement(Vec3.ZERO);
    }
    private ServerPlayer resolveCurrentTarget(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        if (currentTargetUuid == null) { return null; }
        if (!(serverLevel.getPlayerByUUID(currentTargetUuid) instanceof ServerPlayer victim)) { return null; }
        if (!isValidVictim(victim, gameWorldComponent)) { return null; }
        if (this.distanceToSqr(victim) > PERCEPTION_RANGE * PERCEPTION_RANGE) { return null; }
        return victim;
    }
    private ServerPlayer selectBestTarget(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        return serverLevel.players().stream().filter(p -> isValidVictim(p, gameWorldComponent))
                .filter(p -> this.distanceToSqr(p) <= PERCEPTION_RANGE * PERCEPTION_RANGE)
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }
    private boolean isValidVictim(ServerPlayer p, SREGameWorldComponent gameWorldComponent) {
        return p.gameMode.getGameModeForPlayer() == GameType.ADVENTURE && GameUtils.isPlayerAliveAndSurvival(p)
                && !p.hasEffect(ModEffects.SAFE_TIME)
                && !p.getUUID().equals(ownerUuid) && !gameWorldComponent.isKillerTeam(p);
    }
    private void performAttack(ServerLevel serverLevel, Player owner, ServerPlayer victim) {
        attackCooldown = ATTACK_INTERVAL;
        this.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        ModComponents.UNDEAD_LORD.maybeGet(owner).ifPresent(comp -> comp.addInfection(victim, INFECTION_PER_HIT));
        float damage = (float) NoellesRolesConfig.HANDLER.instance().undeadLordUndeadAttackDamage;
        if (damage > 0f) {
            DamageSource source = owner.damageSources().playerAttack(owner);
            victim.hurt(source, damage);
        }
        serverLevel.playSound(null, victim.blockPosition(), SoundEvents.ZOMBIE_INFECT, SoundSource.HOSTILE, 0.8f, 0.7f);
    }
    private void spawnMistParticles(ServerLevel serverLevel) {
        if (this.tickCount % 4 != 0) { return; }
        int count = remainingLifetime <= WARNING_FADE_TICKS ? 1 : 2;
        serverLevel.sendParticles(ParticleTypes.WITCH, getX(), getY() + 1.0D, getZ(), count, 0.3D, 0.5D, 0.3D, 0.01D);
    }
    private void disappear(ServerLevel serverLevel, boolean fullyAged) {
        if (this.isRemoved()) { return; }
        serverLevel.sendParticles(ParticleTypes.DRAGON_BREATH, getX(), getY() + 1.0D, getZ(), 25, 0.4D, 0.8D, 0.4D, 0.02D);
        serverLevel.playSound(null, blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.7f, 0.6f);
        Player owner = getOwner();
        if (owner != null) {
            ModComponents.UNDEAD_LORD.maybeGet(owner).ifPresent(comp -> comp.onUndeadRemoved(this.getUUID()));
        }
        discard();
    }
    public static boolean shouldWaiveGunCooldown(SREGameWorldComponent game, Player shooter,
            net.minecraft.world.entity.Entity target) {
        if (!(target instanceof UndeadEntity undead) || undead.isRemoved() || game == null || shooter == null) {
            return false;
        }
        var role = game.getRole(shooter);
        return role != null && (role.isInnocent() || role.isVigilanteTeam())
                && !role.canUseKiller() && !role.isNeutrals();
    }
    public void shotByGun(ServerPlayer shooter) {
        if (this.isRemoved()) { return; }
        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.playSound(null, blockPosition(), SoundEvents.ZOMBIE_DEATH, SoundSource.HOSTILE, 1.0f, 0.7f);
            disappear(serverLevel, false);
        }
    }
    @Override public boolean hurt(DamageSource damageSource, float amount) {
        if (this.isRemoved() || !(level() instanceof ServerLevel serverLevel)) { return false; }
        boolean voidDamage = damageSource.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD);
        serverLevel.playSound(null, blockPosition(), SoundEvents.ZOMBIE_DEATH,
                SoundSource.HOSTILE, 1.0f, voidDamage ? 0.6f : 0.7f);
        disappear(serverLevel, false);
        return true;
    }
    @Override public boolean isCurrentlyGlowing() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override protected boolean canRide(net.minecraft.world.entity.Entity entity) { return false; }
    @Override public boolean removeWhenFarAway(double distanceToClosestPlayer) { return false; }
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerUuid != null) { tag.putUUID("OwnerUUID", ownerUuid); }
        UUID skin = getSkinUuid();
        if (skin != null) { tag.putUUID("SkinUUID", skin); }
        tag.putInt("RemainingLifetime", remainingLifetime);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUUID")) { ownerUuid = tag.getUUID("OwnerUUID"); }
        if (tag.hasUUID("SkinUUID")) { this.entityData.set(SKIN_UUID, Optional.of(tag.getUUID("SkinUUID"))); }
        remainingLifetime = tag.contains("RemainingLifetime") ? tag.getInt("RemainingLifetime") : DEFAULT_LIFETIME;
    }
}
