package io.wifi.starrailexpress.contract.record;

import java.util.UUID;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Emitted after acceptance by the owning game mechanic. */
public final class ReplayTelemetryEvents {
    private ReplayTelemetryEvents() {}

    public interface Listener {
        default void gunDrop(ServerPlayer player) {}
        default void poison(ServerPlayer player, @Nullable UUID actor) {}
        default void skill(ServerPlayer player, @Nullable UUID target, ResourceLocation skill) {}
        default void smoke(ServerLevel level, Vec3 at, double radius, int ticks) {}
        default void planted(ServerLevel level, @Nullable UUID planter, @Nullable UUID carrier, Vec3 at) {}
        default void defused(ServerPlayer player, Vec3 at) {}
    }

    public static final Event<Listener> EVENT = EventFactory.createArrayBacked(Listener.class,
            listeners -> new Listener() {
                public void gunDrop(ServerPlayer p) { for (var l : listeners) l.gunDrop(p); }
                public void poison(ServerPlayer p, UUID actor) { for (var l : listeners) l.poison(p, actor); }
                public void skill(ServerPlayer p, UUID target, ResourceLocation id) {
                    for (var l : listeners) l.skill(p, target, id);
                }
                public void smoke(ServerLevel world, Vec3 at, double radius, int ticks) {
                    for (var l : listeners) l.smoke(world, at, radius, ticks);
                }
                public void planted(ServerLevel world, UUID actor, UUID carrier, Vec3 at) {
                    for (var l : listeners) l.planted(world, actor, carrier, at);
                }
                public void defused(ServerPlayer p, Vec3 at) { for (var l : listeners) l.defused(p, at); }
            });
}
