// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnGameInitialized {
    Event<OnGameInitialized> EVENT = createArrayBacked(OnGameInitialized.class, listeners -> (sl) -> {
                for (OnGameInitialized listener : listeners) { listener.onGameInitialized(sl); }
            });
    void onGameInitialized(ServerLevel serverLevel);
}
