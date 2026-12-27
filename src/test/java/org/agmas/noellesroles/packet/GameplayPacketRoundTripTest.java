// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.wifi.starrailexpress.content.vote.network.VoteCastC2SPacket;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GameplayPacketRoundTripTest {
    @Test void skinSetSingleClearAndGlobalClearAreDistinct() {
        var subject = UUID.randomUUID();
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);
        try {
            for (var packet : List.of(new SkincrawlerSkinS2CPacket(subject, UUID.randomUUID()),
                    new SkincrawlerSkinS2CPacket(subject, null), new SkincrawlerSkinS2CPacket(null, null))) {
                SkincrawlerSkinS2CPacket.CODEC.encode(buf, packet);
                assertEquals(packet, SkincrawlerSkinS2CPacket.CODEC.decode(buf));
                assertEquals(0, buf.readableBytes());
            }
        } finally {
            buf.release();
        }
    }

    @Test void voteRejectsOutOfRangeOrTruncatedCount() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);
        try {
            for (int count : new int[]{-1, 2, 1025, Integer.MAX_VALUE}) {
                buf.clear();
                buf.writeVarInt(count);
                buf.writeVarInt(0);
                assertThrows(DecoderException.class, () -> VoteCastC2SPacket.CODEC.decode(buf));
            }
            buf.clear();
            var packet = new VoteCastC2SPacket(List.of(1, 3));
            VoteCastC2SPacket.CODEC.encode(buf, packet);
            assertEquals(packet, VoteCastC2SPacket.CODEC.decode(buf));
        } finally {
            buf.release();
        }
    }
}
