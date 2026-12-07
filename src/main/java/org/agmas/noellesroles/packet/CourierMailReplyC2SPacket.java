// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import io.wifi.starrailexpress.index.TMMItems;
import org.agmas.noellesroles.content.item.CourierMailItem;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.PigeonEntity;
import org.agmas.noellesroles.content.item.CourierMailData;
import org.agmas.noellesroles.init.ModEntities;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
public record CourierMailReplyC2SPacket(boolean mainHand, byte[] message, int itemSlot) implements CustomPacketPayload {
    public static final Type<CourierMailReplyC2SPacket> TYPE = new Type<>(Noellesroles.id("courier_mail_reply"));
    public static final StreamCodec<FriendlyByteBuf, CourierMailReplyC2SPacket> STREAM_CODEC = StreamCodec.ofMember(
            CourierMailReplyC2SPacket::write, CourierMailReplyC2SPacket::new);
    private CourierMailReplyC2SPacket(FriendlyByteBuf buf) { this(buf.readBoolean(), buf.readByteArray(4096), buf.readInt()); }
    private void write(FriendlyByteBuf buf) { buf.writeBoolean(mainHand); buf.writeByteArray(message); buf.writeInt(itemSlot); }
    @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(CourierMailReplyC2SPacket p, ServerPlayNetworking.Context ctx) {
        ServerPlayer player = ctx.player();
        if (!io.wifi.starrailexpress.network.ServerPacketPreconditions.canCombatAction(player, true)) return;
        int invSize = player.getInventory().items.size();
        if (p.itemSlot >= invSize || p.itemSlot < -1) return;
        if (p.mainHand && p.itemSlot == player.getInventory().selected) return;
        ServerLevel level = player.serverLevel();
        ItemStack stack = player.getItemInHand(p.mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        if (!stack.is(ModItems.COURIER_MAIL) || CourierMailData.isReply(stack)) return;
        String sender = CourierMailData.getSender(stack);
        if (sender.isEmpty() || sender.equals("Reply")) return;
        ServerPlayer courier = null;
        try { courier = level.getServer().getPlayerList().getPlayer(java.util.UUID.fromString(sender)); }
        catch (Exception ignored) {}
        if (courier == null || courier.level() != level || !courier.isAlive()
                || courier.isSpectator() || courier.isCreative()) {
            player.getItemInHand(p.mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND).shrink(1);
            player.displayClientMessage(Component.translatable("message.noellesroles.courier.courier_dead"), true);
            return;
        }
        if (courier.getInventory().getFreeSlot() < 0) {
            player.displayClientMessage(Component.translatable("message.noellesroles.courier.reply_fail"), true);
            return;
        }
        if (p.itemSlot >= 0) {
            ItemStack attach = player.getInventory().getItem(p.itemSlot);
            if (!attach.isEmpty()) {
                if (attach.getItem() == TMMItems.DERRINGER) {
                    player.displayClientMessage(Component.translatable("message.noellesroles.courier.derringer_banned"), true);
                    return;
                }
                if (attach.getItem() instanceof CourierMailItem) {
                    player.displayClientMessage(Component.translatable("message.noellesroles.courier.attachment_banned"), true);
                    return;
                }
                if (attach.is(ModItems.BOMB)) {
                    player.displayClientMessage(Component.translatable("message.noellesroles.courier.attachment_banned"), true);
                    return;
                }
            }
        }
        @Nullable CompoundTag attachmentTag = null;
        if (p.itemSlot >= 0) {
            ItemStack slotStack = player.getInventory().getItem(p.itemSlot);
            if (!slotStack.isEmpty()) {
                ItemStack copy = slotStack.copyWithCount(1);
                Tag saved = copy.save(level.registryAccess());
                if (saved instanceof CompoundTag ct) { attachmentTag = ct; }
                slotStack.shrink(1);
            }
        }
        PigeonEntity pigeon = new PigeonEntity(ModEntities.PIGEON, level);
        pigeon.setPos(player.getX(), player.getY() + 2.2, player.getZ());
        pigeon.setTargetPlayer(courier, player, p.message, 0, attachmentTag, true, 0);
        level.addFreshEntity(pigeon);
        player.getItemInHand(p.mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND).shrink(1);
        level.playSound(null, player.blockPosition(), SoundEvents.PARROT_AMBIENT, SoundSource.MASTER, 1.0F, 1.0F);
    }
}
