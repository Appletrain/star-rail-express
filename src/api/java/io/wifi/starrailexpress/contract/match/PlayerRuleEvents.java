package io.wifi.starrailexpress.contract.match;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class PlayerRuleEvents {
    private PlayerRuleEvents() {}
    public enum Stamina { CAPACITY, RECOVERY }
    public interface StaminaModifier { float modify(LivingEntity entity, Stamina kind, float current); }
    public static final Event<StaminaModifier> MODIFY_STAMINA = EventFactory.createArrayBacked(StaminaModifier.class,
            listeners -> (entity, kind, value) -> {
                for (var listener : listeners) value = listener.modify(entity, kind, value);
                return value;
            });

    public enum Interaction { DEVOUR, CUPID_LINK }
    public interface Target { boolean allow(ServerPlayer actor, ServerPlayer target, Interaction interaction); }
    public static final Event<Target> ALLOW_TARGET = EventFactory.createArrayBacked(Target.class,
            listeners -> (actor, target, interaction) -> {
                for (var listener : listeners) if (!listener.allow(actor, target, interaction)) return false;
                return true;
            });

    public interface Shockwave { boolean allow(Player target); }
    public interface Pickup { boolean allow(Player player, ItemStack stack); }

    /** Veto before lobby, creative and special-item handling. Never mutate the offered stack. */
    public static final Event<Pickup> ALLOW_PICKUP = EventFactory.createArrayBacked(Pickup.class,
            listeners -> (player, stack) -> {
                for (var listener : listeners) if (!listener.allow(player, stack)) return false;
                return true;
            });

    public interface Theft { boolean allow(ItemStack candidate); }
    public interface StolenStack { void prepare(ItemStack transferredCopy); }
    public interface Population { boolean counts(ServerPlayer player); }
    public interface Sound { boolean suppress(Entity source, SoundEvent sound); }

    /** Controls push and attribution together. Stun effects are independent of knockback. */
    public static final Event<Shockwave> ALLOW_SHOCKWAVE_PUSH = EventFactory.createArrayBacked(Shockwave.class,
            listeners -> target -> {
                for (var listener : listeners) if (!listener.allow(target)) return false;
                return true;
            });
    public static final Event<Theft> ALLOW_THEFT = EventFactory.createArrayBacked(Theft.class,
            listeners -> stack -> {
                for (var listener : listeners) if (!listener.allow(stack)) return false;
                return true;
            });
    /** Decorates only the copy offered to the thief. The victim retains the original if insertion fails. */
    public static final Event<StolenStack> PREPARE_STOLEN_STACK = EventFactory.createArrayBacked(StolenStack.class,
            listeners -> copy -> {
                for (var listener : listeners) listener.prepare(copy);
            });
    public static final Event<Population> WIN_POPULATION = EventFactory.createArrayBacked(Population.class,
            listeners -> player -> {
                for (var listener : listeners) if (!listener.counts(player)) return false;
                return true;
            });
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
    public static final Event<Check> SILENT_STEPS = check();
    public static final Event<Check> BLOCK_SPRINT = check();
    public static final Event<Check> MAINTAIN_FLIGHT = check();
    public static final Event<Check> FULL_MOOD = check();
    public static final Event<Check> COUNTS_AS_ALIVE = check();
    /** Server-side pill use. Return true after restoring the current role's own form.
     * The item still consumes one pill. The first handler to claim the use wins. */
    public static final Event<Check> HANDLE_SUIKA_PILL = check();
    public interface PickupHandler { boolean handle(Player player, net.minecraft.world.entity.item.ItemEntity drop); }
    public static final Event<PickupHandler> HANDLE_PICKUP = EventFactory.createArrayBacked(PickupHandler.class,
            handlers -> (player, drop) -> {
                for (var handler : handlers) if (handler.handle(player, drop)) return true;
                return false;
            });
    public interface Viewer { boolean hide(Player target, Player viewer); }
    public static final Event<Viewer> HIDE_FROM = EventFactory.createArrayBacked(Viewer.class,
            listeners -> (target, viewer) -> {
                for (var listener : listeners) if (listener.hide(target, viewer)) return true;
                return false;
            });

    public interface Pry { boolean allow(Player player, net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos); }
    public static final Event<Pry> ALLOW_PRY = EventFactory.createArrayBacked(Pry.class,
            listeners -> (player, level, pos) -> {
                for (var listener : listeners) if (listener.allow(player, level, pos)) return true;
                return false;
            });
}
