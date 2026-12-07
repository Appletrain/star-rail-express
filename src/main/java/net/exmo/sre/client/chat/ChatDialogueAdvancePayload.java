// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.client.chat;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public record ChatDialogueAdvancePayload(String dialogueId, int lineIndex, int choiceIndex, int focusEntityId
) implements CustomPacketPayload {
    public static final Type<ChatDialogueAdvancePayload> ID =
            new Type<>(SRE.id("chat_dialogue_advance"));
    public static final StreamCodec<FriendlyByteBuf, ChatDialogueAdvancePayload> CODEC =
            CustomPacketPayload.codec(ChatDialogueAdvancePayload::write, ChatDialogueAdvancePayload::read);
    private void write(FriendlyByteBuf buf) {
        buf.writeUtf(dialogueId);
        buf.writeInt(lineIndex);
        buf.writeInt(choiceIndex);
        buf.writeInt(focusEntityId);
    }
    private static ChatDialogueAdvancePayload read(FriendlyByteBuf buf) {
        return new ChatDialogueAdvancePayload(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt());
    }
    public static ChatDialogueAdvancePayload advance(String dialogueId, int lineIndex) {
        return new ChatDialogueAdvancePayload(dialogueId, lineIndex, -1, -1);
    }
    public static ChatDialogueAdvancePayload select(String dialogueId, int lineIndex, int choiceIndex, int focusEntityId) {
        return new ChatDialogueAdvancePayload(dialogueId, lineIndex, choiceIndex, focusEntityId);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
