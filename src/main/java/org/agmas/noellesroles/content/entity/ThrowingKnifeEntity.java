// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.contract.combat.ProjectileImpactEvents;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;
public class ThrowingKnifeEntity extends AbstractArrow {
    public static final float HIT_MARGIN = 0.08F;
    private ItemStack it = null;
    private UUID ownerUuid = null;
    public ThrowingKnifeEntity(EntityType<? extends AbstractArrow> entityType, Level level) {
        super(entityType, level);
        it = ModItems.THROWING_KNIFE.getDefaultInstance();
        this.setBaseDamage(0.0);
        this.setNoGravity(true);
        this.pickup = AbstractArrow.Pickup.DISALLOWED;
    }
    public ThrowingKnifeEntity(EntityType<? extends AbstractArrow> entityType, LivingEntity livingEntity, Level level,
            ItemStack itemStack) {
        super(entityType, livingEntity, level, itemStack, null);
        it = itemStack.copy();
        if (livingEntity != null) { this.ownerUuid = livingEntity.getUUID(); }
        this.setBaseDamage(0.0);
        this.setNoGravity(true);
        this.pickup = AbstractArrow.Pickup.DISALLOWED;
    }
    @Override protected boolean tryPickup(Player player) { return false; }
    @Override public void playerTouch(Player player) {
    }
    @Override public boolean isPickable() { return false; }
    @Override protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity)
                && entity instanceof Player target
                && GameUtils.isPlayerAliveAndSurvival(target)
                && !target.hasEffect(ModEffects.SAFE_TIME);
    }
    @Override @Nullable protected EntityHitResult findHitEntity(Vec3 startVec, Vec3 endVec) {
        return ProjectileUtil.getEntityHitResult(
                this.level(),
                this,
                startVec,
                endVec,
                this.getBoundingBox().expandTowards(this.getDeltaMovement()).inflate(1.0D),
                this::canHitEntity,
                HIT_MARGIN);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (Math.random() < 0.2) {
                level().addParticle(ParticleTypes.CRIT, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
            }
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(level());
        if (gameWorld == null || !gameWorld.isRunning() || this.tickCount > 20 * 8) {
            this.discard();
        }
    }
    @Override protected void onHitEntity(EntityHitResult entityHitResult) {
        if (level().isClientSide() || this.isRemoved()) { return; }
        Player owner = getOwner() instanceof Player p ? p : null;
        if (owner == null && ownerUuid != null && level() instanceof ServerLevel serverLevel) {
            owner = serverLevel.getServer().getPlayerList().getPlayer(ownerUuid);
        }
        if (entityHitResult.getEntity() instanceof ServerPlayer serverPlayer) {
            ServerLevel serverLevel = serverPlayer.serverLevel();
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverLevel);
            if (gameWorld == null || !gameWorld.isRunning()
                    || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                    || serverPlayer.hasEffect(ModEffects.SAFE_TIME)) {
                this.discard();
                return;
            }
            if (owner != null && (serverPlayer.getUUID().equals(owner.getUUID())
                    || owner.hasEffect(ModEffects.SAFE_TIME))) {
                this.discard();
                return;
            }
            Vec3 location = entityHitResult.getLocation();
            serverLevel.sendParticles(ParticleTypes.CRIT, location.x, location.y, location.z, 10, 0.3, 0.3,
                    0.3, 0.15);
            serverLevel.playSound(null, location.x, location.y, location.z, SoundEvents.CHAIN_HIT,
                    SoundSource.PLAYERS, 1.0f, 1.0f);
            ResourceLocation deathReason = Noellesroles.id("throwing_knife_hit");
            if (it != null && !it.isEmpty()) {
                deathReason = BuiltInRegistries.ITEM.getKey(it.getItem());
                if (deathReason == null) {
                    deathReason = Noellesroles.id("throwing_knife_hit");
                }
            }
            GameUtils.killPlayer(serverPlayer, true, owner instanceof ServerPlayer sp ? sp : null, deathReason);
            ProjectileImpactEvents.THROWING_KNIFE_HIT.invoker().hit(this, serverPlayer);
            this.discard();
        } else {
            this.discard();
        }
    }
    @Override protected ItemStack getDefaultPickupItem() { return Items.BEEF.getDefaultInstance(); }
    @Override public void addAdditionalSaveData(CompoundTag compoundTag) {
        super.addAdditionalSaveData(compoundTag);
        if (ownerUuid != null) { compoundTag.putUUID("OwnerUuid", ownerUuid); }
    }
    @Override public void readAdditionalSaveData(CompoundTag compoundTag) {
        super.readAdditionalSaveData(compoundTag);
        if (compoundTag.hasUUID("OwnerUuid")) { ownerUuid = compoundTag.getUUID("OwnerUuid"); }
    }
}
