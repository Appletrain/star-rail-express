// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModEffects;
public class DisguiseItem extends Item {
    public static final int DISGUISE_DURATION_TICKS = 30 * 20;
    private final int variantIndex;
    public DisguiseItem(Properties properties, int variantIndex) {
        super(properties);
        this.variantIndex = variantIndex;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand interactionHand) {
        ItemStack itemStack = player.getItemInHand(interactionHand);
        if (!level.isClientSide) {
            player.addEffect(new MobEffectInstance(ModEffects.DISGUISE, DISGUISE_DURATION_TICKS, variantIndex, false, false, true
            ));
            io.wifi.starrailexpress.SRE.REPLAY_MANAGER.recordDisguise(player.getUUID());
            itemStack.consume(1, player);
        }
        player.swing(interactionHand, true);
        return InteractionResultHolder.sidedSuccess(itemStack, level.isClientSide());
    }
}
