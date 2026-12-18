// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import io.wifi.starrailexpress.api.WorldInteractionRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.injection.At;
import java.util.List;
import io.wifi.starrailexpress.util.SRESpatialQuery;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Level.class)
public abstract class LevelSpatialMixin implements SRESpatialQuery.LevelAccess {
    @Shadow
    protected abstract LevelEntityGetter<Entity> getEntities();

    @Override
    public boolean sre$hasIntersectingPushable(Entity self, AABB box) {
        LevelEntityGetter<Entity> getter = this.getEntities();
        if (getter instanceof SRESpatialQuery.SectionStorageAccess access) {
            return access.sre$hasIntersectingPushable(self, box);
        }
        return true;
    }

    @ModifyReturnValue(method = "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", at = @At("RETURN"))
    private List<Entity> sre$applyQueryScope(List<Entity> original) {
        return WorldInteractionRules.filterPlayers(original);
    }
}
