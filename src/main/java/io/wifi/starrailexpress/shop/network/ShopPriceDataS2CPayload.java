// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop.network;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public record ShopPriceDataS2CPayload(String hash, byte[] data) implements CustomPacketPayload {
    public static final Type<ShopPriceDataS2CPayload> TYPE = new Type<>(SRE.id("shop_price_data"));
    public static final StreamCodec<FriendlyByteBuf, ShopPriceDataS2CPayload> CODEC = StreamCodec.ofMember(
            ShopPriceDataS2CPayload::write, ShopPriceDataS2CPayload::read);
    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(hash);
        buf.writeByteArray(data);
    }
    public static ShopPriceDataS2CPayload read(FriendlyByteBuf buf) {
        return new ShopPriceDataS2CPayload(buf.readUtf(), buf.readByteArray());
    }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
