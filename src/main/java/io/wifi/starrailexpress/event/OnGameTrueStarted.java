// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnGameTrueStarted {
    Event<OnGameTrueStarted> EVENT = createArrayBacked(OnGameTrueStarted.class, listeners -> (sl) -> {
                for (OnGameTrueStarted listener : listeners) { listener.onGameTrueStarted(sl); }
            });
    void onGameTrueStarted(ServerLevel serverLevel);
}
