// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.contract.combat.ProjectileImpactEvents;
import io.wifi.starrailexpress.content.entity.no_water_influenced.NoHeavyWaterInfluencedThrowableItemProjectile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.game.wallbreak.WallBreakManager;
import org.agmas.noellesroles.init.ModItems;
public class WallBreakGrenadeEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    public static final int BREAK_RADIUS = 2;
    public WallBreakGrenadeEntity(EntityType<? extends NoHeavyWaterInfluencedThrowableItemProjectile> entityType, Level world) {
        super(entityType, world);
    }
    @Override protected Item getDefaultItem() { return ModItems.WALL_BREAK_GRENADE; }
    @Override protected void onHit(HitResult hitResult) {
        ProjectileImpactEvents.GRENADE_EXPLODE.invoker().explode(this, hitResult.getLocation());
        super.onHit(hitResult);
        if (this.level() instanceof ServerLevel world) {
            BlockPos center = hitResult instanceof BlockHitResult blockHit
                    ? blockHit.getBlockPos()
                    : this.blockPosition();
            ServerPlayer thrower = this.getOwner() instanceof ServerPlayer serverPlayer ? serverPlayer : null;
            WallBreakManager.breakWalls(world, center, BREAK_RADIUS, thrower);
            this.discard();
        }
    }
}
