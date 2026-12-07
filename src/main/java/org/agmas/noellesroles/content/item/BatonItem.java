// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
public class BatonItem extends Item {
    public BatonItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        return InteractionResultHolder.pass(user.getItemInHand(hand));
    }
}
