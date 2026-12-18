// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.contract.combat.ProjectileImpactEvents;
import io.wifi.starrailexpress.content.entity.no_water_influenced.NoHeavyWaterInfluencedThrowableItemProjectile;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModItems;
import java.util.List;
public class FlashGrenadeEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    private static final double FLASH_RADIUS = 8.0;
    private static final int EFFECT_DURATION = 80;
    public FlashGrenadeEntity(EntityType<? extends NoHeavyWaterInfluencedThrowableItemProjectile> entityType, Level world) {
        super(entityType, world);
    }
    @Override protected Item getDefaultItem() { return ModItems.FLASH_GRENADE; }
    @Override protected void onHit(net.minecraft.world.phys.HitResult hitResult) {
        ProjectileImpactEvents.GRENADE_EXPLODE.invoker().explode(this, hitResult.getLocation());
        super.onHit(hitResult);
        if (this.level() instanceof ServerLevel world) {
            world.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1.0f, 1.0f);
            applyFlashToPlayersWithLineOfSight(world);
            spawnFlashParticles(world);
            this.discard();
        }
    }
    private void applyFlashToPlayersWithLineOfSight(ServerLevel world) {
        AABB area = new AABB(this.getX() - FLASH_RADIUS, this.getY() - 2, this.getZ() - FLASH_RADIUS,
                this.getX() + FLASH_RADIUS, this.getY() + 4, this.getZ() + FLASH_RADIUS
        );
        List<ServerPlayer> players = world.getEntitiesOfClass(ServerPlayer.class, area,
                player -> GameUtils.isPlayerAliveAndSurvival(player)
        );
        Vec3 flashPos = this.position().add(0, 1.0, 0);
        for (ServerPlayer player : players) {
            if (canSeeFlash(player, flashPos, world)) {
                player.addEffect(new MobEffectInstance(MobEffects.RAID_OMEN, EFFECT_DURATION, 0, false, false, false
                ));
            }
        }
    }
    private boolean canSeeFlash(ServerPlayer player, Vec3 flashPos, ServerLevel world) {
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookDir = player.getViewVector(1.0f);
        double distance = eyePos.distanceTo(flashPos);
        if (distance > FLASH_RADIUS) { return false; }
        Vec3 toFlash = flashPos.subtract(eyePos).normalize();
        double dot = lookDir.dot(toFlash);
        if (dot < Math.cos(Math.toRadians(30.0))) { return false; }
        net.minecraft.world.level.ClipContext context = new net.minecraft.world.level.ClipContext(eyePos, flashPos,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player);
        net.minecraft.world.phys.BlockHitResult hit = world.clip(context);
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.getLocation().distanceTo(flashPos) < 1.0;
    }
    private void spawnFlashParticles(ServerLevel world) {
        for (int i = 0; i < 100; i++) {
            double offsetX = (this.random.nextDouble() - 0.5) * FLASH_RADIUS * 2;
            double offsetY = this.random.nextDouble() * 3;
            double offsetZ = (this.random.nextDouble() - 0.5) * FLASH_RADIUS * 2;
            world.sendParticles(ParticleTypes.END_ROD, this.getX() + offsetX, this.getY() + offsetY, this.getZ() + offsetZ,
                    1, 0.1, 0.1, 0.1, 0.03);
        }
        for (int i = 0; i < 50; i++) {
            double offsetX = (this.random.nextDouble() - 0.5) * FLASH_RADIUS * 1.5;
            double offsetY = this.random.nextDouble() * 2;
            double offsetZ = (this.random.nextDouble() - 0.5) * FLASH_RADIUS * 1.5;
            world.sendParticles(ParticleTypes.WHITE_SMOKE, this.getX() + offsetX, this.getY() + offsetY, this.getZ() + offsetZ,
                    1, 0.05, 0.05, 0.05, 0.02);
        }
    }
}
