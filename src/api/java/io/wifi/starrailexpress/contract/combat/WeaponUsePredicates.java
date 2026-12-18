package io.wifi.starrailexpress.contract.combat;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class WeaponUsePredicates {
    private WeaponUsePredicates() {}

    public interface Gate { boolean allow(Player player, ItemStack stack); }
    public interface ExtraTarget { boolean accepts(Entity target); }

    public static final Event<Gate> ALLOW_BROKEN_GUN_DROP = gate();
    public static final Event<Gate> ALLOW_HANDCUFFS = gate();
    public static final Event<Gate> ALLOW_GUN_PICKUP = gate();
    public static final Event<Gate> ALLOW_WEAPON_USE = gate();
    public static final Event<Gate> PLAY_KNIFE_PREPARE = gate();
    public static final Event<ExtraTarget> EXTRA_TARGET = EventFactory.createArrayBacked(
            ExtraTarget.class, listeners -> target -> {
                for (var listener : listeners) if (listener.accepts(target)) return true;
                return false;
            });

    private static Event<Gate> gate() {
        return EventFactory.createArrayBacked(Gate.class, listeners -> (player, stack) -> {
            for (var listener : listeners) if (!listener.allow(player, stack)) return false;
            return true;
        });
    }
}
