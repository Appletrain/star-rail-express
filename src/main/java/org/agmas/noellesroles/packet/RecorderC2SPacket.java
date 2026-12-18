// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.util.UUID;
public record RecorderC2SPacket(UUID targetUuid, String roleId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RecorderC2SPacket> TYPE = new CustomPacketPayload.Type<>(
            Noellesroles.id("recorder_guess"));
    public static final StreamCodec<FriendlyByteBuf, RecorderC2SPacket> CODEC = CustomPacketPayload.codec(
            RecorderC2SPacket::write, RecorderC2SPacket::new);
    public RecorderC2SPacket(FriendlyByteBuf buf) { this(buf.readUUID(), buf.readUtf(256)); }
    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(targetUuid);
        buf.writeUtf(roleId != null ? roleId : "", 256);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(RecorderC2SPacket payload, ServerPlayNetworking.Context context) {
        if (RoleCatalogBridgeSpi.isBlocked(context.player(), payload.targetUuid(), Noellesroles.id("recorder"))) return;
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            if (!io.wifi.starrailexpress.network.ServerPacketPreconditions.canUseRoleSkill(
                    player, ModRoles.RECORDER, true, true))
                return;
            if (payload.targetUuid() == null)
                return;
            RecorderPlayerComponent recorder = ModComponents.RECORDER.get(player);
            ResourceLocation roleId = ResourceLocation.tryParse(payload.roleId());
            if (roleId != null) { recorder.addGuess(payload.targetUuid(), roleId); }
        });
    }
}
