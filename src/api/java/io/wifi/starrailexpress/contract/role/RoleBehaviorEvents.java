package io.wifi.starrailexpress.contract.role;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/** Cross-role rules. Listeners run on the owning game thread and may inspect the current round. */
public final class RoleBehaviorEvents {
    private RoleBehaviorEvents() {}

    @FunctionalInterface public interface PlayerTest { boolean matches(Player player); }
    @FunctionalInterface public interface CuffImmunity { boolean immune(Player target, @Nullable Player user); }
    @FunctionalInterface public interface Effect { boolean blocked(Player target, MobEffectInstance effect); }
    @FunctionalInterface public interface Mood { float adjust(Player player, float previous, float requested); }
    @FunctionalInterface public interface Pickup { boolean allow(Player player, boolean current); }

    /** A trusted listener may hear positional voice at a remote camera during a server-authorized window. */
    public static final Event<PlayerTest> REMOTE_VOICE_LISTENER = any();
    public static final Event<PlayerTest> KEEP_FAKE_BODY = any();
    public static final Event<PlayerTest> LOCK_INVENTORY = any();
    public static final Event<PlayerTest> LOCK_BODY = any();
    /** Per-player ability or modifier state read on both sides of the connection. */
    public static final Event<PlayerTest> INPUT_FROZEN = any();
    public static final Event<PlayerTest> LOCK_CONTAINER_AND_VEHICLE = any();
    public static final Event<PlayerTest> IMMUNE_TO_MELEE = any();
    public static final Event<PlayerTest> PREVENT_WAKE = any();

    @FunctionalInterface public interface PlayerAction { void run(net.minecraft.server.level.ServerPlayer player); }
    public static final Event<PlayerAction> AFTER_DAMAGE = notifyPlayers();
    public static final Event<PlayerAction> AFTER_NUTRITION = notifyPlayers();
    public static final Event<PlayerAction> AFTER_REVIVAL = notifyPlayers();

    private static Event<PlayerAction> notifyPlayers() {
        return EventFactory.createArrayBacked(PlayerAction.class, listeners -> player -> {
            for (var action : listeners) action.run(player);
        });
    }
    public static final Event<PlayerTest> BLOCK_SPECTATOR_TELEPORT = any();
    public static final Event<PlayerTest> LOCK_ZERO_MOOD = any();
    public static final Event<CuffImmunity> HANDCUFF_IMMUNITY = EventFactory.createArrayBacked(CuffImmunity.class,
            listeners -> (target, user) -> {
                for (var listener : listeners) if (listener.immune(target, user)) return true;
                return false;
            });
    public static final Event<Effect> BLOCK_EFFECT = EventFactory.createArrayBacked(Effect.class,
            listeners -> (target, effect) -> {
                for (var listener : listeners) if (listener.blocked(target, effect)) return true;
                return false;
            });
    public static final Event<Mood> MODIFY_MOOD = EventFactory.createArrayBacked(Mood.class,
            listeners -> (player, previous, requested) -> {
                for (var listener : listeners) requested = listener.adjust(player, previous, requested);
                return requested;
            });
    public static final Event<Pickup> REVOLVER_PICKUP = EventFactory.createArrayBacked(Pickup.class,
            listeners -> (player, current) -> {
                for (var listener : listeners) current = listener.allow(player, current);
                return current;
            });

    private static Event<PlayerTest> any() {
        return EventFactory.createArrayBacked(PlayerTest.class, listeners -> player -> {
            for (var listener : listeners) if (listener.matches(player)) return true;
            return false;
        });
    }

    /** A role with its own blackout duration manages its personal cooldown independently. */
    public interface Blackout {
        boolean handles(Player player);
        boolean activate(Player player, int duration);
    }
    private static final java.util.List<Blackout> BLACKOUTS = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerBlackout(Blackout rule) { BLACKOUTS.add(java.util.Objects.requireNonNull(rule)); }
    public static Blackout blackoutFor(Player player) {
        for (var rule : BLACKOUTS) if (rule.handles(player)) return rule;
        return null;
    }

    public interface AppliedEffect { void observe(Player player, MobEffectInstance effect); }
    public static final Event<AppliedEffect> OBSERVE_EFFECT = EventFactory.createArrayBacked(AppliedEffect.class,
            listeners -> (player, effect) -> {
                for (var listener : listeners) listener.observe(player, effect);
            });
}
