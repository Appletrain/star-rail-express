// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.camera;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
public record AdvancedCameraPayload(boolean clear, String json) implements CustomPacketPayload {
    public static final Type<AdvancedCameraPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "advanced_camera"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdvancedCameraPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, AdvancedCameraPayload::clear, ByteBufCodecs.STRING_UTF8, AdvancedCameraPayload::json,
            AdvancedCameraPayload::new);
    public static AdvancedCameraPayload play(String json) { return new AdvancedCameraPayload(false, json); }
    public static AdvancedCameraPayload clearPayload() { return new AdvancedCameraPayload(true, ""); }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
