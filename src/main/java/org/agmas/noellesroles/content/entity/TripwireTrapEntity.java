// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
public class TripwireTrapEntity extends Entity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            TripwireTrapEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Byte> WIRE_DIRECTION = SynchedEntityData.defineId(
            TripwireTrapEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> WIRE_LENGTH = SynchedEntityData.defineId(
            TripwireTrapEntity.class, EntityDataSerializers.FLOAT);
    public static final int SLOW_AMPLIFIER = 5;
    public static final int SLOW_DURATION = 4 * 20;
    public static final double WIRE_HALF_THICKNESS = 0.2;
    private static final int RETRIGGER_THROTTLE = SLOW_DURATION;
    private final Map<UUID, Integer> victimThrottle = new HashMap<>();
    private Player ownerCache = null;
    public TripwireTrapEntity(EntityType<?> type, Level world) {
        super(type, world);
        this.setNoGravity(true);
        this.noPhysics = true;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(WIRE_DIRECTION, (byte) Direction.NORTH.get3DDataValue());
        builder.define(WIRE_LENGTH, 0.0F);
    }
    public void setupWire(Player owner, Direction direction, double length) {
        this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));
        this.ownerCache = owner;
        this.entityData.set(WIRE_DIRECTION, (byte) direction.get3DDataValue());
        this.entityData.set(WIRE_LENGTH, (float) length);
        this.setBoundingBox(this.makeBoundingBox());
    }
    public Direction getWireDirection() { return Direction.from3DDataValue(this.entityData.get(WIRE_DIRECTION)); }
    public double getWireLength() { return this.entityData.get(WIRE_LENGTH); }
    public Optional<UUID> getOwnerUuid() { return this.entityData.get(OWNER_UUID); }
    public Player getOwner() {
        if (ownerCache != null && !ownerCache.isRemoved() && ownerCache.isAlive() && ownerCache.level() == level()) {
            return ownerCache;
        }
        ownerCache = null;
        Optional<UUID> ownerUuid = getOwnerUuid();
        if (ownerUuid.isPresent()) {
            ownerCache = level().getPlayerByUUID(ownerUuid.get());
            return ownerCache;
        }
        return null;
    }
    @Override protected AABB makeBoundingBox() {
        Vec3 pos = position();
        double len = getWireLength();
        Direction dir = getWireDirection();
        if (len <= 0) { return new AABB(pos.x - 0.25, pos.y - 0.1, pos.z - 0.25, pos.x + 0.25, pos.y + 0.1, pos.z + 0.25); }
        Vec3 end = pos.add(dir.getStepX() * len, 0, dir.getStepZ() * len);
        return new AABB(Math.min(pos.x, end.x) - WIRE_HALF_THICKNESS, pos.y - WIRE_HALF_THICKNESS,
                Math.min(pos.z, end.z) - WIRE_HALF_THICKNESS, Math.max(pos.x, end.x) + WIRE_HALF_THICKNESS,
                pos.y + WIRE_HALF_THICKNESS, Math.max(pos.z, end.z) + WIRE_HALF_THICKNESS);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
        super.onSyncedDataUpdated(data);
        if (WIRE_DIRECTION.equals(data) || WIRE_LENGTH.equals(data)) { this.setBoundingBox(this.makeBoundingBox()); }
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide() || this.isRemoved()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            this.discard();
            return;
        }
        Player owner = getOwner();
        if (owner == null || owner.isRemoved() || !GameUtils.isPlayerAliveAndSurvival(owner)
                || !gameWorld.isRole(owner, ModRoles.TRAPPER)) {
            this.discard();
            return;
        }
        victimThrottle.replaceAll((uuid, ticks) -> ticks - 1);
        victimThrottle.values().removeIf(ticks -> ticks <= 0);
        checkTrigger();
    }
    private void checkTrigger() {
        Level world = level();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(world);
        if (gameWorld == null || !gameWorld.isRunning()) { return; }
        AABB wireBox = getBoundingBox().inflate(0.1);
        List<Player> players = world.getEntitiesOfClass(Player.class, wireBox, player -> {
            Optional<UUID> ownerUuid = getOwnerUuid();
            if (ownerUuid.isPresent() && player.getUUID().equals(ownerUuid.get())) { return false; }
            if (!GameUtils.isPlayerAliveAndSurvival(player) || player.hasEffect(ModEffects.SAFE_TIME)) { return false; }
            if (gameWorld.isKillerTeam(player)) { return false; }
            if (org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.bounceBackIfControlled(player)) {
                return false;
            }
            return true;
        });
        for (Player victim : players) { triggerOn(victim); }
    }
    private void triggerOn(Player victim) {
        if (victimThrottle.containsKey(victim.getUUID())) { return; }
        victimThrottle.put(victim.getUUID(), RETRIGGER_THROTTLE);
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_DURATION, SLOW_AMPLIFIER, false, true, true));
        Player owner = getOwner();
        if (owner != null && io.wifi.starrailexpress.SRE.REPLAY_MANAGER != null) {
            io.wifi.starrailexpress.SRE.REPLAY_MANAGER.recordTrapTriggered(owner.getUUID(), victim.getUUID());
        }
        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                    SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 1.0f, 0.8f);
            serverLevel.sendParticles(ParticleTypes.CRIT,
                    victim.getX(), victim.getY() + 0.5, victim.getZ(), 12, 0.3, 0.3, 0.3, 0.1);
        }
        if (victim instanceof ServerPlayer serverVictim) {
            serverVictim.addEffect(new MobEffectInstance(MobEffects.GLOWING, SLOW_DURATION, SLOW_AMPLIFIER, false, true, true));
            serverVictim.addEffect(new MobEffectInstance(
                    MobEffects.BLINDNESS, SLOW_DURATION, SLOW_AMPLIFIER, false, true, true));
            serverVictim.displayClientMessage(Component.translatable("message.noellesroles.trapper.tripwire_slowed")
                            .withStyle(ChatFormatting.RED), true);
        }
        if (owner instanceof ServerPlayer serverOwner) {
            serverOwner.displayClientMessage(
                    Component.translatable("message.noellesroles.trapper.tripwire_hit_notify", victim.getName())
                            .withStyle(ChatFormatting.GREEN), true);
        }
    }
    public void shotDown(ServerPlayer shooter) {
        if (level().isClientSide() || this.isRemoved()) { return; }
        if (level() instanceof ServerLevel serverLevel) {
            Vec3 mid = position().add(getWireDirection().getStepX() * getWireLength() / 2, 0,
                    getWireDirection().getStepZ() * getWireLength() / 2);
            serverLevel.playSound(null, mid.x, mid.y, mid.z, SoundEvents.TRIPWIRE_CLICK_OFF, SoundSource.PLAYERS, 1.0f, 1.4f);
            serverLevel.sendParticles(ParticleTypes.WAX_OFF, mid.x, mid.y, mid.z, 20,
                    Math.abs(getWireDirection().getStepX()) * getWireLength() / 2 + 0.1, 0.1,
                    Math.abs(getWireDirection().getStepZ()) * getWireLength() / 2 + 0.1, 0.0);
        }
        if (shooter != null) {
            shooter.displayClientMessage(Component.translatable("message.noellesroles.trapper.tripwire_dismantled")
                            .withStyle(ChatFormatting.GREEN), true);
        }
        Player owner = getOwner();
        if (owner instanceof ServerPlayer serverOwner && serverOwner != shooter) {
            serverOwner.displayClientMessage(Component.translatable("message.noellesroles.trapper.tripwire_dismantled_notify",
                            shooter != null ? shooter.getName() : Component.literal("?")).withStyle(ChatFormatting.RED), true);
        }
        this.discard();
    }
    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag nbt) {
        if (nbt.contains("OwnerUUID")) {
            try {
                UUID uuid = UUID.fromString(nbt.getString("OwnerUUID"));
                this.entityData.set(OWNER_UUID, Optional.of(uuid));
            } catch (IllegalArgumentException ignored) {
            }
        }
        this.entityData.set(WIRE_DIRECTION, nbt.getByte("WireDirection"));
        this.entityData.set(WIRE_LENGTH, nbt.getFloat("WireLength"));
        this.setBoundingBox(this.makeBoundingBox());
    }
    @Override protected void addAdditionalSaveData(CompoundTag nbt) {
        Optional<UUID> ownerUuid = getOwnerUuid();
        ownerUuid.ifPresent(uuid -> nbt.putString("OwnerUUID", uuid.toString()));
        nbt.putByte("WireDirection", this.entityData.get(WIRE_DIRECTION));
        nbt.putFloat("WireLength", this.entityData.get(WIRE_LENGTH));
    }
}
