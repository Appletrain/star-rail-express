// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.content.item.CocktailItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
public class ShisiyeItem extends CocktailItem {
    public ShisiyeItem(Properties settings) { super(settings); }
    @Override public ItemStack finishUsingItem(ItemStack stack, Level world, LivingEntity user) {
        stack = super.finishUsingItem(stack, world, user);
        if (user instanceof ServerPlayer) {
            user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 20, 9, false, true, true
            ));
        }
        return stack;
    }
}
