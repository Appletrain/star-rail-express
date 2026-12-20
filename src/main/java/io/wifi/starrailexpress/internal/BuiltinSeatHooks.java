// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.internal;

import io.wifi.starrailexpress.contract.client.PlayerSeat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.player.AbstractClientPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

/** Content-owned projections for native widgets. Install on the client only. */
@Environment(EnvType.CLIENT)
public interface BuiltinSeatHooks {
    final class Holder {
        private Holder() {}
        private static BuiltinSeatHooks hooks = new BuiltinSeatHooks() {};
    }

    static BuiltinSeatHooks get() { return Holder.hooks; }
    static void install(BuiltinSeatHooks hooks) { Holder.hooks = Objects.requireNonNull(hooks); }

    default PlayerSeat.Kind kind(Object button) {
        return PlayerSeat.Kind.UNKNOWN;
    }

    default @Nullable PlayerSeat.View inspect(Button widget, @Nullable AbstractClientPlayer self,
                                             Predicate<UUID> resting) {
        return null;
    }
}
