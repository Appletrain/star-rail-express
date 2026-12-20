package io.wifi.starrailexpress.game;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Disconnect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jetbrains.annotations.ApiStatus;

/** Fabric can deliver DISCONNECT from Netty. Never inspect player lists or mutate game state there. */
@ApiStatus.Internal
public final class ServerDisconnect {
    private ServerDisconnect() {}

    enum Scope { HANDLER, CONNECTION, ROUND }

    /** For maps keyed by the connection object itself, even if another player has replaced it. */
    public static void handler(Disconnect listener) { register(Scope.HANDLER, listener); }

    /** UUID-scoped resources outlive the match, but must not be removed for a replacement connection. */
    public static void connection(Disconnect listener) { register(Scope.CONNECTION, listener); }

    /** In-game actions belong to one world and one match. */
    public static void round(Disconnect listener) { register(Scope.ROUND, listener); }

    private static void register(Scope scope, Disconnect listener) {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> dispatch(scope, handler, server, listener));
    }

    static void dispatch(Scope scope, ServerGamePacketListenerImpl handler, MinecraftServer server, Disconnect listener) {
        var lifetime = GameLifecycleManager.serverGeneration();
        var player = handler.player;
        if (player == null) return;
        var level = player.serverLevel();
        var match = GameLifecycleManager.current();
        server.execute(() -> {
            if (!server.isSameThread() || GameLifecycleManager.serverGeneration() != lifetime) return;
            if (scope != Scope.HANDLER) {
                if (handler.player != player || player.connection != handler) return;
                // Vanilla removal can precede the queued task. Reject a new login even with the same UUID.
                var online = server.getPlayerList().getPlayer(player.getUUID());
                if (online != null && online != player) return;
                if (scope == Scope.ROUND && (GameLifecycleManager.current() != match || player.level() != level
                        || server.getLevel(level.dimension()) != level)) return;
            }
            listener.onPlayDisconnect(handler, server);
        });
    }
}
