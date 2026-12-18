// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.index.TMMItems;
import org.agmas.noellesroles.content.item.CourierMailItem;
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
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.PigeonEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;
public record CourierMailSendC2SPacket(boolean mainHand, UUID targetUuid, byte[] message, int effect, int itemSlot) implements CustomPacketPayload {
    public static final Type<CourierMailSendC2SPacket> TYPE = new Type<>(Noellesroles.id("courier_mail_send"));
    public static final StreamCodec<FriendlyByteBuf, CourierMailSendC2SPacket> STREAM_CODEC = StreamCodec.ofMember(
            CourierMailSendC2SPacket::write, CourierMailSendC2SPacket::new);
    private CourierMailSendC2SPacket(FriendlyByteBuf buf) {
        this(buf.readBoolean(), buf.readUUID(), buf.readByteArray(4096), buf.readInt(), buf.readInt());
    }
    private void write(FriendlyByteBuf buf) {
        buf.writeBoolean(mainHand);
        buf.writeUUID(targetUuid);
        buf.writeByteArray(message);
        buf.writeInt(effect);
        buf.writeInt(itemSlot);
    }
    @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(CourierMailSendC2SPacket p, ServerPlayNetworking.Context ctx) {
        if (RoleCatalogBridgeSpi.isBlocked(ctx.player(), p.targetUuid(), Noellesroles.id("courier"))) return;
        ServerPlayer player = ctx.player();
        if (!io.wifi.starrailexpress.network.ServerPacketPreconditions.canCombatAction(player, true)) return;
        if (p.targetUuid == null) return;
        if (player.getCooldowns().isOnCooldown(ModItems.COURIER_MAIL)) return;
        net.minecraft.world.InteractionHand hand = p.mainHand ? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND;
        ItemStack mailStack = player.getItemInHand(hand);
        if (!mailStack.is(ModItems.COURIER_MAIL) || !org.agmas.noellesroles.content.item.CourierMailData.getSender(mailStack).isEmpty()
                || org.agmas.noellesroles.content.item.CourierMailData.isReply(mailStack)) return;
        if (p.effect < 0 || p.effect > 3) return;
        int invSize = player.getInventory().items.size();
        if (p.itemSlot >= invSize || p.itemSlot < -1) return;
        if (p.mainHand && p.itemSlot == player.getInventory().selected) return;
        ServerLevel level = player.serverLevel();
        ServerPlayer target = level.getServer().getPlayerList().getPlayer(p.targetUuid);
        if (target == null || target.level() != level) return;
        if (target.getUUID().equals(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.noellesroles.courier.self_send"), true);
            return;
        }
        if (target.isSpectator() || target.isCreative()
                || !io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.courier.target_dead"), true);
            return;
        }
        if (target.getInventory().getFreeSlot() < 0) {
            player.displayClientMessage(Component.translatable("message.noellesroles.courier.target_full"), true);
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
        int cost = 0;
        if (p.message.length > 0) cost += 50;
        if (p.effect > 0) cost += 50;
        if (p.itemSlot >= 0) cost += 75;
        var shop = player.getComponent(SREPlayerShopComponent.KEY);
        if (shop == null || shop.balance < cost) {
            int missing = shop == null ? cost : cost - shop.balance;
            player.displayClientMessage(Component.translatable("message.noellesroles.courier.insufficient_coins", missing), true);
            return;
        }
        shop.award(-cost, LedgerCategory.MODIFIER_EFFECT);
        player.getCooldowns().addCooldown(ModItems.COURIER_MAIL, 120 * 20);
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
        pigeon.setTargetPlayer(target, player, p.message, p.effect, attachmentTag, false, cost);
        level.addFreshEntity(pigeon);
        level.playSound(null, player.blockPosition(), SoundEvents.PARROT_AMBIENT, SoundSource.MASTER, 1.0F, 1.0F);
    }
}
