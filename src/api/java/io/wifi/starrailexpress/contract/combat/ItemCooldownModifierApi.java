package io.wifi.starrailexpress.contract.combat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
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

    private static final ThreadLocal<Boolean> RESTORING = new ThreadLocal<>();

    public static int remainingTicks(Player player, Item item) {
        var cooldowns = player.getCooldowns();
        var grant = cooldowns.cooldowns.get(item);
        return grant == null ? 0 : Math.max(0, grant.endTime - cooldowns.tickCount);
    }

    public static Map<ResourceLocation, Integer> snapshot(ServerPlayer player) {
        var result = new HashMap<ResourceLocation, Integer>();
        for (Item item : player.getCooldowns().cooldowns.keySet()) {
            int remaining = remainingTicks(player, item);
            if (remaining > 0) result.put(BuiltInRegistries.ITEM.getKey(item), remaining);
        }
        return Map.copyOf(result);
    }

    public static boolean restoring() { return Boolean.TRUE.equals(RESTORING.get()); }

    /** Restore effective durations exactly once, without applying role modifiers a second time. */
    public static void restore(ServerPlayer player, Map<ResourceLocation, Integer> snapshot) {
        if (!player.serverLevel().getServer().isSameThread() || restoring())
            throw new IllegalStateException("Cooldown restore requires the server thread and cannot nest");
        var cooldowns = player.getCooldowns();
        RESTORING.set(true);
        try {
            List.copyOf(cooldowns.cooldowns.keySet()).forEach(cooldowns::removeCooldown);
            snapshot.forEach((id, ticks) -> {
                if (ticks > 0) BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> cooldowns.addCooldown(item, ticks));
            });
        } finally {
            RESTORING.remove();
        }
    }

    public interface StatusModifier { int ticks(ServerPlayer player, Item item, int original, int scaled); }

    /** For temporary effects that need to avoid stacking with role modifiers. */
    public static final Event<StatusModifier> AFTER_ROLE_RULES = EventFactory.createArrayBacked(StatusModifier.class,
            listeners -> (player, item, original, scaled) -> {
                for (var listener : listeners) scaled = listener.ticks(player, item, original, scaled);
                return Math.max(0, scaled);
            });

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
