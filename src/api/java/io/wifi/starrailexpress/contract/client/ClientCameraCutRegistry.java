package io.wifi.starrailexpress.contract.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Physical-client camera hooks. A cut replaces the camera, including on viewers
 * who received another player's cinematic. Handheld impulses apply in first
 * person only, when no cut owns the view. Bind once during role client bootstrap.
 */
public final class ClientCameraCutRegistry {
    private ClientCameraCutRegistry() {}

    public record Shot(Vec3 position, float yaw, float pitch, boolean keepRotation) {}
    public record Rotation(float yaw, float pitch) {}
    @FunctionalInterface public interface Cut { @Nullable Shot sample(float partialTick); }
    @FunctionalInterface public interface Impulse { @Nullable Rotation sample(Entity camera, float partialTick); }
    private static final Map<ResourceLocation, Cut> CUTS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Impulse> IMPULSES = new LinkedHashMap<>();

    public static void register(ResourceLocation role, ResourceLocation profile, Cut cut) {
        Objects.requireNonNull(cut);
        Objects.requireNonNull(role);
        if (CUTS.putIfAbsent(Objects.requireNonNull(profile), tick ->
                enabled(role, profile) ? cut.sample(tick) : null) != null) {
            throw new IllegalArgumentException("Duplicate camera cut " + profile);
        }
    }

    public static void registerImpulse(ResourceLocation id, Impulse impulse) {
        if (IMPULSES.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(impulse)) != null) {
            throw new IllegalArgumentException("Duplicate camera impulse " + id);
        }
    }

    /** Check before forcing a perspective, and release it if the preference changes mid-cut. */
    public static boolean enabled(ResourceLocation role, ResourceLocation profile) {
        return enabled(role, profile, ClientCosmetics.current());
    }

    static boolean enabled(ResourceLocation role, ResourceLocation profile, ClientCosmetics.Provider prefs) {
        return !prefs.disableScreenShake() && !prefs.lowMotion() && profile.equals(prefs.cameraProfile(role));
    }

    public static @Nullable Shot shot(float partialTick) {
        for (var cut : CUTS.values()) {
            var shot = cut.sample(partialTick);
            if (shot != null) return shot;
        }
        return null;
    }

    public static @Nullable Rotation impulse(Entity camera, float partialTick) {
        if (IMPULSES.isEmpty()) return null;
        var prefs = ClientCosmetics.current();
        if (prefs.disableScreenShake() || prefs.lowMotion()) return null;
        float yaw = 0, pitch = 0;
        for (var impulse : IMPULSES.values()) {
            var delta = impulse.sample(camera, partialTick);
            if (delta == null) continue;
            yaw += delta.yaw;
            pitch += delta.pitch;
        }
        return yaw == 0 && pitch == 0 ? null : new Rotation(yaw, pitch);
    }
}
