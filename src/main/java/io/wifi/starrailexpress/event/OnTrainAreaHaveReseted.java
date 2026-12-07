// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnTrainAreaHaveReseted {
    Event<OnTrainAreaHaveReseted> EVENT = createArrayBacked(OnTrainAreaHaveReseted.class, listeners -> (sl) -> {
                for (OnTrainAreaHaveReseted listener : listeners) { listener.onWorldHaveInited(sl); }
            });
    void onWorldHaveInited(ServerLevel serverWorld);
}
