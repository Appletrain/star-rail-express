// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.List;
import java.util.RandomAccess;

/**
 * Active only when Lithium is absent: eliminates ClassInstanceMultiMap.iterator() allocations
 * on per-tick entity AABB queries by using indexed RandomAccess loops with XZ-first bounds checks.
 */
@Mixin(EntitySection.class)
public class EntitySectionFastMixin<T extends EntityAccess> {
    @Shadow
    @Final
    private ClassInstanceMultiMap<T> storage;

    @Inject(
            method = "getEntities(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)Lnet/minecraft/util/AbortableIterationConsumer$Continuation;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sre$fastGetEntities(
            AABB box,
            AbortableIterationConsumer<T> consumer,
            CallbackInfoReturnable<AbortableIterationConsumer.Continuation> cir
    ) {
        List<T> all = this.storage.getAllInstances();
        for (int i = 0, n = all.size(); i < n; i++) {
            T entity = all.get(i);
            AABB eb = entity.getBoundingBox();
            if (eb.minX < box.maxX && eb.maxX > box.minX
                    && eb.minZ < box.maxZ && eb.maxZ > box.minZ
                    && eb.minY < box.maxY && eb.maxY > box.minY) {
                if (consumer.accept(entity).shouldAbort()) {
                    cir.setReturnValue(AbortableIterationConsumer.Continuation.ABORT);
                    return;
                }
            }
        }
        cir.setReturnValue(AbortableIterationConsumer.Continuation.CONTINUE);
    }

    @SuppressWarnings("unchecked")
    @Inject(
            method = "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)Lnet/minecraft/util/AbortableIterationConsumer$Continuation;",
            at = @At("HEAD"),
            cancellable = true
    )
    private <U extends T> void sre$fastGetTypedEntities(
            EntityTypeTest<T, U> typeTest,
            AABB box,
            AbortableIterationConsumer<? super U> consumer,
            CallbackInfoReturnable<AbortableIterationConsumer.Continuation> cir
    ) {
        Collection<? extends T> found = this.storage.find(typeTest.getBaseClass());
        if (found.isEmpty()) {
            cir.setReturnValue(AbortableIterationConsumer.Continuation.CONTINUE);
            return;
        }
        if (found instanceof List<?> rawList && found instanceof RandomAccess) {
            List<? extends T> list = (List<? extends T>) rawList;
            for (int i = 0, n = list.size(); i < n; i++) {
                U cast = typeTest.tryCast(list.get(i));
                if (cast != null) {
                    AABB eb = cast.getBoundingBox();
                    if (eb.minX < box.maxX && eb.maxX > box.minX
                            && eb.minZ < box.maxZ && eb.maxZ > box.minZ
                            && eb.minY < box.maxY && eb.maxY > box.minY) {
                        if (consumer.accept(cast).shouldAbort()) {
                            cir.setReturnValue(AbortableIterationConsumer.Continuation.ABORT);
                            return;
                        }
                    }
                }
            }
            cir.setReturnValue(AbortableIterationConsumer.Continuation.CONTINUE);
        }
    }
}
