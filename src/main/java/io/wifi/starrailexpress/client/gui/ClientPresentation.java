// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import net.minecraft.client.multiplayer.PlayerInfo;
import java.util.UUID;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts.RoleAnnouncementText;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.Objects;
import java.util.OptionalInt;

/** Optional client skin for the built-in round, task and instinct renderers. */
public interface ClientPresentation {
    final class Holder {
        private static ClientPresentation active = new ClientPresentation() {};
        private Holder() {}
    }

    static ClientPresentation active() { return Holder.active; }
    static void install(ClientPresentation presentation) {
        Holder.active = Objects.requireNonNull(presentation);
    }

    default void clearWelcome() {}
    default void startWelcome(RoleAnnouncementText role) {}
    default void tickWelcome() {}
    default void showWelcome(RoleAnnouncementText role) {}
    default boolean allowSound(SoundEvent sound, Level level, RoleAnnouncementText role) { return true; }
    default Component taskLabel(SREPlayerTaskComponent.TrainTask task, Component original) { return original; }
    /** Null delegates to the built-in instincts, empty explicitly suppresses the outline. */
    default OptionalInt highlight(Entity target, boolean cached) { return null; }
    default void recordHighlight(Entity target, OptionalInt color) {}
    default boolean looseEndPenalty(boolean original) { return original; }
    default PlayerInfo replaySkin(UUID id) { return null; }
    default void beginTaskOverlay() {}
    /** Return true if the overlay was consumed. */
    default boolean drawTaskOverlay(WorldRenderContext context, BlockPos pos, int argb, float alpha) { return false; }
}
