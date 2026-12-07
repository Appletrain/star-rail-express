// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.client.chat;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
public record OpenChatDialoguePayload(String dialogueJson, int targetEntityId
) implements CustomPacketPayload {
    public static final Type<OpenChatDialoguePayload> ID =
            new Type<>(SRE.id("open_chat_dialogue"));
    public static final StreamCodec<FriendlyByteBuf, OpenChatDialoguePayload> CODEC =
            CustomPacketPayload.codec(OpenChatDialoguePayload::write, OpenChatDialoguePayload::read);
    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(dialogueJson);
        buf.writeInt(targetEntityId);
    }
    private static OpenChatDialoguePayload read(FriendlyByteBuf buf) {
        return new OpenChatDialoguePayload(buf.readUtf(), buf.readInt());
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public static void sendToPlayer(ServerPlayer player, ChatDialogueData data, int targetEntityId) {
        if (data != null) {
            io.wifi.starrailexpress.network.ServerPacketPreconditions.openDialogueSession(player, data.id, targetEntityId);
        }
        String json = ChatDialogueData.GSON.toJson(data);
        ServerPlayNetworking.send(player, new OpenChatDialoguePayload(json, targetEntityId));
    }
}
