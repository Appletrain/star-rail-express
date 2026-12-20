package io.wifi.starrailexpress.contract.client;

import java.util.OptionalInt;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Client-only hooks for the live camera and the final, viewer-specific presentation. */
public final class RoleViewEvents {
    private RoleViewEvents() {}

    private static final Map<ResourceLocation, String> OWNER_ONLY = new HashMap<>();

    /** Declare the tag separately from the viewer permission so a disabled role cannot leak a display. */
    public static void registerOwnerOnlyTag(ResourceLocation tag) {
        OWNER_ONLY.put(tag, tag + ":");
    }

    public static @Nullable ResourceLocation ownerOnlyTag(String marker) {
        for (var entry : OWNER_ONLY.entrySet()) {
            if (marker.startsWith(entry.getValue())) return entry.getKey();
        }
        return null;
    }

    public static boolean ownsDisplay(ResourceLocation tag, String marker, String viewerUuid) {
        String prefix = OWNER_ONLY.get(tag);
        return prefix != null && marker.length() == prefix.length() + viewerUuid.length()
                && marker.startsWith(prefix) && marker.endsWith(viewerUuid);
    }

    /** Return true only after rendering the projectile. False keeps the default renderer. */
    @FunctionalInterface public interface ProjectileRenderer {
        boolean render(Entity projectile, ItemStack stack, float yaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffers, int light);
    }
    public static final Event<ProjectileRenderer> RENDER_PROJECTILE = EventFactory.createArrayBacked(
            ProjectileRenderer.class, listeners -> (entity, stack, yaw, tick, pose, buffers, light) -> {
                for (var listener : listeners) {
                    if (listener.render(entity, stack, yaw, tick, pose, buffers, light)) return true;
                }
                return false;
            });

    @FunctionalInterface public interface Camera { void beforeRender(DeltaTracker delta); }
    @FunctionalInterface public interface Highlight { OptionalInt apply(Entity target, OptionalInt current); }
    @FunctionalInterface public interface InstinctGrant { boolean active(Player viewer); }
    @FunctionalInterface public interface ScreenLock { boolean blocked(Screen screen); }

    public static final Event<Camera> BEFORE_RENDER_LEVEL = EventFactory.createArrayBacked(Camera.class,
            listeners -> delta -> { for (var listener : listeners) listener.beforeRender(delta); });
    /** Temporarily grants ordinary instinct and its night vision. Read synchronized state only. */
    public static final Event<InstinctGrant> GRANT_INSTINCT = EventFactory.createArrayBacked(InstinctGrant.class,
            listeners -> viewer -> {
                for (var listener : listeners) if (listener.active(viewer)) return true;
                return false;
            });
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
