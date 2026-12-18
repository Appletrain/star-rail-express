package io.wifi.starrailexpress.contract.combat;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Server-side impact notifications. Fused grenades report detonation, not their initial bounce. */
public final class ProjectileImpactEvents {
    private ProjectileImpactEvents() {}

    public interface Burst { boolean replace(Projectile grenade); }
    public static final Event<Burst> REPLACE_GRENADE_BURST = EventFactory.createArrayBacked(Burst.class,
            listeners -> grenade -> {
                for (var listener : listeners) if (listener.replace(grenade)) return true;
                return false;
            });
    public interface Grenade { void explode(Projectile grenade, Vec3 at); }
    public interface Knife { void hit(Projectile knife, Entity target); }
    public interface Detonation { void detonate(ServerLevel level, Vec3 at, @Nullable Player attacker); }

    public static final Event<Grenade> GRENADE_EXPLODE = EventFactory.createArrayBacked(Grenade.class,
            listeners -> (grenade, at) -> {
                if (grenade.level() instanceof ServerLevel)
                    for (var listener : listeners) listener.explode(grenade, at);
            });
    public static final Event<Knife> THROWING_KNIFE_HIT = EventFactory.createArrayBacked(Knife.class,
            listeners -> (knife, target) -> {
                if (knife.level() instanceof ServerLevel)
                    for (var listener : listeners) listener.hit(knife, target);
            });
    public static final Event<Detonation> C4_DETONATED = EventFactory.createArrayBacked(Detonation.class,
            listeners -> (level, at, attacker) -> {
                for (var listener : listeners) listener.detonate(level, at, attacker);
            });
}
