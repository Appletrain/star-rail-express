// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;

import net.fabricmc.fabric.api.event.Event;

import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;

public interface OnShopRegister {
    Event<OnShopRegister> EVENT = createArrayBacked(OnShopRegister.class, listeners -> () -> {
        for (OnShopRegister listener : listeners) {
            listener.onShopRegister();
        }
    });

    void onShopRegister();
}
