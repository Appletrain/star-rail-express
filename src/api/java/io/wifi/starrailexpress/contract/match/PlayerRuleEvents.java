package io.wifi.starrailexpress.contract.match;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Per-player gameplay rules evaluated by StarRailExpress.
 * All events declared in this class are invoked directly by SRE on the documented side(s).
 */
public final class PlayerRuleEvents {
    private PlayerRuleEvents() {}
    public enum Stamina { CAPACITY, RECOVERY }
    public interface StaminaModifier { float modify(LivingEntity entity, Stamina kind, float current); }
    /** Common (client + server): adjusts stamina capacity or recovery rate multiplier. */
    public static final Event<StaminaModifier> MODIFY_STAMINA = EventFactory.createArrayBacked(StaminaModifier.class,
            listeners -> (entity, kind, value) -> {
                for (var listener : listeners) value = listener.modify(entity, kind, value);
                return value;
            });

    public enum Interaction { DEVOUR, CUPID_LINK }
    public interface Target { boolean allow(ServerPlayer actor, ServerPlayer target, Interaction interaction); }
    /** Server-side: vetoes built-in cross-player special target interactions (devour, cupid link). */
    public static final Event<Target> ALLOW_TARGET = EventFactory.createArrayBacked(Target.class,
            listeners -> (actor, target, interaction) -> {
                for (var listener : listeners) if (!listener.allow(actor, target, interaction)) return false;
                return true;
            });

    public interface Shockwave { boolean allow(Player target); }
    public interface Pickup { boolean allow(Player player, ItemStack stack); }

    /** Server-side: veto before lobby, creative and special-item handling. Never mutate the offered stack. */
    public static final Event<Pickup> ALLOW_PICKUP = EventFactory.createArrayBacked(Pickup.class,
            listeners -> (player, stack) -> {
                for (var listener : listeners) if (!listener.allow(player, stack)) return false;
                return true;
            });

    public interface Theft { boolean allow(ItemStack candidate); }
    public interface StolenStack { void prepare(ItemStack transferredCopy); }
    public interface Population { boolean counts(ServerPlayer player); }
    public interface Sound { boolean suppress(Entity source, SoundEvent sound); }

    /** Server-side: controls shockwave push and attribution together. Stun effects are independent of knockback. */
    public static final Event<Shockwave> ALLOW_SHOCKWAVE_PUSH = EventFactory.createArrayBacked(Shockwave.class,
            listeners -> target -> {
                for (var listener : listeners) if (!listener.allow(target)) return false;
                return true;
            });
    /** Server-side: vetoes stealing a specific item stack candidate. */
    public static final Event<Theft> ALLOW_THEFT = EventFactory.createArrayBacked(Theft.class,
            listeners -> stack -> {
                for (var listener : listeners) if (!listener.allow(stack)) return false;
                return true;
            });
    /** Server-side: decorates only the copy offered to the thief. The victim retains the original if insertion fails. */
    public static final Event<StolenStack> PREPARE_STOLEN_STACK = EventFactory.createArrayBacked(StolenStack.class,
            listeners -> copy -> {
                for (var listener : listeners) listener.prepare(copy);
            });
    /** Server-side: determines whether a surviving player counts toward win-condition population checks. */
    public static final Event<Population> WIN_POPULATION = EventFactory.createArrayBacked(Population.class,
            listeners -> player -> {
                for (var listener : listeners) if (!listener.counts(player)) return false;
                return true;
            });
    /** Common (client + server): suppresses {@link Entity#playSound(SoundEvent, float, float)} for matching entities. */
    public static final Event<Sound> MUTE_ENTITY = EventFactory.createArrayBacked(Sound.class,
            listeners -> (source, sound) -> {
                for (var listener : listeners) if (listener.suppress(source, sound)) return true;
                return false;
            });

    public interface Check { boolean test(Player player); }
    private static Event<Check> check() {
        return EventFactory.createArrayBacked(Check.class, listeners -> player -> {
            for (var listener : listeners) if (listener.test(player)) return true;
            return false;
        });
    }
    /** Common (client + server): silences footstep sounds in {@code Entity#playStepSound}. */
    public static final Event<Check> SILENT_STEPS = check();
    /** Common (client + server): blocks entering sprint in {@code LivingEntity#setSprinting}. */
    public static final Event<Check> BLOCK_SPRINT = check();
    /** Common (client + server): maintains elytra/swimming flight posture and prevents fall-flying cancellation. */
    public static final Event<Check> MAINTAIN_FLIGHT = check();
    /** Common (client + server): locks player mood at maximum. */
    public static final Event<Check> FULL_MOOD = check();
    /** Common (client + server): counts an otherwise spectating/special player as alive in {@code GameUtils} checks. */
    public static final Event<Check> COUNTS_AS_ALIVE = check();
    /**
     * Server-side: pill use hook. Return true after restoring the current role's own form.
     * The item still consumes one pill. The first handler to claim the use wins.
     */
    public static final Event<Check> HANDLE_SUIKA_PILL = check();
    /**
     * Client-side (lightweight input lock): zeroes directional WASD movement impulse in {@code RoleClientInput}
     * without blocking camera rotation, jumping, sneaking, chat, or server packets.
     */
    public static final Event<Check> LOCK_MOVEMENT_INPUT = check();
    /**
     * Client-side (lightweight input lock): suppresses jump input ({@code input.jumping = false})
     * without applying a full {@code INPUT_FROZEN} or {@code LOCK_BODY} lock.
     */
    public static final Event<Check> LOCK_JUMP_INPUT = check();
    /**
     * Client-side (lightweight input lock): suppresses sneak input ({@code input.shiftKeyDown = false})
     * without applying a full {@code INPUT_FROZEN} or {@code LOCK_BODY} lock.
     */
    public static final Event<Check> LOCK_SNEAK_INPUT = check();

    public interface PickupHandler { boolean handle(Player player, net.minecraft.world.entity.item.ItemEntity drop); }
    /** Server-side: claims custom handling of an item entity pickup before default insertion. */
    public static final Event<PickupHandler> HANDLE_PICKUP = EventFactory.createArrayBacked(PickupHandler.class,
            handlers -> (player, drop) -> {
                for (var handler : handlers) if (handler.handle(player, drop)) return true;
                return false;
            });
    public interface Viewer { boolean hide(Player target, Player viewer); }
    /** Common (client + server): hides {@code target} from {@code viewer} in {@code Entity#isInvisibleTo}. */
    public static final Event<Viewer> HIDE_FROM = EventFactory.createArrayBacked(Viewer.class,
            listeners -> (target, viewer) -> {
                for (var listener : listeners) if (listener.hide(target, viewer)) return true;
                return false;
            });

    public interface Pry { boolean allow(Player player, Level world, BlockPos pos); }
    /** Common (client + server): bypasses adventure-mode block action restriction for custom door-pry abilities. */
    public static final Event<Pry> ALLOW_PRY = EventFactory.createArrayBacked(Pry.class,
            listeners -> (player, level, pos) -> {
                for (var listener : listeners) if (listener.allow(player, level, pos)) return true;
                return false;
            });

    @FunctionalInterface public interface ItemUse { boolean allow(Player player, InteractionHand hand, ItemStack stack); }
    /**
     * Common (client + server): vetoes right-click item use in hand ({@code MultiPlayerGameMode#useItem} on client,
     * {@code ServerGamePacketListenerImpl#handleUseItem} on server). Return {@code false} to deny.
     */
    public static final Event<ItemUse> ALLOW_USE_ITEM = EventFactory.createArrayBacked(ItemUse.class,
            listeners -> (player, hand, stack) -> {
                for (var listener : listeners) if (!listener.allow(player, hand, stack)) return false;
                return true;
            });

    @FunctionalInterface public interface BlockUse { boolean allow(Player player, Level level, BlockPos pos, InteractionHand hand); }
    /**
     * Common (client + server): vetoes interacting with or using an item on a block
     * ({@code MultiPlayerGameMode#useItemOn} on client, {@code ServerGamePacketListenerImpl#handleUseItemOn} on server).
     * Return {@code false} to deny.
     */
    public static final Event<BlockUse> ALLOW_USE_BLOCK = EventFactory.createArrayBacked(BlockUse.class,
            listeners -> (player, level, pos, hand) -> {
                for (var listener : listeners) if (!listener.allow(player, level, pos, hand)) return false;
                return true;
            });

    @FunctionalInterface public interface EntityInteract { boolean allow(Player player, Entity target, InteractionHand hand); }
    /**
     * Common (client + server): vetoes right-click entity interaction
     * ({@code MultiPlayerGameMode#interact}/{@code interactAt} on client,
     * {@code ServerGamePacketListenerImpl#handleInteract} interaction packets on server). Return {@code false} to deny.
     */
    public static final Event<EntityInteract> ALLOW_INTERACT_ENTITY = EventFactory.createArrayBacked(EntityInteract.class,
            listeners -> (player, target, hand) -> {
                for (var listener : listeners) if (!listener.allow(player, target, hand)) return false;
                return true;
            });

    @FunctionalInterface public interface EntityAttack { boolean allow(Player player, Entity target); }
    /**
     * Common (client + server): vetoes left-click entity attacks
     * ({@code MultiPlayerGameMode#attack} on client, {@code ServerGamePacketListenerImpl#handleInteract} attack packets
     * and {@code ServerPlayer#attack} on server). Return {@code false} to deny.
     */
    public static final Event<EntityAttack> ALLOW_ATTACK_ENTITY = EventFactory.createArrayBacked(EntityAttack.class,
            listeners -> (player, target) -> {
                for (var listener : listeners) if (!listener.allow(player, target)) return false;
                return true;
            });
}
