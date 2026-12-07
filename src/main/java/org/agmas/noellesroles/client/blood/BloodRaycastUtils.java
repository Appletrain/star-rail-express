// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.blood;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
@Environment(EnvType.CLIENT)
public class BloodRaycastUtils {
    public BloodRaycastUtils() {
    }
    public static @Nullable RaycastResult raycastToPlayerBox(Player player, Vec3 targetPos) {
        AABB targetBox = new AABB(targetPos.x - 0.3, targetPos.y, targetPos.z - 0.3, targetPos.x + 0.3,
                targetPos.y + 1.8, targetPos.z + 0.3);
        RaycastResult result;
        Vec3 eyePos;
        if (player != null) {
            eyePos = player.getEyePosition();
            Vec3 lookVec = player.getViewVector(1.0F);
            Vec3 endPos = eyePos.add(lookVec.scale(100.0));
            result = raycastBox(eyePos, endPos, targetBox);
            if (result != null) { return result; }
            Vec3 boxCenter = targetBox.getCenter();
            result = raycastBox(eyePos, boxCenter, targetBox);
        } else {
            eyePos = targetBox.getCenter();
            result = raycastBox(eyePos, eyePos, targetBox);
        }
        return result;
    }
    private static @Nullable RaycastResult raycastBox(Vec3 start, Vec3 end, AABB box) {
        Vec3 hit = (Vec3) box.clip(start, end).orElse(null);
        if (hit == null) {
            return null;
        } else {
            Vec3 surfaceNormal = calculateBoxNormal(hit, box);
            Vec3 incomingDir = end.subtract(start).normalize();
            double dotProduct = incomingDir.dot(surfaceNormal);
            Vec3 bounceDir = incomingDir.subtract(surfaceNormal.scale(2.0 * dotProduct));
            return new RaycastResult(hit, bounceDir, surfaceNormal);
        }
    }
    private static Vec3 calculateBoxNormal(Vec3 hitPos, AABB box) {
        double epsilon = 1.0E-4;
        if (Math.abs(hitPos.x - box.minX) < epsilon) {
            return new Vec3(-1.0, 0.0, 0.0);
        } else if (Math.abs(hitPos.x - box.maxX) < epsilon) {
            return new Vec3(1.0, 0.0, 0.0);
        } else if (Math.abs(hitPos.y - box.minY) < epsilon) {
            return new Vec3(0.0, -1.0, 0.0);
        } else if (Math.abs(hitPos.y - box.maxY) < epsilon) {
            return new Vec3(0.0, 1.0, 0.0);
        } else if (Math.abs(hitPos.z - box.minZ) < epsilon) {
            return new Vec3(0.0, 0.0, -1.0);
        } else { return Math.abs(hitPos.z - box.maxZ) < epsilon ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0); }
    }
    @Environment(EnvType.CLIENT)
    public static class RaycastResult {
        public final Vec3 hitPosition;
        public final Vec3 normal;
        public final Vec3 surface;
        public RaycastResult(Vec3 hitPosition, Vec3 normal, Vec3 surface) {
            this.hitPosition = hitPosition;
            this.normal = normal;
            this.surface = surface;
        }
    }
}
