// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
public interface RenderClientLightLevel {
    Event<RenderClientLightLevel> EVENT = createArrayBacked(RenderClientLightLevel.class, listeners -> (instance, other, t) -> {
                for (RenderClientLightLevel listener : listeners) {
                    float result = listener.renderClientLightLevel(instance, other, t);
                    if (result >= 0)
                        return result;
                }
                return -1;
            });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    float renderClientLightLevel(Vector3f instance, Vector3fc other, float t);
}
