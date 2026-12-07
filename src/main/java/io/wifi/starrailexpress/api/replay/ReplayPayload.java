// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.replay;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;
public record ReplayPayload(GameReplay replay) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ReplayPayload> ID = new CustomPacketPayload.Type<>(SRE.id("replay"));
    public static final StreamCodec<FriendlyByteBuf, ReplayPayload> CODEC = StreamCodec.ofMember(ReplayPayload::write,
            ReplayPayload::new);
    private ReplayPayload(FriendlyByteBuf buf) { this(readReplay(buf)); }
    private void write(FriendlyByteBuf buf) {
    }
    @Override public @NotNull Type<? extends CustomPacketPayload> type() { return ID; }
    private static GameReplay readReplay(FriendlyByteBuf buf) { return null; }
}
