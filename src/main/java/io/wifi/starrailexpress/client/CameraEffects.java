package io.wifi.starrailexpress.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Client-only camera effects, applied after scope and camera overrides. */
public final class CameraEffects {
    private CameraEffects() {}
    public interface Effect {
        default double fov(float partialTick, double current) { return current; }
        default Offset firstPerson(Entity entity) { return Offset.ZERO; }
    }
    public record Offset(float yaw, float pitch, Vec3 position) {
        public static final Offset ZERO = new Offset(0, 0, Vec3.ZERO);
    }
    private static final List<Effect> EFFECTS = new CopyOnWriteArrayList<>();
    public static void register(Effect effect) { EFFECTS.add(effect); }
    public static double fov(float partialTick, double value) {
        for (var effect : EFFECTS) value = effect.fov(partialTick, value);
        return value;
    }
    public static Offset firstPerson(Entity entity) {
        Offset combined = Offset.ZERO;
        for (var effect : EFFECTS) {
            var next = effect.firstPerson(entity);
            if (next == Offset.ZERO) continue;
            combined = combined == Offset.ZERO ? next : new Offset(combined.yaw + next.yaw,
                    combined.pitch + next.pitch, combined.position.add(next.position));
        }
        return combined;
    }
}
