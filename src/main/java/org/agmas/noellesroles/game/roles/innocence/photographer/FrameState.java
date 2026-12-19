// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.photographer;

import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/** Data is attached only to marked or used frames. Preserve the existing Exposure save keys. */
public record FrameState(boolean placed, int teleports) {
    private static final AttachmentType<FrameState> KEY = AttachmentRegistry.<FrameState>builder()
            .buildAndRegister(SRE.id("frame_state"));
    private static final FrameState EMPTY = new FrameState(false, 0);

    /** Load the attachment type during bootstrap, before worlds can load frames. */
    public static void initialize() {}

    public static FrameState of(Entity frame) {
        FrameState state = frame.getAttached(KEY);
        return state == null ? EMPTY : state;
    }

    public static void markPlaced(Entity frame) {
        frame.setAttached(KEY, new FrameState(true, of(frame).teleports));
    }

    public void recordTeleport(Entity frame) {
        frame.setAttached(KEY, new FrameState(placed, teleports + 1));
    }

    public static void save(Entity frame, CompoundTag tag) {
        FrameState state = of(frame);
        tag.putBoolean("SrePhotographerPlaced", state.placed);
        tag.putInt("SrePhotographerTeleportCount", state.teleports);
    }

    public static void load(Entity frame, CompoundTag tag) {
        boolean placed = tag.getBoolean("SrePhotographerPlaced");
        int count = tag.getInt("SrePhotographerTeleportCount");
        if (placed || count != 0) frame.setAttached(KEY, new FrameState(placed, count));
        else frame.removeAttached(KEY);
    }
}
