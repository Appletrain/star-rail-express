// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
@Environment(EnvType.CLIENT)
public interface OnOpenInventory {
    Event<OnOpenInventory> EVENT = createArrayBacked(OnOpenInventory.class, listeners -> (sl, screen) -> {
                for (OnOpenInventory listener : listeners) {
                    if (listener.needOpenLimittedInventory(sl, screen)) { return true; }
                }
                return false;
            });
    boolean needOpenLimittedInventory(LocalPlayer localPlayer, Screen screen);
}
