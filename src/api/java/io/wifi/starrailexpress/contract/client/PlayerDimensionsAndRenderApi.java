package io.wifi.starrailexpress.contract.client;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

/** Dimensions include eye height. Only deterministic common callbacks should modify collision. */
public final class PlayerDimensionsAndRenderApi {
    private PlayerDimensionsAndRenderApi() {}
    public interface Dimensions { EntityDimensions apply(Player player, Pose pose, EntityDimensions current); }
    public interface Visibility { boolean visible(Entity entity); }

    public static final Event<Dimensions> DIMENSIONS = EventFactory.createArrayBacked(Dimensions.class,
            listeners -> (player, pose, dims) -> {
                for (var listener : listeners) dims = listener.apply(player, pose, dims);
                return dims;
            });
    public static final Event<Visibility> CORPSE_VISIBLE = EventFactory.createArrayBacked(Visibility.class,
            listeners -> entity -> {
                for (var listener : listeners) if (!listener.visible(entity)) return false;
                return true;
            });

    /** Viewer-specific visibility is read only on the logical client. */
    public interface PlayerFlag { boolean test(Player player); }
    public static final Event<PlayerFlag> HIDE_PLAYER = playerFlag();
    public static final Event<PlayerFlag> HIDE_HANDS = playerFlag();
    public static final Event<PlayerFlag> GLOW_PLAYER = playerFlag();

    private static Event<PlayerFlag> playerFlag() {
        return EventFactory.createArrayBacked(PlayerFlag.class, listeners -> player -> {
            for (var listener : listeners) if (listener.test(player)) return true;
            return false;
        });
    }
}
