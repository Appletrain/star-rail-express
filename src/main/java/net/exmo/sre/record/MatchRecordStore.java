// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
public final class MatchRecordStore {
    private MatchRecordStore() {}
    public record MatchPage(int total, int offset, List<MatchRecord.Summary> items) {}
    public static boolean isAvailable() { return false; }
    public static CompletableFuture<Boolean> saveAsync(MatchRecord record) { return CompletableFuture.completedFuture(false); }
    public static CompletableFuture<MatchPage> listWindowAsync(int offset, int limit) {
        return CompletableFuture.completedFuture(new MatchPage(0, Math.max(0, offset), new ArrayList<>()));
    }
    public static CompletableFuture<Optional<MatchRecord>> loadAsync(String matchId) {
        return CompletableFuture.completedFuture(Optional.empty());
    }
}
