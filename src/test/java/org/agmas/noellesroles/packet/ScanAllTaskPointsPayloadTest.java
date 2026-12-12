package org.agmas.noellesroles.packet;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScanAllTaskPointsPayloadTest {
    private final RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);

    @AfterEach
    void releaseBuffer() {
        buffer.release();
    }

    @Test
    void jianyuSizedScanRoundTripsWithoutJsonOrDroppedPoints() {
        HashMap<BlockPos, Integer> points = new HashMap<>();
        for (int index = 0; index < 539; index++) {
            points.put(new BlockPos(index - 270, -32, -index), index < 332 ? 5 : 7 + index % 4);
        }
        var payload = new ScanAllTaskPointsPayload(points);
        points.clear();

        ScanAllTaskPointsPayload.CODEC.encode(buffer, payload);
        assertEquals(4_853, buffer.readableBytes());
        var decoded = ScanAllTaskPointsPayload.CODEC.decode(buffer);
        assertEquals(539, decoded.taskBlocks().size());
        assertEquals(payload.taskBlocks(), decoded.taskBlocks());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void emptyScanClearsAllPoints() {
        var empty = new ScanAllTaskPointsPayload(new HashMap<>());
        ScanAllTaskPointsPayload.CODEC.encode(buffer, empty);
        assertEquals(1, buffer.readableBytes());
        assertEquals(empty, ScanAllTaskPointsPayload.CODEC.decode(buffer));
    }

    @Test
    void rejectsInvalidCountsBeforeAllocating() {
        for (int count : new int[]{-1, Integer.MAX_VALUE, 1}) {
            buffer.clear();
            buffer.writeVarInt(count);
            buffer.writeBlockPos(BlockPos.ZERO);
            assertThrows(DecoderException.class, () -> ScanAllTaskPointsPayload.CODEC.decode(buffer));
        }
    }
}
