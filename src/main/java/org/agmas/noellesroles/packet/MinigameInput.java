// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

public record MinigameInput(long seed, boolean start, int[] steps) implements CustomPacketPayload {
    public static final int LIMIT = 2048;
    public static final Type<MinigameInput> ID = new Type<>(Noellesroles.id("minigame_input"));
    public static final StreamCodec<FriendlyByteBuf, MinigameInput> CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeLong(p.seed); buf.writeBoolean(p.start); buf.writeVarIntArray(p.steps); },
            buf -> new MinigameInput(buf.readLong(), buf.readBoolean(), buf.readVarIntArray(LIMIT)));
    @Override public Type<MinigameInput> type() { return ID; }
}
