// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import io.wifi.starrailexpress.util.SRESpatialQuery;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.LevelEntityGetterAdapter;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LevelEntityGetterAdapter.class)
public class LevelEntityGetterAdapterMixin<T extends EntityAccess> implements SRESpatialQuery.SectionStorageAccess {
    @Shadow
    @Final
    private EntitySectionStorage<T> sectionStorage;

    @Override
    public boolean sre$hasIntersectingPushable(Entity self, AABB box) {
        if (this.sectionStorage instanceof SRESpatialQuery.SectionStorageAccess access) {
            return access.sre$hasIntersectingPushable(self, box);
        }
        return true;
    }
}
