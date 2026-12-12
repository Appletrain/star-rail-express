package io.wifi.starrailexpress.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;

public final class RoundCleanup {
    public enum Stage { BEFORE_STOP, STOPPING, BEFORE_SETTLEMENT, INACTIVE, FINISH_WORLD }

    @FunctionalInterface
    public interface Listener {
        void onWorld(ServerLevel world, Stage stage);
        default void onPlayerReset(ServerPlayer player) {}
    }

    private static final ExtensionRegistry<Listener> LISTENERS = new ExtensionRegistry<>();

    private RoundCleanup() {}

    public static void register(ResourceLocation id, Listener listener) { LISTENERS.register(id, listener); }

    @ApiStatus.Internal
    public static void require(ResourceLocation id) { LISTENERS.require(id); }

    @ApiStatus.Internal
    public static void onWorld(ServerLevel world, Stage stage) {
        for (var listener : LISTENERS.ordered()) listener.onWorld(world, stage);
    }

    @ApiStatus.Internal
    public static void onPlayerReset(ServerPlayer player) {
        for (var listener : LISTENERS.ordered()) listener.onPlayerReset(player);
    }
}
