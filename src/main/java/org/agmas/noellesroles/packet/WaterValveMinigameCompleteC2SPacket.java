// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.block_entity.scene.WaterValveBlockEntity;
import org.jetbrains.annotations.NotNull;
public record WaterValveMinigameCompleteC2SPacket(BlockPos pos) implements CustomPacketPayload {
    public static final Type<WaterValveMinigameCompleteC2SPacket> TYPE = new Type<>(Noellesroles.id("water_valve_minigame_complete"));
    public static final StreamCodec<FriendlyByteBuf, WaterValveMinigameCompleteC2SPacket> STREAM_CODEC = StreamCodec.ofMember(
            WaterValveMinigameCompleteC2SPacket::write, WaterValveMinigameCompleteC2SPacket::new);
    private WaterValveMinigameCompleteC2SPacket(FriendlyByteBuf buf) { this(buf.readBlockPos()); }
    private void write(FriendlyByteBuf buf) { buf.writeBlockPos(pos); }
    @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(WaterValveMinigameCompleteC2SPacket payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        if (!player.isCreative() && !io.wifi.starrailexpress.network.ServerPacketPreconditions.canCombatAction(player, true)) {
            return;
        }
        if (!MinigameSessions.repair(player, MinigameChallenge.Kind.VALVE, payload.pos())) return;
        ServerLevel level = player.serverLevel();
        if (!org.agmas.noellesroles.scene.SceneEventManager.isSabotageActive(level)) {
            return;
        }
        WaterValveBlockEntity valve = io.wifi.starrailexpress.network.ServerPacketPreconditions.requireLoadedReachableBlockEntity(
                player, payload.pos(), 64.0, true, WaterValveBlockEntity.class);
        if (valve != null && valve.isActive() && !valve.isClosed()) {
            valve.close();
            valve.onSelfClosed();
        }
    }
}
