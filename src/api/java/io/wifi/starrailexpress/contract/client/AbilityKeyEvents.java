package io.wifi.starrailexpress.contract.client;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;

/** A physical rising edge is consumed at most once, before the legacy skill fallback. */
public final class AbilityKeyEvents {
    private AbilityKeyEvents() {}
    public interface Press { boolean consume(LocalPlayer player); }
    public static final ResourceLocation ROLE_PRIMARY = phase("role_primary");
    public static final ResourceLocation MODIFIER_SECONDARY = phase("modifier_secondary");
    public static final ResourceLocation SPECTATOR_TOOL = phase("spectator_tool");
    public static final Event<Press> PRESSED = EventFactory.createWithPhases(Press.class, listeners -> player -> {
        for (var listener : listeners) if (listener.consume(player)) return true;
        return false;
    }, ROLE_PRIMARY, MODIFIER_SECONDARY, SPECTATOR_TOOL, Event.DEFAULT_PHASE);

    private static ResourceLocation phase(String path) {
        return ResourceLocation.fromNamespaceAndPath("starrailexpress", path);
    }

    public interface Deferred { boolean defer(Runnable action); }
    public static final Event<Deferred> DEFER = EventFactory.createArrayBacked(Deferred.class, listeners -> action -> {
        for (var listener : listeners) if (listener.defer(action)) return true;
        return false;
    });
}
