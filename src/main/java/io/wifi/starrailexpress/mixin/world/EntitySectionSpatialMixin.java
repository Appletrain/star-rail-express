// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.SRESpatialQuery;
import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

@Mixin(EntitySection.class)
public class EntitySectionSpatialMixin<T extends EntityAccess> implements SRESpatialQuery.SectionAccess {
    @Shadow
    @Final
    private ClassInstanceMultiMap<T> storage;

    @Override
    public boolean sre$hasIntersectingPushable(Entity self, AABB box) {
        List<T> all = this.storage.getAllInstances();
        int size = all.size();
        if (size == 0) {
            return false;
        }
        for (int i = 0; i < size; i++) {
            T raw = all.get(i);
            if (raw == self || !(raw instanceof Entity candidate)) {
                continue;
            }
            if (candidate.isSpectator() || !candidate.isPushable()) {
                continue;
            }
            AABB cb = candidate.getBoundingBox();
            if (cb.minX < box.maxX && cb.maxX > box.minX
                    && cb.minZ < box.maxZ && cb.maxZ > box.minZ
                    && cb.minY < box.maxY && cb.maxY > box.minY) {
                if (!CollisionRuntimeCache.isCantPushableBy(candidate)) {
                    return true;
                }
            }
        }
        return false;
    }
}
