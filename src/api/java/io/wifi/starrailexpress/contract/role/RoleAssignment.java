// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract.role;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import java.util.function.Consumer;

/**
 * One server-thread role write. The world owns the old value and the assignment generation.
 * Call rollback before commit, or commit then publish once, in the same server task.
 */
public interface RoleAssignment {
    @Nullable ResourceLocation previousRole();

    /** Throws if the player, round or assignment has been superseded. No observers run here. */
    void commit();

    /** Restores the old mapping and refreshes filtered views. Stale and closed handles return false. */
    boolean rollback();

    /** The adapter wraps just the native removal callback to avoid a duplicate managed onLost. */
    void publish(boolean record, boolean addStats, Consumer<Runnable> removalScope);
}
