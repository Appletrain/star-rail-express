// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.camera;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
public final class AdvancedCameraNode {
    public final int durationTicks;
    public final int holdTicks;
    @Nullable
    public final Vec3 pos;
    @Nullable
    public final Vec3 lookAt;
    @Nullable
    public final Float yaw;
    @Nullable
    public final Float pitch;
    public final float fov;
    public AdvancedCameraNode(int durationTicks, int holdTicks, @Nullable Vec3 pos, @Nullable Vec3 lookAt,
                              @Nullable Float yaw, @Nullable Float pitch, float fov) {
        this.durationTicks = Math.max(0, durationTicks);
        this.holdTicks = Math.max(0, holdTicks);
        this.pos = pos;
        this.lookAt = lookAt;
        this.yaw = yaw;
        this.pitch = pitch;
        this.fov = fov;
    }
    public int totalTicks() { return durationTicks + holdTicks; }
}
