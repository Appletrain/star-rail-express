// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop.network;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public record ShopPriceHandshakeS2CPayload(String hash) implements CustomPacketPayload {
    public static final Type<ShopPriceHandshakeS2CPayload> TYPE = new Type<>(SRE.id("shop_price_handshake"));
    public static final StreamCodec<FriendlyByteBuf, ShopPriceHandshakeS2CPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ShopPriceHandshakeS2CPayload::hash, ShopPriceHandshakeS2CPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
