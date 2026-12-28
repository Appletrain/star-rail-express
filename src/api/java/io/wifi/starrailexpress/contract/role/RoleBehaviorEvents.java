package io.wifi.starrailexpress.contract.role;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Cross-role behavior rules. Listeners run on the owning game thread and may inspect the current round.
 *
 * <p>Unless noted otherwise, every event declared here is invoked directly by StarRailExpress.
 * Events bridged by optional add-ons (such as {@code habitrain_core}) explicitly document that bridge.
 */
public final class RoleBehaviorEvents {
    private RoleBehaviorEvents() {}

    @FunctionalInterface public interface PlayerTest { boolean matches(Player player); }
    @FunctionalInterface public interface CuffImmunity { boolean immune(Player target, @Nullable Player user); }
    @FunctionalInterface public interface Effect { boolean blocked(Player target, MobEffectInstance effect); }
    @FunctionalInterface public interface Mood { float adjust(Player player, float previous, float requested); }
    @FunctionalInterface public interface Pickup { boolean allow(Player player, boolean current); }
    @FunctionalInterface public interface ContainerOpen { boolean allow(ServerPlayer player, MenuProvider menu); }

    /** Server-side: a trusted listener may hear positional voice at a remote camera during a server-authorized window. */
    public static final Event<PlayerTest> REMOTE_VOICE_LISTENER = any();
    /** Server-side: keeps a player's corpse/fake body entity even when normal cleanup would remove it. */
    public static final Event<PlayerTest> KEEP_FAKE_BODY = any();
    /**
     * Server-side: locks inventory mutations ({@code handleContainerClick}, {@code handleContainerButtonClick},
     * {@code handleSetCreativeModeSlot}, {@code handlePickItem}, and {@code handlePlayerAction} drop/offhand-swap
     * actions). All rejected paths automatically send corrective inventory/carried-slot resync packets.
     */
    public static final Event<PlayerTest> LOCK_INVENTORY = any();
    /**
     * Server-side: locks player movement, item use, entity interaction, and player action packets.
     * Note that this is a broad full-body lock; for physics-only suspension without blocking camera or
     * interactions, prefer {@link #KEEP_NO_PHYSICS} and {@link #LOCK_TRAVEL}.
     */
    public static final Event<PlayerTest> LOCK_BODY = any();
    /**
     * Common (client + server): zeroes client movement inputs and blocks server body/container/hotbar packets.
     * Gravity and existing momentum remain active unless paired with {@link #LOCK_TRAVEL}.
     */
    public static final Event<PlayerTest> INPUT_FROZEN = any();
    /**
     * Server-side: locks container clicks/buttons, vehicle movement, carried hotbar slot selection,
     * creative slot edits, middle-click pick item, and drop/offhand-swap actions.
     * All rejected inventory/hotbar paths automatically send corrective resync packets.
     */
    public static final Event<PlayerTest> LOCK_CONTAINER_AND_VEHICLE = any();
    /**
     * Common (client + server): keeps {@link net.minecraft.world.entity.Entity#noPhysics} enabled right after
     * {@link Player#tick()} resets it to {@code isSpectator()}.
     */
    public static final Event<PlayerTest> KEEP_NO_PHYSICS = any();
    /**
     * Common (client + server): cancels {@link Player#travel(net.minecraft.world.phys.Vec3)} at entry,
     * clearing delta movement to zero and resetting {@code fallDistance} without blocking camera, chat, or skills.
     */
    public static final Event<PlayerTest> LOCK_TRAVEL = any();
    /**
     * Server-side: gates {@link ServerPlayer#openMenu(MenuProvider)} at entry. Returning {@code false}
     * denies opening the menu (returns {@code OptionalInt.empty()}), pairing with client-side
     * {@link io.wifi.starrailexpress.api.registry.ClientRoleController#blockScreen}.
     */
    public static final Event<ContainerOpen> CAN_OPEN_CONTAINER = EventFactory.createArrayBacked(ContainerOpen.class,
            listeners -> (player, menu) -> {
                for (var listener : listeners) if (!listener.allow(player, menu)) return false;
                return true;
            });
    /** Common (client + server): grants immunity against player melee attack packets and {@code PLAYER_ATTACK} damage. */
    public static final Event<PlayerTest> IMMUNE_TO_MELEE = any();
    /** Common (client + server): prevents leaving a bed via {@code stopSleepInBed} / {@code stopSleeping}. */
    public static final Event<PlayerTest> PREVENT_WAKE = any();

    @FunctionalInterface public interface PlayerAction { void run(ServerPlayer player); }
    /** Server-side: fired after a player successfully takes positive damage in {@code LivingEntity#hurt}. */
    public static final Event<PlayerAction> AFTER_DAMAGE = notifyPlayers();
    /** Server-side: fired after a surviving player finishes eating food or drinking milk. */
    public static final Event<PlayerAction> AFTER_NUTRITION = notifyPlayers();
    /**
     * Server-side: fired after an eliminated/resting player is restored to Adventure/Survival play.
     * Bridged by {@code habitrain_core} ({@code CoreServerPlayerAdapterMixin}) when installed.
     */
    public static final Event<PlayerAction> AFTER_REVIVAL = notifyPlayers();

    private static Event<PlayerAction> notifyPlayers() {
        return EventFactory.createArrayBacked(PlayerAction.class, listeners -> player -> {
            for (var action : listeners) action.run(player);
        });
    }
    /** Server-side: blocks spectator teleport-to-entity packets. */
    public static final Event<PlayerTest> BLOCK_SPECTATOR_TELEPORT = any();
    /** Common (client + server): forces player mood to zero on every mood tick. */
    public static final Event<PlayerTest> LOCK_ZERO_MOOD = any();
    /** Server-side: grants immunity to handcuff application. */
    public static final Event<CuffImmunity> HANDCUFF_IMMUNITY = EventFactory.createArrayBacked(CuffImmunity.class,
            listeners -> (target, user) -> {
                for (var listener : listeners) if (listener.immune(target, user)) return true;
                return false;
            });
    /** Common (client + server): vetoes adding a {@link MobEffectInstance} to a player in {@code LivingEntity#addEffect}. */
    public static final Event<Effect> BLOCK_EFFECT = EventFactory.createArrayBacked(Effect.class,
            listeners -> (target, effect) -> {
                for (var listener : listeners) if (listener.blocked(target, effect)) return true;
                return false;
            });
    /** Server-side: transforms requested player mood values before they are applied. */
    public static final Event<Mood> MODIFY_MOOD = EventFactory.createArrayBacked(Mood.class,
            listeners -> (player, previous, requested) -> {
                for (var listener : listeners) requested = listener.adjust(player, previous, requested);
                return requested;
            });
    /** Server-side: overrides whether a player is allowed to pick up a dropped revolver. */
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
    /** Common (client + server): observes non-blocked effects entering {@code LivingEntity#addEffect}. */
    public static final Event<AppliedEffect> OBSERVE_EFFECT = EventFactory.createArrayBacked(AppliedEffect.class,
            listeners -> (player, effect) -> {
                for (var listener : listeners) listener.observe(player, effect);
            });
}
