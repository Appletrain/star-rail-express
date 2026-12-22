// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.contract.combat.WeaponUsePredicates;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
public class FakeKnifeItem extends KnifeItem {
    public FakeKnifeItem(Item.Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        user.startUsingItem(hand);
        if (!world.isClientSide && WeaponUsePredicates.PLAY_KNIFE_PREPARE.invoker().allow(user, itemStack)) {
            world.playSound(null, user.getX(), user.getY(), user.getZ(),
                    TMMSounds.ITEM_KNIFE_PREPARE, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        return InteractionResultHolder.consume(itemStack);
    }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPEAR; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
    }
}
