// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record;

import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.ReplayEvent;
import io.wifi.starrailexpress.contract.record.MatchRecordStorageSpi;
import net.exmo.sre.record.network.RecordReplayS2CPayload;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
public final class MatchRecordStore {
    private MatchRecordStore() {}
    public record MatchPage(int total, int offset, List<MatchRecord.Summary> items) {}
    // This binding keeps legacy replay DTOs out of the standalone contract jar.
    public interface Provider extends MatchRecordStorageSpi {
        @Override default String resolveMatchId(ServerLevel level, String fallback) { return fallback; }
        default boolean available() { return false; }
        default CompletableFuture<Boolean> save(MatchRecord record) { return CompletableFuture.completedFuture(false); }
        default CompletableFuture<MatchPage> list(int offset, int limit) {
            return CompletableFuture.completedFuture(new MatchPage(0, Math.max(0, offset), new ArrayList<>()));
        }
        default CompletableFuture<Optional<MatchRecord>> load(String matchId) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        default boolean send(ServerPlayer player, RecordReplayS2CPayload replay) { return false; }
        default void reset() {}
        default void beforeBuild(ServerLevel level) {}
        default void enrich(GameReplayData data, MatchRecord record, RegistryAccess access) {}
        default Component timeline(GameReplayManager manager, GameReplayData.ReplayEvent data,
                                   ReplayEvent event, Component text) { return text; }
    }

    private static final Provider DEFAULT = new Provider() {};
    private static volatile Provider provider = DEFAULT;
    public static synchronized void install(Provider backend) {
        if (provider != DEFAULT) throw new IllegalStateException("Match record provider already installed");
        provider = java.util.Objects.requireNonNull(backend);
        MatchRecordStorageSpi.BEFORE_STORE.register(backend);
    }
    public static Provider provider() { return provider; }
    public static boolean isAvailable() { return provider.available(); }
    public static CompletableFuture<Boolean> saveAsync(MatchRecord record) { return provider.save(record); }
    public static CompletableFuture<MatchPage> listWindowAsync(int offset, int limit) { return provider.list(offset, limit); }
    public static CompletableFuture<Optional<MatchRecord>> loadAsync(String matchId) { return provider.load(matchId); }
}
