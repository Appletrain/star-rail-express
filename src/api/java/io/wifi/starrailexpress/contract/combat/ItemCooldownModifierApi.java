package io.wifi.starrailexpress.contract.combat;

import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

public final class ItemCooldownModifierApi {
    private ItemCooldownModifierApi() {}

    /** Returns a release action that leaves later grants intact, even at identical duration. */
    public static java.util.function.Consumer<Player> startOwned(Player player, Item item, int duration) {
        var cooldowns = player.getCooldowns();
        cooldowns.addCooldown(item, duration);
        var granted = cooldowns.cooldowns.get(item);
        return owner -> {
            var current = owner.getCooldowns();
            if (granted != null && current.cooldowns.get(item) == granted) current.removeCooldown(item);
        };
    }

    public interface Modifier { int ticks(Player player, Item item, int current); }

    public static final Event<Modifier> MODIFY_COOLDOWN = ticks(0);
    /** Shared by the charge HUD and release threshold. The server gates starting a charge separately. */
    public static final Event<Modifier> MODIFY_CHARGE_DURATION = ticks(1);

    private static Event<Modifier> ticks(int minimum) {
        return EventFactory.createArrayBacked(
            Modifier.class, listeners -> (player, item, ticks) -> {
                for (var listener : listeners) ticks = listener.ticks(player, item, ticks);
                return Math.max(minimum, ticks);
            });
    }

    public interface CooldownTarget { Item resolve(Player player, ItemStack weapon, Item current); }
    public static final Event<CooldownTarget> KNIFE_COOLDOWN_TARGET = EventFactory.createArrayBacked(
            CooldownTarget.class, listeners -> (player, weapon, current) -> {
                for (var listener : listeners) current = listener.resolve(player, weapon, current);
                return current;
            });
}
