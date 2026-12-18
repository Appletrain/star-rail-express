// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.internal;

import io.wifi.starrailexpress.content.block_entity.PlateTrayBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Installed at client startup. Common components never resolve Minecraft client classes. */
public interface BuiltinRoleClientHooks {
    final class Holder {
        private Holder() {}
        private static BuiltinRoleClientHooks hooks = new BuiltinRoleClientHooks() {};
    }

    static BuiltinRoleClientHooks get() { return Holder.hooks; }
    static void install(BuiltinRoleClientHooks hooks) { Holder.hooks = java.util.Objects.requireNonNull(hooks); }

    default int displayTime(int time) { return time; }
    default boolean showTrayParticles(Level level, BlockPos pos, PlateTrayBlockEntity tray) { return false; }
}
