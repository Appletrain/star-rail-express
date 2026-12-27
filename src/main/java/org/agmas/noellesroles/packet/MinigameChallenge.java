// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

public record MinigameChallenge(long seed, Kind kind, BlockPos pos, float resistance) implements CustomPacketPayload {
    public enum Kind { EXAM, FORCED, COOK, LOCK, FORGE, REACTOR, VALVE, DEBRIS }
    public static final Type<MinigameChallenge> ID = new Type<>(Noellesroles.id("minigame_challenge"));
    public static final StreamCodec<FriendlyByteBuf, MinigameChallenge> CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeLong(p.seed); buf.writeEnum(p.kind); buf.writeBlockPos(p.pos); buf.writeFloat(p.resistance); },
            buf -> new MinigameChallenge(buf.readLong(), buf.readEnum(Kind.class), buf.readBlockPos(), buf.readFloat()));
    @Override public Type<MinigameChallenge> type() { return ID; }
}
