// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.killer.water_ghost.WaterGhostPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
public record WaterGhostUseSkillC2SPacket() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<WaterGhostUseSkillC2SPacket> TYPE = new CustomPacketPayload.Type<>(
            Noellesroles.id("water_ghost_use_skill"));
    public static final StreamCodec<FriendlyByteBuf, WaterGhostUseSkillC2SPacket> CODEC = StreamCodec.unit(new WaterGhostUseSkillC2SPacket());
    public WaterGhostUseSkillC2SPacket(FriendlyByteBuf buf) { this(); }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(WaterGhostUseSkillC2SPacket payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            if (!io.wifi.starrailexpress.network.ServerPacketPreconditions.canUseRoleSkill(
                    player, ModRoles.WATER_GHOST, true, false)) {
                return;
            }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (!gameWorldComponent.isSkillAvailable) {
                player.displayClientMessage(
                        Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
                return;
            }
            WaterGhostPlayerComponent component = WaterGhostPlayerComponent.KEY.get(player);
            component.useSkill();
        });
    }
}
