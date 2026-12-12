// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.HashMap;

public record ScanAllTaskPointsPayload(HashMap<BlockPos, Integer> taskBlocks) implements CustomPacketPayload {
    private static final int MIN_BYTES_PER_POINT = Long.BYTES + 1;
    private static final int MAX_POINTS = 1_048_576 / MIN_BYTES_PER_POINT;

    public static final ResourceLocation ABILITY_PAYLOAD_ID = ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
            "client_scan_task");
    public static final Type<ScanAllTaskPointsPayload> ID = new Type<>(ABILITY_PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ScanAllTaskPointsPayload> CODEC =
            StreamCodec.ofMember(ScanAllTaskPointsPayload::write, ScanAllTaskPointsPayload::read);

    public ScanAllTaskPointsPayload {
        taskBlocks = new HashMap<>(taskBlocks);
    }

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(taskBlocks.size());
        for (var entry : taskBlocks.entrySet()) {
            buf.writeBlockPos(entry.getKey());
            buf.writeVarInt(entry.getValue());
        }
    }

    public static ScanAllTaskPointsPayload read(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_POINTS || size > buf.readableBytes() / MIN_BYTES_PER_POINT) {
            throw new DecoderException("Invalid task point count: " + size);
        }
        HashMap<BlockPos, Integer> points = HashMap.newHashMap(size);
        for (int index = 0; index < size; index++) {
            points.put(buf.readBlockPos(), buf.readVarInt());
        }
        return new ScanAllTaskPointsPayload(points);
    }
}
