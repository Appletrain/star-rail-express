// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.contract.role.RolePackDefaults;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Read-only queries over one published catalog or the candidate being compiled on this thread.
 * Acquire a new view for each operation. No host writes or provider lifecycle methods are exposed.
 */
public interface RolePackView {
    static RolePackView current() { return RolePacks.publication(); }
    long revision();
    boolean loaded();
    boolean available(ResourceLocation id);
    boolean visible(ResourceLocation id);
    Map<ResourceLocation, ResourceLocation> aliases();

    /** Only the exact native object owned by the pack inherits its defaults. */
    @Nullable RolePackDefaults defaults(SRERole role);
}
