// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface AllowGameEnd {
    Event<AllowGameEnd> EVENT = createArrayBacked(AllowGameEnd.class, listeners -> (serverWorld, winStatus, isLooseEndsMode) -> {
                boolean blockedByNone = false;
                for (AllowGameEnd listener : listeners) {
                    var a = listener.allowGameEnd(serverWorld, winStatus, isLooseEndsMode);
                    if (a == null || a.equals(WinStatus.NOT_MODIFY)) { continue; }
                    if (a.equals(WinStatus.NONE)) {
                        blockedByNone = true;
                        continue;
                    }
                    return a;
                }
                return blockedByNone ? WinStatus.NONE : WinStatus.NOT_MODIFY;
            });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    WinStatus allowGameEnd(ServerLevel serverWorld, GameUtils.WinStatus winStatus, boolean isLooseEndsMode);
}
