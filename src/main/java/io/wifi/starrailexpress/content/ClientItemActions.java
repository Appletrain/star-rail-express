// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content;

import io.wifi.starrailexpress.content.block_entity.PlateTrayBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Installed only from the client entrypoint. No client types in common item or block entities. */
public interface ClientItemActions {
    final class Holder {
        private Holder() {}
        private static ClientItemActions actions = new ClientItemActions() {};
    }

    static void install(ClientItemActions actions) { Holder.actions = java.util.Objects.requireNonNull(actions); }
    static ClientItemActions get() { return Holder.actions; }

    default void openDrawingBoard(ItemStack stack) {}
    default void openNote() {}
    default void tickTray(Level level, BlockPos pos, PlateTrayBlockEntity tray) {}
}
