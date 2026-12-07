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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.init.ModItems;
import java.util.List;
public class ChlorineBombEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    private static final double CHLORINE_RADIUS = 3.0;
    public ChlorineBombEntity(EntityType<? extends NoHeavyWaterInfluencedThrowableItemProjectile> entityType, Level world) {
        super(entityType, world);
    }
    @Override protected Item getDefaultItem() { return ModItems.CHLORINE_BOMB; }
    @Override protected void onHit(net.minecraft.world.phys.HitResult hitResult) {
        super.onHit(hitResult);
        if (this.level() instanceof ServerLevel world) {
            world.playSound(null, this.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0f, 1.0f);
            applyPoisonToPlayersInRadius(world);
            spawnChlorineParticles(world);
            this.discard();
        }
    }
    private void applyPoisonToPlayersInRadius(ServerLevel world) {
        AABB area = new AABB(this.getX() - CHLORINE_RADIUS, this.getY() - 1, this.getZ() - CHLORINE_RADIUS,
                this.getX() + CHLORINE_RADIUS, this.getY() + 3, this.getZ() + CHLORINE_RADIUS
        );
        List<ServerPlayer> players = world.getEntitiesOfClass(ServerPlayer.class, area,
                player -> GameUtils.isPlayerAliveAndSurvival(player)
        );
        for (ServerPlayer player : players) {
            SREPlayerPoisonComponent poisonComponent = SREPlayerPoisonComponent.KEY.get(player);
            Player thrower = this.getOwner() instanceof Player ? (Player) this.getOwner() : null;
            if (thrower != null) {
                poisonComponent.setPoisonTicks(300, thrower.getUUID());
            } else { poisonComponent.setPoisonTicks(300, null); }
            poisonComponent.sync();
        }
    }
    private void spawnChlorineParticles(ServerLevel world) {
        for (int i = 0; i < 80; i++) {
            double offsetX = (this.random.nextDouble() - 0.5) * CHLORINE_RADIUS * 2;
            double offsetY = this.random.nextDouble() * 3;
            double offsetZ = (this.random.nextDouble() - 0.5) * CHLORINE_RADIUS * 2;
            world.sendParticles(ParticleTypes.SNEEZE, this.getX() + offsetX, this.getY() + offsetY, this.getZ() + offsetZ,
                    1, 0.1, 0.1, 0.1, 0.03);
        }
    }
}
