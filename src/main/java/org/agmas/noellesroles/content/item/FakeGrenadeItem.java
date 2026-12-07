// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.item.GrenadeItem;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
public class FakeGrenadeItem extends GrenadeItem {
    public static final int MAX_CHARGE_TIME = 20;
    public FakeGrenadeItem(Properties properties) { super(properties); }
    @Override
    public InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, @NotNull InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(itemStack);
    }
    @Override public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (!world.isClientSide) {
            if (user instanceof Player player && player.getCooldowns().isOnCooldown(stack.getItem())) { return; }
            if (user instanceof Player player) { player.getCooldowns().addCooldown(stack.getItem(), 25 * 20); }
            int chargeTime = this.getUseDuration(stack, user) - remainingUseTicks;
            chargeTime = Math.max(0, Math.min(chargeTime, MAX_CHARGE_TIME));
            world.playSound(null, user.getX(), user.getY(), user.getZ(), TMMSounds.ITEM_GRENADE_THROW, SoundSource.NEUTRAL,
                    0.5F, 1F + (world.random.nextFloat() - .5f) / 10f);
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(user.getUUID(), BuiltInRegistries.ITEM.getKey(this));
            }
        }
    }
    @Override public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity user) { return 72000; }
    @Override public UseAnim getUseAnimation(@NotNull ItemStack stack) { return UseAnim.BOW; }
}
