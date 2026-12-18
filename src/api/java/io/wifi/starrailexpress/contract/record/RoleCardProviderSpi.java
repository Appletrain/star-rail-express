package io.wifi.starrailexpress.contract.record;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;

/** The card key is the stable faction enum name. PASS keeps the built-in store authoritative. */
public interface RoleCardProviderSpi {
    enum Result { PASS, ACCEPT, DENY }
    Result activate(ServerPlayer player, String card);
    default void changed(ServerPlayer player, String card, int delta) {}

    default boolean refund(ServerPlayer player, String card, int count) { return false; }
    default Result flush(java.util.UUID id) { return Result.PASS; }
    default void beforeAssignment(java.util.List<ServerPlayer> players) {}
    default void afterAssignment() {}

    Event<RoleCardProviderSpi> EVENT = EventFactory.createArrayBacked(RoleCardProviderSpi.class,
            listeners -> new RoleCardProviderSpi() {
                public Result activate(ServerPlayer player, String card) {
                    for (var listener : listeners) {
                        var result = listener.activate(player, card);
                        if (result != Result.PASS) return result;
                    }
                    return Result.PASS;
                }

                public boolean refund(ServerPlayer player, String card, int count) {
                    for (var listener : listeners) if (listener.refund(player, card, count)) return true;
                    return false;
                }
                public Result flush(java.util.UUID id) {
                    for (var listener : listeners) {
                        var result = listener.flush(id);
                        if (result != Result.PASS) return result;
                    }
                    return Result.PASS;
                }
                public void beforeAssignment(java.util.List<ServerPlayer> players) {
                    for (var listener : listeners) listener.beforeAssignment(players);
                }
                public void afterAssignment() {
                    for (var listener : listeners) listener.afterAssignment();
                }
                public void changed(ServerPlayer player, String card, int delta) {
                    for (var listener : listeners) listener.changed(player, card, delta);
                }
            });
}
