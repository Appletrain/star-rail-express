// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.original;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;
public record StoreBuyPayload(int index) implements CustomPacketPayload {
    public static final Type<StoreBuyPayload> ID = new Type<>(SRE.id("storebuy"));
    public static final StreamCodec<FriendlyByteBuf, StoreBuyPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, StoreBuyPayload::index, StoreBuyPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<StoreBuyPayload> {
        @Override public void receive(@NotNull StoreBuyPayload payload, ServerPlayNetworking.@NotNull Context context) {
            if (!ServerPacketPreconditions.isInRunningMatchAlive(context.player())) return;
            // An index proves neither the displayed offer nor its price. Keep the codec for old clients.
            SREPlayerShopComponent.KEY.get(context.player()).rejectLegacyOrder();
        }
    }
}
