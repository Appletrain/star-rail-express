package io.wifi.starrailexpress.contract.record;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;

/** Resolve a common id before persisting the match and its replay. */
@FunctionalInterface
public interface MatchRecordStorageSpi {
    String resolveMatchId(ServerLevel world, String fallback);

    Event<MatchRecordStorageSpi> BEFORE_STORE = EventFactory.createArrayBacked(MatchRecordStorageSpi.class,
            listeners -> (world, id) -> {
                for (var listener : listeners) id = listener.resolveMatchId(world, id);
                return id;
            });
}
