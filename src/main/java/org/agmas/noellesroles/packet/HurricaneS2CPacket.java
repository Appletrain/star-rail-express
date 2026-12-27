// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;

import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.ByteBufOutputStream;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.io.UncheckedIOException;

public record HurricaneS2CPacket(HurricaneBurst burst) implements CustomPacketPayload {
    public static final Type<HurricaneS2CPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath("noellesroles", "hurricane_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HurricaneS2CPacket> CODEC =
            StreamCodec.of((buf, packet) -> {
                try { packet.burst.write(new ByteBufOutputStream(buf)); }
                catch (IOException e) { throw new UncheckedIOException(e); }
            }, buf -> {
                try { return new HurricaneS2CPacket(HurricaneBurst.read(new ByteBufInputStream(buf))); }
                catch (IOException e) { throw new UncheckedIOException(e); }
            });

    @Override public Type<HurricaneS2CPacket> type() { return ID; }
}
