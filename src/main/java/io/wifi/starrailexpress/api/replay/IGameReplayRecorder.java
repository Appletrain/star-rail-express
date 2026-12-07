// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.replay;
import io.wifi.starrailexpress.api.replay.ReplayEventTypes.EventDetails;
import io.wifi.starrailexpress.api.replay.ReplayEventTypes.EventType;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;
public interface IGameReplayRecorder {
    void recordEvent(EventType eventType, EventDetails details);
    default void recordEvent(EventType eventType, EventDetails details, boolean hidden) { recordEvent(eventType, details); }
    void recordCustomEvent(ResourceLocation customEventTypeId, UUID playerUuid, String message);
    default void recordCustomEvent(ResourceLocation customEventTypeId, UUID playerUuid, String message, boolean hidden) {
        recordCustomEvent(customEventTypeId, playerUuid, message);
    }
}
