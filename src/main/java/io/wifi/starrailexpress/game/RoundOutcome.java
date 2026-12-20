package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Immutable proposal. Evaluators may read it repeatedly without sending packets or touching CCA. */
public record RoundOutcome(WinStatus status, @Nullable String key, int color, List<UUID> winners, boolean solo,
                           @Nullable Component title, @Nullable Component subtitle) {
    public RoundOutcome(WinStatus status, @Nullable String key, int color, List<UUID> winners, boolean solo) {
        this(status, key, color, winners, solo, null, null);
    }
    public RoundOutcome {
        Objects.requireNonNull(status);
        winners = List.copyOf(winners);
        if (solo && winners.size() != 1) throw new IllegalArgumentException("Solo outcome requires one winner");
        if (status == WinStatus.NONE || status == WinStatus.NOT_MODIFY) throw new IllegalArgumentException("Not an outcome");
    }

    public static RoundOutcome faction(WinStatus status) {
        return new RoundOutcome(status, null, 0, List.of(), false);
    }

    public static RoundOutcome personal(SRERole role, int color, ServerPlayer winner) {
        return new RoundOutcome(WinStatus.CUSTOM, role.identifier().toString(), color, List.of(winner.getUUID()), false);
    }

    public static RoundOutcome looseEnd(ServerPlayer winner) {
        return new RoundOutcome(WinStatus.LOOSE_END, io.wifi.starrailexpress.api.TMMRoles.LOOSE_END.identifier().toString(),
                0, List.of(winner.getUUID()), true);
    }

    void publish(ServerLevel world) {
        if (solo) SREGameWorldComponent.KEY.get(world).setLooseEndWinner(winners.getFirst());
        var result = SREGameRoundEndComponent.KEY.get(world);
        result.CustomWinnerID = WinnerIds.canonical(key);
        result.CustomWinnerColor = color;
        result.CustomWinnerTitle = title;
        result.CustomWinnerSubtitle = subtitle;
        result.CustomWinnerPlayers.clear();
        result.CustomWinnerPlayers.addAll(winners);
        result.explicitWinners = !winners.isEmpty();
        result.setRoundEndData(world.players(), status);
    }
}
