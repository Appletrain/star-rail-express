// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.util;

import com.google.common.base.Predicates;
import io.wifi.starrailexpress.rules.CollisionRules;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

@Mixin(EntitySelector.class)
public class EntitySelectorMixin {
    @Inject(method = "pushableBy", at = @At("TAIL"), cancellable = true)
    private static void pushableBy(Entity entity, CallbackInfoReturnable<Predicate<Entity>> cir) {
        if (!CollisionRules.hasCantPushableByRules()) {
            return;
        }
        Predicate<Entity> originalPredicate = cir.getReturnValue();
        if (originalPredicate == (Predicate<?>) Predicates.alwaysFalse()) {
            return;
        }
        // Evaluate self once up-front; if blocked, return Guava's singleton alwaysFalse()
        // so Lithium's unpushable_cramming short-circuits with zero section scans.
        if (CollisionRuntimeCache.isCantPushableBy(entity)) {
            cir.setReturnValue(Predicates.alwaysFalse());
            return;
        }
        cir.setReturnValue(CollisionRuntimeCache.combinePushablePredicate(
                originalPredicate,
                CollisionRuntimeCache.CANDIDATE_PUSH_FILTER));
    }
}

