// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.content.entity.no_water_influenced.NoHeavyWaterInfluencedThrowableItemProjectile;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
import java.util.List;
public class PurifyBombEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    private static final double PURIFY_RADIUS = 3.0;
    public PurifyBombEntity(EntityType<? extends NoHeavyWaterInfluencedThrowableItemProjectile> entityType, Level world) {
        super(entityType, world);
    }
    @Override protected Item getDefaultItem() { return ModItems.PURIFY_BOMB; }
    @Override protected void onHit(net.minecraft.world.phys.HitResult hitResult) {
        super.onHit(hitResult);
        if (this.level() instanceof ServerLevel world) {
            world.playSound(null, this.blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.PLAYERS, 1.0f, 1.0f);
            purifyPlayersInRadius(world);
            spawnBubbleParticles(world);
            this.discard();
        }
    }
    private void purifyPlayersInRadius(ServerLevel world) {
        AABB area = new AABB(this.getX() - PURIFY_RADIUS, this.getY() - 1, this.getZ() - PURIFY_RADIUS,
                this.getX() + PURIFY_RADIUS, this.getY() + 3, this.getZ() + PURIFY_RADIUS
        );
        List<ServerPlayer> players = world.getEntitiesOfClass(ServerPlayer.class, area,
                player -> GameUtils.isPlayerAliveAndSurvival(player)
        );
        for (ServerPlayer player : players) {
            SREPlayerPoisonComponent poisonComponent = SREPlayerPoisonComponent.KEY.get(player);
            if (poisonComponent.poisonTicks > 0) {
                poisonComponent.setPoisonTicks(0, null);
                poisonComponent.sync();
            }
            InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.get(player);
            if (infectedComponent.infectedTicks > 0) { infectedComponent.cure(); }
        }
    }
    private void spawnBubbleParticles(ServerLevel world) {
        for (int i = 0; i < 80; i++) {
            double offsetX = (this.random.nextDouble() - 0.5) * PURIFY_RADIUS * 2;
            double offsetY = this.random.nextDouble() * 3;
            double offsetZ = (this.random.nextDouble() - 0.5) * PURIFY_RADIUS * 2;
            world.sendParticles(ParticleTypes.DRIPPING_WATER, this.getX() + offsetX, this.getY() + offsetY, this.getZ() + offsetZ,
                    1, 0.1, 0.1, 0.1, 0.03);
        }
        for (int i = 0; i < 30; i++) {
            double offsetX = (this.random.nextDouble() - 0.5) * PURIFY_RADIUS;
            double offsetZ = (this.random.nextDouble() - 0.5) * PURIFY_RADIUS;
            world.sendParticles(ParticleTypes.DRIPPING_WATER, this.getX() + offsetX, this.getY(), this.getZ() + offsetZ,
                    1, 0, 0.1, 0, 0.05);
        }
    }
}
