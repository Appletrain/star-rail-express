// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.contract.client.PlayerSeat;
import io.wifi.starrailexpress.internal.BuiltinSeatHooks;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.player.AbstractClientPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Predicate;

/** Project native target widgets into the visible client's seat data without handling input. */
@Environment(EnvType.CLIENT)
public final class RoleSeats {
    private RoleSeats() {}

    public static PlayerSeat.Kind kind(Object btn) {
        return BuiltinSeatHooks.get().kind(btn);
    }

    public static @Nullable PlayerSeat.View inspect(Button widget, @Nullable AbstractClientPlayer self,
                                                    Predicate<UUID> resting) {
        return BuiltinSeatHooks.get().inspect(widget, self, resting);
    }
}
