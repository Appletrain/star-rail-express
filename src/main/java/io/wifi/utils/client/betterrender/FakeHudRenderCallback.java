// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.utils.client.betterrender;
import net.minecraft.client.DeltaTracker;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
public class FakeHudRenderCallback {
    public static final FakeHudRenderEvent EVENT = new FakeHudRenderEvent();
    public static class FakeHudRenderEvent {
        private final List<BiConsumer<FakeGuiGraphics, DeltaTracker>> callbacks = new ArrayList<>();
        public void register(BiConsumer<FakeGuiGraphics, DeltaTracker> callback) { callbacks.add(callback); }
        public boolean unregister(BiConsumer<FakeGuiGraphics, DeltaTracker> callback) { return callbacks.remove(callback); }
        public List<BiConsumer<FakeGuiGraphics, DeltaTracker>> getCallbacks() { return callbacks; }
        public void invoke(FakeGuiGraphics guiGraphics, DeltaTracker deltaTracker) {
            for (BiConsumer<FakeGuiGraphics, DeltaTracker> callback : callbacks) {
                try {
                    callback.accept(guiGraphics, deltaTracker);
                } catch (Exception e) {
                    io.wifi.starrailexpress.SRE.LOGGER.error("[FakeHudRenderCallback] Error in render callback", e);
                }
            }
        }
        public boolean hasCallbacks() { return !callbacks.isEmpty(); }
    }
}
