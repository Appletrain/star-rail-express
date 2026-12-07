// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop.network;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public record ShopPriceRequestC2SPayload(String hash) implements CustomPacketPayload {
    public static final Type<ShopPriceRequestC2SPayload> TYPE = new Type<>(SRE.id("shop_price_request"));
    public static final StreamCodec<FriendlyByteBuf, ShopPriceRequestC2SPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ShopPriceRequestC2SPayload::hash, ShopPriceRequestC2SPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
