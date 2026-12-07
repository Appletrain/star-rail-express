// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AllowGameEnd {
    Event<AllowGameEnd> EVENT = createArrayBacked(AllowGameEnd.class, listeners -> (serverWorld, winStatus, isLooseEndsMode) -> {
                for (AllowGameEnd listener : listeners) {
                    var a = listener.allowGameEnd(serverWorld, winStatus, isLooseEndsMode);
                    if (a != null)
                        if (!a.equals(WinStatus.NOT_MODIFY)) { return a; }
                }
                return WinStatus.NOT_MODIFY;
            });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    WinStatus allowGameEnd(ServerLevel serverWorld, GameUtils.WinStatus winStatus, boolean isLooseEndsMode);
}
