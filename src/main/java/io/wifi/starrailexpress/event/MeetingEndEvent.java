// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
public interface MeetingEndEvent {
    Event<MeetingEndEvent> EVENT = EventFactory.createArrayBacked(MeetingEndEvent.class, listeners -> (serverLevel) -> {
                for (MeetingEndEvent listener : listeners) { listener.onMeetingEnd(serverLevel); }
            });
    void onMeetingEnd(ServerLevel serverLevel);
}
