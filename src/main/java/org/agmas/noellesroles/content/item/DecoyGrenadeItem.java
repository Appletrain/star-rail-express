// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.DecoyGrenadeEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.jetbrains.annotations.NotNull;
public class DecoyGrenadeItem extends Item {
    public DecoyGrenadeItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        world.playSound(null, user.getX(), user.getY(), user.getZ(), TMMSounds.ITEM_GRENADE_THROW, SoundSource.NEUTRAL,
                0.5F, 1F + (world.random.nextFloat() - .5f) / 10f);
        if (!world.isClientSide) {
            DecoyGrenadeEntity decoyGrenade = new DecoyGrenadeEntity(ModEntities.DECOY_GRENADE, world);
            decoyGrenade.setOwner(user);
            decoyGrenade.setPosRaw(user.getX(), user.getEyeY() - 0.1, user.getZ());
            decoyGrenade.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 0.5F, 1.0F);
            world.addFreshEntity(decoyGrenade);
        }
        user.awardStat(Stats.ITEM_USED.get(this));
        itemStack.consume(1, user);
        return InteractionResultHolder.sidedSuccess(itemStack, world.isClientSide());
    }
}
