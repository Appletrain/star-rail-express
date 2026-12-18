package io.wifi.starrailexpress.contract.client;

import java.util.OptionalInt;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;

/** Client-only hooks for the live camera and the final, viewer-specific presentation. */
public final class RoleViewEvents {
    private RoleViewEvents() {}

    @FunctionalInterface public interface Camera { void beforeRender(DeltaTracker delta); }
    @FunctionalInterface public interface Highlight { OptionalInt apply(Entity target, OptionalInt current); }
    @FunctionalInterface public interface ScreenLock { boolean blocked(Screen screen); }

    public static final Event<Camera> BEFORE_RENDER_LEVEL = EventFactory.createArrayBacked(Camera.class,
            listeners -> delta -> { for (var listener : listeners) listener.beforeRender(delta); });
    public static final Event<Highlight> INSTINCT = EventFactory.createArrayBacked(Highlight.class,
            listeners -> (target, current) -> {
                for (var listener : listeners) current = listener.apply(target, current);
                return current;
            });
    public static final Event<ScreenLock> BLOCK_SCREEN = EventFactory.createArrayBacked(ScreenLock.class,
            listeners -> screen -> {
                for (var listener : listeners) if (listener.blocked(screen)) return true;
                return false;
            });

    public interface CooldownDisplay { float resolve(net.minecraft.world.item.Item item, float percent); }
    private static final java.util.List<CooldownDisplay> DISPLAYS = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerCooldownDisplay(CooldownDisplay provider) { DISPLAYS.add(provider); }
    public static float cooldownPercent(net.minecraft.world.item.Item item, float percent) {
        for (var provider : DISPLAYS) percent = provider.resolve(item, percent);
        return percent;
    }
}
