// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public class MudTrapEntity extends Entity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            MudTrapEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    public static final double TRIGGER_RADIUS = 1.0;
    public static final double ROOT_RADIUS = 3.0;
    public static final int ROOT_DURATION = 6 * 20;
    private Player ownerCache = null;
    public MudTrapEntity(EntityType<?> type, Level world) {
        super(type, world);
        this.setInvisible(true);
        this.setNoGravity(true);
        this.noPhysics = true;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_UUID, Optional.empty());
    }
    public void setOwner(Player owner) {
        if (owner != null) {
            this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));
            this.ownerCache = owner;
        }
    }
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
    public boolean isVisibleTo(Player player) {
        Optional<UUID> ownerUuid = getOwnerUuid();
        return ownerUuid.isPresent() && player.getUUID().equals(ownerUuid.get());
    }
    @Override public boolean isInvisibleTo(Player player) { return !isVisibleTo(player); }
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
        try {
            checkTrigger();
        } catch (java.util.ConcurrentModificationException e) {
        }
    }
    private void checkTrigger() {
        Level world = level();
        Vec3 pos = this.position();
        AABB detectionBox = new AABB(pos.x - TRIGGER_RADIUS, pos.y - 0.5, pos.z - TRIGGER_RADIUS,
                pos.x + TRIGGER_RADIUS, pos.y + 2.0, pos.z + TRIGGER_RADIUS);
        List<Player> players = world.getEntitiesOfClass(Player.class, detectionBox, this::canTrigger);
        if (!players.isEmpty()) { triggerTrap(); }
    }
    private boolean canTrigger(Player player) {
        Optional<UUID> ownerUuid = getOwnerUuid();
        if (ownerUuid.isPresent() && player.getUUID().equals(ownerUuid.get())) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(player) || player.hasEffect(ModEffects.SAFE_TIME)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(level());
        if (gameWorld == null || !gameWorld.isRunning() || gameWorld.isKillerTeam(player)) { return false; }
        return !org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.bounceBackIfControlled(player);
    }
    private void triggerTrap() {
        if (!(level() instanceof ServerLevel serverLevel)) { return; }
        Player owner = getOwner();
        Vec3 pos = position();
        serverLevel.playSound(null, pos.x, pos.y, pos.z, SoundEvents.MUD_BREAK, SoundSource.PLAYERS, 1.5f, 0.7f);
        serverLevel.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 1.2f, 0.6f);
        serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                pos.x, pos.y + 0.2, pos.z, 60, ROOT_RADIUS * 0.6, 0.3, ROOT_RADIUS * 0.6, 0.1);
        int rooted = 0;
        for (Player victim : serverLevel.players()) {
            if (victim.position().distanceToSqr(pos) > ROOT_RADIUS * ROOT_RADIUS) { continue; }
            if (!canTrigger(victim)) { continue; }
            victim.stopRiding();
            victim.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, ROOT_DURATION, 0, false, false, true));
            victim.addEffect(new MobEffectInstance(ModEffects.USED_BANED, ROOT_DURATION, 0, false, false, true));
            victim.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ROOT_DURATION, 0, false, false, true));
            serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                    victim.getX(), victim.getY() + 0.3, victim.getZ(), 20, 0.3, 0.3, 0.3, 0.05);
            if (victim instanceof ServerPlayer serverVictim) {
                serverVictim.displayClientMessage(Component.translatable("message.noellesroles.trapper.mud_triggered_victim")
                                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            }
            rooted++;
        }
        if (owner instanceof ServerPlayer serverOwner) {
            serverOwner.displayClientMessage(Component.translatable("message.noellesroles.trapper.mud_triggered_notify", rooted)
                            .withStyle(ChatFormatting.GREEN), true);
        }
        this.discard();
    }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag nbt) {
        if (nbt.contains("OwnerUUID")) {
            try {
                UUID uuid = UUID.fromString(nbt.getString("OwnerUUID"));
                this.entityData.set(OWNER_UUID, Optional.of(uuid));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }
    @Override protected void addAdditionalSaveData(CompoundTag nbt) {
        Optional<UUID> ownerUuid = getOwnerUuid();
        ownerUuid.ifPresent(uuid -> nbt.putString("OwnerUUID", uuid.toString()));
    }
}
