// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.SectionPos;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Active only when Lithium is absent: replaces LongAVLTreeSet.subSet + iterator allocation
 * with direct O(1) bounded 3D hash-table section probes for local collision/push AABBs.
 */
@Mixin(EntitySectionStorage.class)
public class EntitySectionStorageFastMixin<T extends EntityAccess> {
    @Shadow
    @Final
    private Long2ObjectMap<EntitySection<T>> sections;

    @Inject(method = "forEachAccessibleNonEmptySection", at = @At("HEAD"), cancellable = true)
    private void sre$fastBoundedSections(AABB box, AbortableIterationConsumer<EntitySection<T>> consumer, CallbackInfo ci) {
        if (this.sections.isEmpty()) {
            ci.cancel();
            return;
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
            return;
        }

        ci.cancel();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    EntitySection<T> section = this.sections.get(SectionPos.asLong(x, y, z));
                    if (section != null && !section.isEmpty() && section.getStatus().isAccessible()) {
                        if (consumer.accept(section).shouldAbort()) {
                            return;
                        }
                    }
                }
            }
        }
    }
}
