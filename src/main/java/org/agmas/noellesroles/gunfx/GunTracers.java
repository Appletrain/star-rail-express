// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.gunfx;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.jetbrains.annotations.Nullable;
public final class GunTracers {
    private GunTracers() {
    }
    public static void broadcast(ServerPlayer shooter, @Nullable Entity hit, double range) {
        if (!NoellesRolesConfig.instance().gunTracerEffect) { return; }
        Vec3 to = hit != null
                ? hit.getBoundingBox().getCenter()
                : shooter.getEyePosition().add(shooter.getViewVector(1.0F).normalize().scale(range));
        send(shooter, to);
    }

    /** Render only. Fake revolvers must never dispatch damage or hit events. */
    public static void broadcastFake(ServerPlayer shooter) {
        if (NoellesRolesConfig.instance().gunTracerEffect) {
            send(shooter, WeaponRaycastUtils.tracePlayers(shooter, 30.0D).getLocation());
        }
    }

    public static void broadcastVisual(ServerPlayer shooter, HitResult ray) {
        if (NoellesRolesConfig.instance().gunTracerEffect) send(shooter, ray.getLocation());
    }

    private static void send(ServerPlayer shooter, Vec3 to) {
        GunTracerS2CPacket packet = new GunTracerS2CPacket(shooter.getId(), to.x, to.y, to.z);
        for (ServerPlayer tracking : PlayerLookup.tracking(shooter)) { ServerPlayNetworking.send(tracking, packet); }
        ServerPlayNetworking.send(shooter, packet);
    }
}
