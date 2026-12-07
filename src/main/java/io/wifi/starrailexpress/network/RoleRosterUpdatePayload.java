// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public record RoleRosterUpdatePayload(String action, String json) implements CustomPacketPayload {
    public static final Type<RoleRosterUpdatePayload> ID = new Type<>(SRE.id("role_roster_update"));
    public static final StreamCodec<FriendlyByteBuf, RoleRosterUpdatePayload> CODEC =
            CustomPacketPayload.codec(RoleRosterUpdatePayload::write, RoleRosterUpdatePayload::new);
    private RoleRosterUpdatePayload(FriendlyByteBuf buffer) { this(buffer.readUtf(32), buffer.readUtf(1_048_576)); }
    private void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(action, 32);
        buffer.writeUtf(json, 1_048_576);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
