// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.CoinOperationApi;
import io.wifi.starrailexpress.api.CoinOperationApi.Operation;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import java.util.List;
public class PassbookItem extends Item {
    private static final String TAG_BALANCE = "balance";
    private static final int MAX_STORED_BALANCE = 300;
    public PassbookItem(Properties properties) { super(properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack itemStack = player.getItemInHand(hand);
        if (!world.isClientSide) {
            if (!(player instanceof ServerPlayer serverPlayer)) { return InteractionResultHolder.pass(itemStack); }
            int storedBalance = getStoredBalance(itemStack);
            if (storedBalance > 0) {
                withdrawMoney(serverPlayer, itemStack, storedBalance, hand);
            } else { depositMoney(serverPlayer, itemStack); }
            world.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        return InteractionResultHolder.success(itemStack);
    }
    private void depositMoney(ServerPlayer player, ItemStack itemStack) {
        if (CoinOperationApi.isBlocked(Operation.DEPOSIT, player, player)) return;
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        int balance = shopComponent.balance;
        if (balance <= 0) {
            player.displayClientMessage(Component.translatable("message.noellesroles.passbook.no_money_to_deposit")
                            .withStyle(ChatFormatting.RED), true);
            return;
        }
        int depositAmount = Math.min(balance, MAX_STORED_BALANCE);
        depositAmount = -shopComponent.mutateBalance(-depositAmount, LedgerCategory.BANK_PASSBOOK_TRANSFER,
                org.agmas.noellesroles.Noellesroles.id("passbook"), null);
        if (depositAmount <= 0) return;
        setStoredBalance(itemStack, depositAmount);
        player.displayClientMessage(Component.translatable("message.noellesroles.passbook.deposited", depositAmount)
                        .withStyle(ChatFormatting.GOLD), true);
    }
    private void withdrawMoney(ServerPlayer player, ItemStack itemStack, int balance, InteractionHand hand) {
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        int withdrawn = shopComponent.mutateBalance(balance, LedgerCategory.BANK_PASSBOOK_TRANSFER,
                org.agmas.noellesroles.Noellesroles.id("passbook"), null);
        if (withdrawn <= 0) return;
        player.displayClientMessage(Component.translatable("message.noellesroles.passbook.withdrawn", withdrawn)
                        .withStyle(ChatFormatting.GREEN), true);
        if (withdrawn < balance) setStoredBalance(itemStack, balance - withdrawn);
        else player.setItemInHand(hand, ItemStack.EMPTY);
        CoinOperationApi.AFTER_WITHDRAWAL.invoker().afterWithdrawal(player, withdrawn);
    }
    private static int getStoredBalance(ItemStack stack) {
        CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        return tag.getInt(TAG_BALANCE);
    }
    private static void setStoredBalance(ItemStack stack, int balance) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_BALANCE, balance);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        int balance = getStoredBalance(stack);
        if (balance > 0) {
            tooltip.add(Component.translatable("item.noellesroles.passbook.balance", balance).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("item.noellesroles.passbook.tooltip.withdraw").withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable("item.noellesroles.passbook.tooltip.empty").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("item.noellesroles.passbook.tooltip.deposit").withStyle(ChatFormatting.AQUA));
        }
        super.appendHoverText(stack, context, tooltip, type);
    }
}
