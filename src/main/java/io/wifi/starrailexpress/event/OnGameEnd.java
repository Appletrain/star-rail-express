// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnGameEnd {
    Event<OnGameEnd> EVENT = createArrayBacked(OnGameEnd.class, listeners -> (serverLevel, gameWorldComponent) -> {
                for (OnGameEnd listener : listeners) { listener.onGameEnd(serverLevel, gameWorldComponent); }
            });
    void onGameEnd(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent);
}
