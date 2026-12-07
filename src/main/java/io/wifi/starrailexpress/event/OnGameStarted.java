// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnGameStarted {
    Event<OnGameStarted> EVENT = createArrayBacked(OnGameStarted.class, listeners -> (sl) -> {
                for (OnGameStarted listener : listeners) { listener.onGameStarted(sl); }
            });
    void onGameStarted(ServerLevel serverLevel);
}
