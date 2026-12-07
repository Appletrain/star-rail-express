// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;
import java.util.function.BiFunction;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
public class NewspaperItem extends Item {
    public static BiFunction<ItemStack, InteractionHand, Boolean> runner = null;
    public NewspaperItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (world.isClientSide) {
            if (runner != null) {
                return runner.apply(stack, hand) ? InteractionResultHolder.success(stack)
                        : InteractionResultHolder.fail(stack);
            }
        }
        return InteractionResultHolder.success(stack);
    }
    @Override public void appendHoverText(ItemStack itemStack, TooltipContext tooltipContext, List<Component> list,
            TooltipFlag tooltipFlag) {
        if (itemStack.has(SREDataComponentTypes.WRITTEN_BOOK_CONTENT)) {
            var writtenContent = itemStack.get(SREDataComponentTypes.WRITTEN_BOOK_CONTENT);
            var author = writtenContent.author();
            var title = writtenContent.title().raw();
            String shortTitle = title;
            if (shortTitle.length() >= 20)
                shortTitle = shortTitle.substring(0, 18) + "...";
            list.add(Component.translatable("item.noellesroles.newspaper.title", shortTitle).withStyle(ChatFormatting.GRAY));
            list.add(Component.translatable("item.noellesroles.newspaper.author", author).withStyle(ChatFormatting.GRAY));
        } else if (itemStack.has(SREDataComponentTypes.WRITABLE_BOOK_CONTENT)) {
            list.add(Component.translatable("item.noellesroles.newspaper.lore.draft").withStyle(ChatFormatting.GRAY,
                    ChatFormatting.ITALIC));
        }
    }
}
