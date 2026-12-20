// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.original;

import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import io.wifi.starrailexpress.shop.OfferKey;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Versioned separately from the index-only packet. The client price can only veto a stale order. */
public record StoreOfferBuyPayload(OfferKey key, int displayedPrice, UUID token) implements CustomPacketPayload {
    public static final Type<StoreOfferBuyPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(StarRailExpressID.MOD_ID, "store_buy_offer_v2"));
    public static final StreamCodec<FriendlyByteBuf, StoreOfferBuyPayload> CODEC = StreamCodec.of((buf, packet) -> {
        buf.writeUtf(packet.key.role().toString(), 256);
        buf.writeUtf(packet.key.id(), OfferKey.MAX_ID_LENGTH);
        buf.writeVarInt(packet.displayedPrice);
        buf.writeUUID(packet.token);
    }, buf -> new StoreOfferBuyPayload(new OfferKey(ResourceLocation.parse(buf.readUtf(256)),
            buf.readUtf(OfferKey.MAX_ID_LENGTH)), buf.readVarInt(), buf.readUUID()));

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }

    public static void receive(StoreOfferBuyPayload packet, ServerPlayNetworking.Context context) {
        if (!ServerPacketPreconditions.isInRunningMatchAlive(context.player())) return;
        SREPlayerShopComponent.KEY.get(context.player()).buyDisplayed(packet);
    }
}
