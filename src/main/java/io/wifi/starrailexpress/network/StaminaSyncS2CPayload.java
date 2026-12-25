// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 服务端到客户端的事件驱动体力与力竭状态同步包（仅在显式改体或力竭态切换时发送，零每 tick 发包）。
 */
public record StaminaSyncS2CPayload(float stamina, boolean exhausted) implements CustomPacketPayload {
    public static final Type<StaminaSyncS2CPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "stamina_sync"));
    public static final StreamCodec<FriendlyByteBuf, StaminaSyncS2CPayload> CODEC = StreamCodec.ofMember(
            StaminaSyncS2CPayload::encode, StaminaSyncS2CPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeFloat(this.stamina);
        buf.writeBoolean(this.exhausted);
    }

    public static StaminaSyncS2CPayload decode(FriendlyByteBuf buf) {
        float stamina = buf.readFloat();
        boolean exhausted = buf.readBoolean();
        return new StaminaSyncS2CPayload(stamina, exhausted);
    }
}
