// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
public class ConspiracyPageItem extends Item {
    public static Runnable openScreenCallback = null;
    public ConspiracyPageItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!GameUtils.isPlayerAliveAndSurvival(user)) { return InteractionResultHolder.fail(stack); }
        if (world.isClientSide()) {
            if (openScreenCallback != null) { openScreenCallback.run(); }
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide());
    }
}
