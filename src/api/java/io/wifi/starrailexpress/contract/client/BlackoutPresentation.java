package io.wifi.starrailexpress.contract.client;

import java.util.Objects;
import java.util.function.IntSupplier;

/** Optional client presentation. No HUD or renderer classes load before the client installs its sink. */
public final class BlackoutPresentation {
    @FunctionalInterface
    public interface Lighting {
        void update(float blend, float amberPulse, float ballastSurge, float sheen, boolean nightVision);
    }

    private record Sink(Lighting lighting, Runnable reset, IntSupplier statusHeight) {}
    private static volatile Sink sink;
    private BlackoutPresentation() {}

    public static void install(Lighting lighting, Runnable reset, IntSupplier statusHeight) {
        sink = new Sink(Objects.requireNonNull(lighting), Objects.requireNonNull(reset),
                Objects.requireNonNull(statusHeight));
    }
    public static void update(float blend, float amberPulse, float ballastSurge, float sheen, boolean nightVision) {
        var current = sink;
        if (current != null) current.lighting.update(blend, amberPulse, ballastSurge, sheen, nightVision);
    }
    public static void reset() {
        var current = sink;
        if (current != null) current.reset.run();
    }
    public static int statusHeight() {
        var current = sink;
        return current == null ? 0 : current.statusHeight.getAsInt();
    }
}
