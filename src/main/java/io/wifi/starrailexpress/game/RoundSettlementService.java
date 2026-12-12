package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.stats.PlayerStats;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class RoundSettlementService {
    private final SREGameRoundEndComponent roundEnd;
    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    private boolean deciding;
    private boolean committed;

    RoundSettlementService(SREGameRoundEndComponent roundEnd) {
        this.roundEnd = roundEnd;
    }

    boolean beginDecisions(SREGameRoundEndComponent component) {
        if (roundEnd != component || deciding || committed) return false;
        deciding = true;
        return true;
    }

    Entry decide(ServerPlayer player, SRERole role, PlayerStats stats, PlayerStats category, boolean won) {
        UUID id = player.getUUID();
        var entry = new Entry(player, role, stats, category);
        if (entries.putIfAbsent(id, entry) != null) return null;
        if (roundEnd.players.stream().noneMatch(row -> id.equals(row.player().getId()))) {
            roundEnd.players.add(roundEnd.new RoundEndData(player.getGameProfile(),
                    !GameUtils.isPlayerAliveAndSurvival(player), false));
        }
        roundEnd.setPlayerWin(id, won);
        if (won && !roundEnd.CustomWinnerPlayers.contains(id)) roundEnd.CustomWinnerPlayers.add(id);
        return entry;
    }

    Map<UUID, Boolean> commit(boolean pendingSelection, Set<UUID> participants) {
        if (committed) throw new IllegalStateException("Round already settled");
        committed = true;
        if (pendingSelection || roundEnd.getWinStatus() == WinStatus.NONE) return Map.of();
        var results = new LinkedHashMap<UUID, Boolean>();
        var winners = new LinkedHashSet<UUID>();
        for (var row : roundEnd.players) {
            UUID id = row.player().getId();
            if (row.hasWin() || entries.containsKey(id) || !deciding && participants.contains(id)) {
                results.put(id, row.hasWin());
            }
            if (row.hasWin()) winners.add(id);
        }
        roundEnd.CustomWinnerPlayers.clear();
        roundEnd.CustomWinnerPlayers.addAll(winners);
        var snapshot = Map.copyOf(results);
        for (var entry : entries.values()) {
            boolean won = Boolean.TRUE.equals(snapshot.get(entry.player.getUUID()));
            entry.record(won, roundEnd.getWinStatus());
            ProgressionDataManager.onRoundSettled(entry.player, entry.role, won);
        }
        return snapshot;
    }

    record Entry(ServerPlayer player, SRERole role, PlayerStats stats, PlayerStats category) {
        void record(boolean won, WinStatus status) {
            var roleStats = stats.getOrCreateRoleStats(role.identifier());
            if (!won) {
                stats.incrementTotalLosses();
                roleStats.incrementLossesAsRole();
                return;
            }
            stats.incrementTotalWins();
            roleStats.incrementWinsAsRole();
            if (category.getTotalSheriffWins() > 0) stats.incrementTotalSheriffWins();
            else if (category.getTotalKillerWins() > 0) stats.incrementTotalKillerWins();
            else if (category.getTotalNeutralWins() > 0) stats.incrementTotalNeutralWins();
            else if (category.getTotalCivilianWins() > 0) stats.incrementTotalCivilianWins();
            if (status == WinStatus.LOVERS) stats.incrementTotalLoversWins();
        }
    }
}
