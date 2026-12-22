// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Silent UI-initiated toggle for next-round participation.
 *
 * <p>Unlike {@code /tmm:participate}, clicking the ticket/inventory toggle already provides
 * direct visual + audio feedback, so lobby toggles emit no chat spam. When toggled mid-match,
 * a single ActionBar notice clarifies that the change takes effect next round.
 */
public record ToggleParticipationC2SPayload() implements CustomPacketPayload {
    public static final ToggleParticipationC2SPayload INSTANCE = new ToggleParticipationC2SPayload();
    public static final Type<ToggleParticipationC2SPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "toggle_participation")
    );
    public static final StreamCodec<FriendlyByteBuf, ToggleParticipationC2SPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static final class ServerReceiver implements ServerPlayNetworking.PlayPayloadHandler<ToggleParticipationC2SPayload> {
        @Override
        public void receive(ToggleParticipationC2SPayload payload, ServerPlayNetworking.Context context) {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (player == null || player.hasDisconnected()) {
                    return;
                }
                ParticipationComponent.KEY.get(player.level()).toggleParticipating(player);
                if (SREGameWorldComponent.KEY.get(player.level()).isRunning()) {
                    player.displayClientMessage(Component.translatable("commands.sre.participation.next_round"), true);
                }
            });
        }
    }
}
