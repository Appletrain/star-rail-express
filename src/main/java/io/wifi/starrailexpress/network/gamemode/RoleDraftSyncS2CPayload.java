// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.gamemode;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record RoleDraftSyncS2CPayload(
        String modePath,
        boolean forceOpen,
        int remainingSeconds,
        int currentTurnIndex,
        int localPlayerIndex,
        boolean adjustPhase,
        boolean allowRandom,
        List<PlayerSlot> players,
        List<String> candidateRoleIds
) implements CustomPacketPayload {

    public static final Type<RoleDraftSyncS2CPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "role_draft_sync"));
    public static final StreamCodec<FriendlyByteBuf, RoleDraftSyncS2CPayload> CODEC =
            CustomPacketPayload.codec(RoleDraftSyncS2CPayload::write, RoleDraftSyncS2CPayload::read);

    public record PlayerSlot(UUID uuid, String name, boolean hasSelected, String visibleRoleId) {
        private void write(FriendlyByteBuf buf) {
            buf.writeUUID(uuid);
            buf.writeUtf(name == null ? "" : name, 64);
            buf.writeBoolean(hasSelected);
            buf.writeUtf(visibleRoleId == null ? "" : visibleRoleId, 128);
        }

        private static PlayerSlot read(FriendlyByteBuf buf) {
            return new PlayerSlot(
                    buf.readUUID(),
                    buf.readUtf(64),
                    buf.readBoolean(),
                    buf.readUtf(128));
        }
    }

    public static RoleDraftSyncS2CPayload close() {
        return new RoleDraftSyncS2CPayload("close", false, 0, -1, -1, false, false, List.of(), List.of());
    }

    private static RoleDraftSyncS2CPayload read(FriendlyByteBuf buf) {
        String modePath = buf.readUtf(64);
        boolean forceOpen = buf.readBoolean();
        int remainingSeconds = buf.readVarInt();
        int currentTurnIndex = buf.readVarInt();
        int localPlayerIndex = buf.readVarInt();
        boolean adjustPhase = buf.readBoolean();
        boolean allowRandom = buf.readBoolean();
        int playerCount = Math.min(256, Math.max(0, buf.readVarInt()));
        List<PlayerSlot> players = new ArrayList<>(playerCount);
        for (int i = 0; i < playerCount; i++) {
            players.add(PlayerSlot.read(buf));
        }
        int roleCount = Math.min(1024, Math.max(0, buf.readVarInt()));
        List<String> candidateRoleIds = new ArrayList<>(roleCount);
        for (int i = 0; i < roleCount; i++) {
            candidateRoleIds.add(buf.readUtf(128));
        }
        return new RoleDraftSyncS2CPayload(
                modePath,
                forceOpen,
                remainingSeconds,
                currentTurnIndex,
                localPlayerIndex,
                adjustPhase,
                allowRandom,
                List.copyOf(players),
                List.copyOf(candidateRoleIds));
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(modePath == null ? "" : modePath, 64);
        buf.writeBoolean(forceOpen);
        buf.writeVarInt(remainingSeconds);
        buf.writeVarInt(currentTurnIndex);
        buf.writeVarInt(localPlayerIndex);
        buf.writeBoolean(adjustPhase);
        buf.writeBoolean(allowRandom);
        List<PlayerSlot> safePlayers = players == null ? List.of() : players;
        buf.writeVarInt(safePlayers.size());
        for (PlayerSlot slot : safePlayers) {
            slot.write(buf);
        }
        List<String> safeRoles = candidateRoleIds == null ? List.of() : candidateRoleIds;
        buf.writeVarInt(safeRoles.size());
        for (String roleId : safeRoles) {
            buf.writeUtf(roleId == null ? "" : roleId, 128);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
