// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;

import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanMoveInTimeStopPacketSafetyTest {

    @Test
    void packetDefensivelyCopiesAndIsolatesMutableSourceList() {
        List<UUID> mutable = new ArrayList<>();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        mutable.add(p1);
        mutable.add(p2);

        CanMoveInTimeStopS2CPacket packet = new CanMoveInTimeStopS2CPacket(mutable, 100);

        // Clearing/mutating the source list (like TimeStopEffect.canMovePlayers.clear()) must not affect the packet
        mutable.clear();
        mutable.add(UUID.randomUUID());

        assertEquals(List.of(p1, p2), packet.uuids());
        assertThrows(UnsupportedOperationException.class, () -> packet.uuids().add(UUID.randomUUID()));

        // Null list normalizes cleanly to empty immutable list
        CanMoveInTimeStopS2CPacket empty = new CanMoveInTimeStopS2CPacket(null, 20);
        assertTrue(empty.uuids().isEmpty());

        // Encode/decode roundtrip succeeds cleanly
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);
        try {
            CanMoveInTimeStopS2CPacket.CODEC.encode(buf, packet);
            CanMoveInTimeStopS2CPacket decoded = CanMoveInTimeStopS2CPacket.CODEC.decode(buf);
            assertEquals(packet.uuids(), decoded.uuids());
            assertEquals(packet.times(), decoded.times());
        } finally {
            buf.release();
        }
    }
}
