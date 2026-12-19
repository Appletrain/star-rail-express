package io.wifi.starrailexpress.event;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Server-thread preflight. Listeners only inspect the request and return a diagnostic or null. */
@FunctionalInterface
public interface RoleChangeGuard {
    enum Operation { NATIVE, ASSIGN, TRANSFORM, REMOVE }

    record Request(ServerPlayer player, @Nullable ResourceLocation previous, @Nullable ResourceLocation target,
                   Operation operation, String reason) {}

    final class Predicates {
        private Predicates() {}
        private static final java.util.Map<ResourceLocation, RoleChangeGuard> VETOES = new java.util.HashMap<>();
    }

    static @Nullable RoleChangeGuard veto(ResourceLocation id) { return Predicates.VETOES.get(id); }
    static void registerVeto(ResourceLocation id, RoleChangeGuard guard) {
        if (Predicates.VETOES.putIfAbsent(java.util.Objects.requireNonNull(id), java.util.Objects.requireNonNull(guard)) != null) throw new IllegalArgumentException("Duplicate veto " + id);
    }

    Event<RoleChangeGuard> BEFORE_CHANGE = EventFactory.createArrayBacked(RoleChangeGuard.class, RoleChangeGuard::combine);

    @Nullable String denial(Request request);

    static RoleChangeGuard combine(RoleChangeGuard[] guards) {
        return request -> {
            for (var guard : guards) {
                String reason = guard.denial(request);
                if (reason != null) return reason;
            }
            return null;
        };
    }
}
