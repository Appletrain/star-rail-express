// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.contract.combat.ProjectileImpactEvents;
import io.wifi.starrailexpress.content.entity.no_water_influenced.NoHeavyWaterInfluencedThrowableItemProjectile;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModItems;
public class DecoyGrenadeEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    private static final int SHOOT_COUNT = 5;
    private static final int MIN_DELAY = 8;
    private static final int MAX_DELAY = 24;
    private int shootTimer = 0;
    private int shotsFired = 0;
    private int nextShootDelay = 0;
    public DecoyGrenadeEntity(EntityType<? extends NoHeavyWaterInfluencedThrowableItemProjectile> entityType, Level world) {
        super(entityType, world);
    }
    @Override protected Item getDefaultItem() { return ModItems.DECOY_GRENADE; }
    @Override protected void onHit(net.minecraft.world.phys.HitResult hitResult) {
        ProjectileImpactEvents.GRENADE_EXPLODE.invoker().explode(this, hitResult.getLocation());
        super.onHit(hitResult);
        if (!this.level().isClientSide) {
            nextShootDelay = MIN_DELAY + this.random.nextInt(MAX_DELAY - MIN_DELAY);
            shootTimer = nextShootDelay;
            shotsFired = 0;
        }
    }
    @Override public void tick() {
        super.tick();
        if (!this.level().isClientSide && shotsFired < SHOOT_COUNT) {
            shootTimer--;
            if (shootTimer <= 0) {
                this.level().playSound(null, this.blockPosition(), TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS,
                        1.0f, 1.0f);
                shotsFired++;
                if (shotsFired < SHOOT_COUNT) {
                    nextShootDelay = MIN_DELAY + this.random.nextInt(MAX_DELAY - MIN_DELAY);
                    shootTimer = nextShootDelay;
                } else { this.discard(); }
            }
        } else if (shotsFired >= SHOOT_COUNT && !this.level().isClientSide) { this.discard(); }
    }
}
