// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.game.GameUtils;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
public class DanmukuEntity extends AbstractArrow {
    public static final int MAX_PIERCE = 1;
    public static final int STICK_TICKS = 1;
    private static final int MAX_FLIGHT_TICKS = 20 * 5;
    private final IntOpenHashSet hitPlayers = new IntOpenHashSet(4);
    private int killedPlayers = 0;
    private int stuckTick = -1;
    public DanmukuEntity(EntityType<? extends AbstractArrow> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.setBaseDamage(0);
        this.pickup = AbstractArrow.Pickup.DISALLOWED;
    }
    @Override protected float getWaterInertia() { return 1F; }
    protected double getDefaultGravity() { return 0; }
    @Override protected boolean tryPickup(Player player) { return false; }
    @Override protected SoundEvent getDefaultHitGroundSoundEvent() { return SoundEvents.FISH_SWIM; }
    @Override public void playerTouch(Player player) {
    }
    public DanmukuEntity(EntityType<? extends AbstractArrow> entityType, LivingEntity livingEntity, Level level,
            ItemStack itemStack) {
        super(entityType, livingEntity, level, itemStack, null);
        this.setNoGravity(true);
        this.setBaseDamage(0);
        this.pickup = AbstractArrow.Pickup.DISALLOWED;
    }
    @Override public boolean isPickable() { return false; }
    public boolean isStuck() { return this.inGround; }
    public int getStuckTick() { return this.stuckTick; }
    @Override protected boolean canHitEntity(Entity entity) {
        if (this.hitPlayers.contains(entity.getId())) { return false; }
        if (!(entity instanceof Player player)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        return super.canHitEntity(entity);
    }
    @Override protected void onHitEntity(EntityHitResult entityHitResult) {
        if (this.level().isClientSide) { return; }
        if (!(entityHitResult.getEntity() instanceof ServerPlayer target)) { return; }
        if (this.getOwner() != null && target.getUUID().equals(this.getOwner().getUUID())) { return; }
        if (!this.hitPlayers.add(target.getId())) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(target)) { return; }
        if (this.killedPlayers < MAX_PIERCE && this.getOwner() instanceof ServerPlayer owner) {
            this.killedPlayers++;
            Vec3 location = entityHitResult.getLocation();
            ServerLevel serverLevel = target.serverLevel();
            serverLevel.sendParticles(ParticleTypes.CRIT, location.x, location.y + 1.0f, location.z, 12, 0.3, 0.3, 0.3, 0.2);
            serverLevel.playSound(null, location.x, location.y, location.z,
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.9f);
            if (target.distanceToSqr(owner) >= 24 * 24) {
            } else { GameUtils.killPlayer(target, true, owner, this.deathReason()); }
        }
    }
    @Override protected void onHitBlock(BlockHitResult blockHitResult) {
        super.onHitBlock(blockHitResult);
        if (!this.level().isClientSide) {
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.WOOD_HIT, SoundSource.PLAYERS, 1.0f, 0.8f);
        }
    }
    @Override public void tick() {
        super.tick();
        if (this.inGround && this.stuckTick < 0) { this.stuckTick = this.tickCount; }
        if (this.inGround) {
            if (this.inGroundTime >= STICK_TICKS) { this.remove(RemovalReason.DISCARDED); }
        } else if (this.tickCount > MAX_FLIGHT_TICKS) { this.remove(RemovalReason.DISCARDED); }
    }
    private ResourceLocation deathReason() { return Noellesroles.id("danmuku"); }
    @Override protected ItemStack getDefaultPickupItem() { return Items.BEEF.getDefaultInstance(); }
}
