// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import io.wifi.starrailexpress.util.SRESpatialQuery;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(EntitySectionStorage.class)
public class EntitySectionStorageSpatialMixin<T extends EntityAccess> implements SRESpatialQuery.SectionStorageAccess {
    @Shadow
    @Final
    private Long2ObjectMap<EntitySection<T>> sections;

    @Override
    public boolean sre$hasIntersectingPushable(Entity self, AABB box) {
        if (this.sections.isEmpty()) {
            return false;
        }
        int minX = SectionPos.posToSectionCoord(box.minX - 2.0D);
        int minY = SectionPos.posToSectionCoord(box.minY - 4.0D);
        int minZ = SectionPos.posToSectionCoord(box.minZ - 2.0D);
        int maxX = SectionPos.posToSectionCoord(box.maxX + 2.0D);
        int maxY = SectionPos.posToSectionCoord(box.maxY);
        int maxZ = SectionPos.posToSectionCoord(box.maxZ + 2.0D);

        long spanX = (long) maxX - minX + 1L;
        long spanY = (long) maxY - minY + 1L;
        long spanZ = (long) maxZ - minZ + 1L;
        if (spanX <= 0L || spanY <= 0L || spanZ <= 0L || spanX * spanY * spanZ > 64L) {
            return true;
        }

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    EntitySection<T> section = this.sections.get(SectionPos.asLong(x, y, z));
                    if (section != null && !section.isEmpty() && section.getStatus().isAccessible()) {
                        if (((SRESpatialQuery.SectionAccess) section).sre$hasIntersectingPushable(self, box)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }
}
