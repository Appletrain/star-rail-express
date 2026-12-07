// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
public interface MeetingVoteOutEvent {
    Event<MeetingVoteOutEvent> EVENT = EventFactory.createArrayBacked(MeetingVoteOutEvent.class, listeners -> (level, player) -> {
                for (MeetingVoteOutEvent listener : listeners) { if (!listener.onVoteOut(level, player)) return false; }
                return true;
            });
    boolean onVoteOut(ServerLevel level, ServerPlayer player);
}
