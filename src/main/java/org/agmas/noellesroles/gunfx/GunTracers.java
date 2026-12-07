// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.gunfx;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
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
        GunTracerS2CPacket packet = new GunTracerS2CPacket(shooter.getId(), to.x, to.y, to.z);
        for (ServerPlayer tracking : PlayerLookup.tracking(shooter)) { ServerPlayNetworking.send(tracking, packet); }
        ServerPlayNetworking.send(shooter, packet);
    }
}
