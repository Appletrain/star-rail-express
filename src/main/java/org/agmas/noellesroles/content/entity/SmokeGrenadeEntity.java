// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.contract.combat.ProjectileImpactEvents;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.init.ModItems;
import java.util.List;
public class SmokeGrenadeEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    private static final int SMOKE_DURATION_TICKS = 200;
    private static final double SMOKE_RADIUS = 4.0;
    private static final int BLINDNESS_DURATION = 70;
    private boolean directHit = false;
    private Player directHitTarget = null;
    public SmokeGrenadeEntity(EntityType<? extends NoHeavyWaterInfluencedThrowableItemProjectile> entityType, Level world) {
        super(entityType, world);
    }
    @Override protected Item getDefaultItem() { return ModItems.SMOKE_GRENADE; }
    @Override protected void onHitEntity(EntityHitResult entityHitResult) {
        super.onHitEntity(entityHitResult);
        if (entityHitResult.getEntity() instanceof Player player) {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                directHit = true;
                directHitTarget = player;
            }
        }
    }
    @Override protected void onHit(HitResult hitResult) {
        ProjectileImpactEvents.GRENADE_EXPLODE.invoker().explode(this, hitResult.getLocation());
        super.onHit(hitResult);
        if (this.level() instanceof ServerLevel world) {
            world.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 1.5f, 0.5f);
            if (directHit && directHitTarget != null && directHitTarget instanceof ServerPlayer serverTarget) {
                serverTarget.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
            }
            ServerSmokeAreaManager.createSmokeArea(world, this.position(), SMOKE_RADIUS, SMOKE_DURATION_TICKS);
            for (int i = 0; i < 150; i++) {
                double offsetX = (this.random.nextDouble() - 0.5) * SMOKE_RADIUS * 2;
                double offsetY = this.random.nextDouble() * 3;
                double offsetZ = (this.random.nextDouble() - 0.5) * SMOKE_RADIUS * 2;
                world.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        this.getX() + offsetX, this.getY() + offsetY, this.getZ() + offsetZ, 3, 0.1, 0.1, 0.1, 0.03);
                if (i % 3 == 0) {
                    world.sendParticles(ParticleTypes.LARGE_SMOKE,
                            this.getX() + offsetX, this.getY() + offsetY, this.getZ() + offsetZ, 2, 0.2, 0.2, 0.2, 0.05);
                }
                if (i % 5 == 0) {
                    world.sendParticles(ParticleTypes.SMOKE, this.getX() + offsetX, this.getY() + offsetY, this.getZ() + offsetZ,
                            1, 0.15, 0.15, 0.15, 0.04);
                }
            }
            applyBlindnessToPlayersInRadius(world);
            this.discard();
        }
    }
    private void applyBlindnessToPlayersInRadius(ServerLevel world) {
        AABB area = new AABB(this.getX() - SMOKE_RADIUS, this.getY() - 1, this.getZ() - SMOKE_RADIUS,
                this.getX() + SMOKE_RADIUS, this.getY() + 3, this.getZ() + SMOKE_RADIUS
        );
        List<ServerPlayer> players = world.getEntitiesOfClass(ServerPlayer.class, area,
                player -> GameUtils.isPlayerAliveAndSurvival(player) && player != this.getOwner()
        );
        for (ServerPlayer player : players) {
            SREPlayerMoodComponent moodComponent = SREPlayerMoodComponent.KEY.get(player);
            moodComponent.setMood(0.25f);
            moodComponent.sync();
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, BLINDNESS_DURATION, 0, false, false));
        }
    }
}
