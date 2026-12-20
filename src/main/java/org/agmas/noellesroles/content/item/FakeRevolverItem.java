// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.content.item.RevolverItem;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.gunfx.GunTracers;
import org.jetbrains.annotations.NotNull;
public class FakeRevolverItem extends RevolverItem {
    public FakeRevolverItem(Properties settings) { super(settings); }
    public InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, InteractionHand hand) {
        if (hand == InteractionHand.OFF_HAND)
            return InteractionResultHolder.pass(user.getItemInHand(hand));
        if (user.getItemInHand(hand).getDamageValue() < user.getItemInHand(hand).getMaxDamage()) {
            if (world.isClientSide) {
                handleClientUse(user);
            } else if (user instanceof ServerPlayer shooter) {
                GunTracers.broadcastFake(shooter);
                world.playSound(null, user.getX(), user.getEyeY(), user.getZ(),
                        TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5.0F, 1.0F);
                user.getItemInHand(hand).hurtAndBreak(1, user, EquipmentSlot.MAINHAND);
            }
        }
        return InteractionResultHolder.consume(user.getItemInHand(hand));
    }
    @Environment(EnvType.CLIENT)
    private static void handleClientUse(Player user) {
        user.setXRot(user.getXRot() - 4.0F);
        spawnHandParticle();
    }
}
