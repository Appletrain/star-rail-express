package io.wifi.starrailexpress.contract.record;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

/** Resolve a common id before persisting the match and its replay. */
@FunctionalInterface
public interface MatchRecordStorageSpi {
    String resolveMatchId(ServerLevel world, String fallback);

    Event<MatchRecordStorageSpi> BEFORE_STORE = EventFactory.createArrayBacked(MatchRecordStorageSpi.class,
            MatchRecordStorageSpi::chain);

    /** Decorates a fresh round/match id before recording starts or a fallback record id is created. */
    Event<MatchRecordStorageSpi> ALLOCATE_ID = EventFactory.createArrayBacked(MatchRecordStorageSpi.class,
            MatchRecordStorageSpi::chain);

    static UUID allocateMatchId(ServerLevel world) {
        UUID raw = UUID.randomUUID();
        String id = ALLOCATE_ID.invoker().resolveMatchId(world, raw.toString());
        if (id != null) {
            try { return UUID.fromString(id.trim()); }
            catch (IllegalArgumentException ignored) {}
        }
        return raw;
    }

    private static MatchRecordStorageSpi chain(MatchRecordStorageSpi[] listeners) {
        return (world, id) -> {
            for (var listener : listeners) id = listener.resolveMatchId(world, id);
            return id;
        };
    }
}
