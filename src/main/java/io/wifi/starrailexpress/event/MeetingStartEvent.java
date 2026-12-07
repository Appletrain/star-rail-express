// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
public interface MeetingStartEvent {
    Event<MeetingStartEvent> EVENT = EventFactory.createArrayBacked(MeetingStartEvent.class,
            listeners -> (serverLevel, reporter) -> {
                for (MeetingStartEvent listener : listeners) { listener.onMeetingStart(serverLevel, reporter); }
            });
    void onMeetingStart(ServerLevel serverLevel, ServerPlayer reporter);
}
