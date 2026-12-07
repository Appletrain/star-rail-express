// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.packet;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.data.WaypointManager;
import io.wifi.starrailexpress.util.WaypointSync;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
public record WaypointDeleteC2SPayload(String path, String name, boolean wholePath) implements CustomPacketPayload {
    public static final Type<WaypointDeleteC2SPayload> ID = new Type<>(SRE.id("waypoint_delete"));
    public static final StreamCodec<FriendlyByteBuf, WaypointDeleteC2SPayload> CODEC =
            StreamCodec.ofMember(WaypointDeleteC2SPayload::write, WaypointDeleteC2SPayload::read);
    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(path);
        buf.writeUtf(name);
        buf.writeBoolean(wholePath);
    }
    public static WaypointDeleteC2SPayload read(FriendlyByteBuf buf) {
        return new WaypointDeleteC2SPayload(buf.readUtf(), buf.readUtf(), buf.readBoolean());
    }
    @Override public Type<WaypointDeleteC2SPayload> type() { return ID; }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<WaypointDeleteC2SPayload> {
        @Override
        public void receive(@NotNull WaypointDeleteC2SPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            MinecraftServer server = player.getServer();
            if (server == null) { return; }
            server.execute(() -> {
                if (!player.hasPermissions(2)) { return; }
                WaypointManager manager = WaypointManager.get(server);
                if (payload.wholePath()) {
                    manager.removePath(payload.path());
                } else { manager.removeWaypoint(payload.path(), payload.name()); }
                WaypointSync.syncToAll(server);
            });
        }
    }
}
