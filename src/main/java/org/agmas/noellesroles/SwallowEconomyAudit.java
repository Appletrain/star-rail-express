// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles;

import io.wifi.starrailexpress.api.SwallowEvents;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.contract.economy.EconomyEvents;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.api.SwallowEvents.SwallowPhase;
import io.wifi.starrailexpress.game.ServerDisconnect;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;

/** Server-thread audit from entry through the first second after release. No player references retained. */
public final class SwallowEconomyAudit {
    private SwallowEconomyAudit() {}

    // Generic ADDITION sources do not name the awarding role. Capture callers only for large grants.
    private static final int TRACE_GRANT = 400;

    public static void beforeRelease(ServerPlayer player, UUID host) {
        snapshot(player, host, "BEFORE_RELEASE");
    }

    private record Watch(UUID host, int start, boolean released) {}

    static void register() {
        Map<UUID, Watch> watches = new HashMap<>();
        SwallowEvents.SWALLOW_CHANGED.register((player, host, phase) -> {
            snapshot(player, host, phase.name());
            if (phase == SwallowPhase.DIGESTED) watches.remove(player.getUUID());
            else watches.put(player.getUUID(), new Watch(host, player.getServer().getTickCount(), phase != SwallowPhase.ENTER));
        });
        EconomyEvents.BALANCE_COMMITTED.register((ctx, delta, balance) -> {
            var player = ctx.player();
            var watch = watches.get(player.getUUID());
            if (watch == null) return;
            Noellesroles.LOGGER.info("[SwallowEconomy] phase=COINS tick={} player={} host={} released={} category={} source={} old={} requested={} applied={} balance={}",
                    player.getServer().getTickCount(), player.getUUID(), watch.host(), watch.released(),
                    ctx.category(), ctx.sourceId(), ctx.oldBalance(), ctx.requestedDelta(), delta, balance);
            if (delta >= TRACE_GRANT) {
                var callers = StackWalker.getInstance().walk(frames -> frames.skip(1).limit(10)
                        .map(StackWalker.StackFrame::toString).toList());
                Noellesroles.LOGGER.info("[SwallowEconomy] phase=LARGE_GRANT tick={} player={} host={} applied={} callers={}",
                        player.getServer().getTickCount(), player.getUUID(), watch.host(), delta, callers);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (watches.isEmpty()) return;
            watches.entrySet().removeIf(entry -> {
                var watch = entry.getValue();
                int age = server.getTickCount() - watch.start();
                if (watch.released() ? age < 20 : age == 0 || age % 200 != 0) return false;
                var player = server.getPlayerList().getPlayer(entry.getKey());
                if (player == null) return true;
                snapshot(player, watch.host(), watch.released() ? "AFTER_20T" : "INSIDE");
                return watch.released() || !SwallowEvents.isSwallowed(player);
            });
        });
        ServerDisconnect.connection((handler, server) -> watches.remove(handler.player.getUUID()));
        GameLifecycleEvents.BEFORE_INITIALIZE.register(world -> watches.clear());
        GameLifecycleEvents.BEFORE_STOP.register(world -> watches.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> watches.clear());
    }

    private static void snapshot(ServerPlayer player, UUID host, String phase) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        var wraith = WraithAssassinPlayerComponent.KEY.peek(player);
        Noellesroles.LOGGER.info("[SwallowEconomy] phase={} tick={} player={} host={} role={} balance={} san={} energy={}",
                phase, player.getServer().getTickCount(), player.getUUID(), host, role == null ? null : role.identifier(),
                SREPlayerShopComponent.KEY.get(player).balance, WraithAssassinPlayerComponent.getSan(player),
                wraith == null ? null : wraith.energy);
    }
}
