// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
public record SecurityCameraModePayload(boolean enable, BlockPos cameraPos, float yaw) implements CustomPacketPayload {
    public static final Type<SecurityCameraModePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "security_camera_mode"));
    public static final StreamCodec<FriendlyByteBuf, SecurityCameraModePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, SecurityCameraModePayload::enable, BlockPos.STREAM_CODEC, SecurityCameraModePayload::cameraPos,
            ByteBufCodecs.FLOAT, SecurityCameraModePayload::yaw, SecurityCameraModePayload::new
    );
    @Override public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return ID; }
    @Environment(EnvType.CLIENT)
    public static class ClientReceiver implements ClientPlayNetworking.PlayPayloadHandler<SecurityCameraModePayload>  {
        @Override public void receive(SecurityCameraModePayload payload, ClientPlayNetworking.Context context) {
            context.client().execute(() -> {
                if (payload.enable()) {
                    SecurityMonitorBlock.setCurrentCameraPos(payload.cameraPos());
                    SecurityMonitorBlock.setSecurityMode(true);
                    SecurityMonitorBlock.currentYaw = payload.yaw();
                    Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK);
                } else {
                    SecurityMonitorBlock.setSecurityMode(false);
                    Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
                    SecurityMonitorBlock.setCurrentCameraPos(null);
                    SecurityMonitorBlock.currentYaw = 0.0f;
                }
            });
        }
    }
    public static class ServerReceiver {
    }
}
