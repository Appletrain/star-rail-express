// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * Allocation-free spatial section pre-filtering bridges implemented on Level,
 * LevelEntityGetterAdapter, EntitySectionStorage, and EntitySection.
 */
public final class SRESpatialQuery {
    private SRESpatialQuery() {
    }

    public interface LevelAccess {
        boolean sre$hasIntersectingPushable(Entity self, AABB box);
    }

    public interface SectionStorageAccess {
        boolean sre$hasIntersectingPushable(Entity self, AABB box);
    }

    public interface SectionAccess {
        boolean sre$hasIntersectingPushable(Entity self, AABB box);
    }
}
