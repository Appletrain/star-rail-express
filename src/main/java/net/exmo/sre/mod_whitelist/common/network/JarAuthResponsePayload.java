// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.common.network;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import static io.wifi.starrailexpress.SRE.MOD_ID;
public record JarAuthResponsePayload(boolean hasKey, String response, String version)
        implements CustomPacketPayload {
    public static final Type<JarAuthResponsePayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "jar_auth_response"));
    public static final StreamCodec<FriendlyByteBuf, JarAuthResponsePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, JarAuthResponsePayload::hasKey, ByteBufCodecs.STRING_UTF8, JarAuthResponsePayload::response,
            ByteBufCodecs.STRING_UTF8, JarAuthResponsePayload::version, JarAuthResponsePayload::new);
    @Override public Type<JarAuthResponsePayload> type() { return ID; }
}
