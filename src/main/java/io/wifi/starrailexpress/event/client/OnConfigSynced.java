// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event.client;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface OnConfigSynced {
    Event<OnConfigSynced> EVENT = createArrayBacked(OnConfigSynced.class, listeners -> (configId, client) -> {
        for (OnConfigSynced listener : listeners) { listener.onConfigSynced(configId, client); }
        return;
    });
    void onConfigSynced(String configId, Minecraft client);
}
