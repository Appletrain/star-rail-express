// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
public class TrapperNetEntity extends ThrowableProjectile {
    private static final EntityDataAccessor<Boolean> LANDED = SynchedEntityData.defineId(
            TrapperNetEntity.class, EntityDataSerializers.BOOLEAN);
    public static final double ROOT_RADIUS = 5.0;
    public static final int ROOT_DURATION = 8 * 20;
    private static final int MAX_FLIGHT_TICKS = 10 * 20;
    private int landedTicks = 0;
    public TrapperNetEntity(EntityType<? extends TrapperNetEntity> entityType, Level level) { super(entityType, level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(LANDED, false); }
    public boolean isLanded() { return this.entityData.get(LANDED); }
    @Override public void tick() {
        if (!level().isClientSide()) {
            if (this.isRemoved()) { return; }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(level());
            if (gameWorld == null || !gameWorld.isRunning()) {
                discard();
                return;
            }
        }
        if (isLanded()) {
            if (!level().isClientSide() && ++landedTicks >= ROOT_DURATION) { discard(); }
            return;
        }
        super.tick();
        if (level().isClientSide()) {
            level().addParticle(ParticleTypes.CLOUD, getX(), getY(), getZ(), 0, 0.01, 0);
        } else if (tickCount > MAX_FLIGHT_TICKS) { discard(); }
    }
    @Override protected void onHit(HitResult result) {
        if (level().isClientSide() || isLanded()) { return; }
        if (result instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Player hit) {
            deploy(hit.position());
        } else { deploy(result.getLocation()); }
    }
    private void deploy(Vec3 pos) {
        if (!(level() instanceof ServerLevel serverLevel) || this.isRemoved()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverLevel);
        if (gameWorld == null || !gameWorld.isRunning()) {
            discard();
            return;
        }
        setPos(pos.x, pos.y, pos.z);
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        this.noPhysics = true;
        this.entityData.set(LANDED, true);
        serverLevel.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 1.5f, 0.5f);
        serverLevel.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SPIDER_AMBIENT, SoundSource.PLAYERS, 1.5f, 0.6f);
        serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBWEB.defaultBlockState()),
                pos.x, pos.y + 0.5, pos.z, 80, ROOT_RADIUS * 0.5, 0.5, ROOT_RADIUS * 0.5, 0.1);
        serverLevel.sendParticles(ParticleTypes.CLOUD,
                pos.x, pos.y + 0.3, pos.z, 30, ROOT_RADIUS * 0.4, 0.3, ROOT_RADIUS * 0.4, 0.05);
        Entity owner = getOwner();
        int rooted = 0;
        for (Player victim : serverLevel.players()) {
            if (victim == owner || !GameUtils.isPlayerAliveAndSurvival(victim) || victim.hasEffect(ModEffects.SAFE_TIME)) { continue; }
            if (gameWorld.isKillerTeam(victim)) { continue; }
            if (victim.position().distanceToSqr(pos) > ROOT_RADIUS * ROOT_RADIUS) { continue; }
            victim.stopRiding();
            victim.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, ROOT_DURATION, 0, false, false, true));
            victim.addEffect(new MobEffectInstance(ModEffects.USED_BANED, ROOT_DURATION, 0, false, false, true));
            victim.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ROOT_DURATION, 0, false, false, true));
            if (victim instanceof ServerPlayer serverVictim) {
                serverVictim.displayClientMessage(Component.translatable("message.noellesroles.trapper.net_rooted")
                                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            }
            rooted++;
        }
        if (owner instanceof ServerPlayer serverOwner) {
            serverOwner.displayClientMessage(Component.translatable("message.noellesroles.trapper.net_deployed", rooted)
                            .withStyle(ChatFormatting.GREEN), true);
        }
    }
    @Override public boolean isPickable() { return false; }
}
