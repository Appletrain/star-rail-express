package io.wifi.starrailexpress.contract.record;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

@FunctionalInterface
public interface TitleProviderSpi {
    /** Null preserves the default spectator and selected title rules. */
    @Nullable Component prefix(Player player, @Nullable String selected);

    default void changed(Player player) {}
    default boolean publicTitle() { return false; }

    Event<TitleProviderSpi> EVENT = EventFactory.createArrayBacked(TitleProviderSpi.class,
            listeners -> new TitleProviderSpi() {
                public Component prefix(Player player, String selected) {
                    for (var listener : listeners) {
                        var prefix = listener.prefix(player, selected);
                        if (prefix != null) return prefix;
                    }
                    return null;
                }
                public boolean publicTitle() {
                    for (var listener : listeners) if (listener.publicTitle()) return true;
                    return false;
                }
                public void changed(Player player) {
                    for (var listener : listeners) listener.changed(player);
                }
            });
}
