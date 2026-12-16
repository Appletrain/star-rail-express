// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.gamemode;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RoleDraftSelectC2SPayload(String modePath, String roleId) implements CustomPacketPayload {
    public static final Type<RoleDraftSelectC2SPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "role_draft_select"));
    public static final StreamCodec<FriendlyByteBuf, RoleDraftSelectC2SPayload> CODEC =
            CustomPacketPayload.codec(RoleDraftSelectC2SPayload::write, RoleDraftSelectC2SPayload::read);

    private static RoleDraftSelectC2SPayload read(FriendlyByteBuf buf) {
        return new RoleDraftSelectC2SPayload(buf.readUtf(64), buf.readUtf(128));
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(modePath == null ? "" : modePath, 64);
        buf.writeUtf(roleId == null ? "" : roleId, 128);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
