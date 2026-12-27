// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.packet.PostmanC2SPacket;
import org.agmas.noellesroles.utils.PlayerAim;

public class DeliveryBoxItem extends Item {
    public static final double RANGE = 6.0D;
    public static final int COOLDOWN_TICKS = 60;

    public DeliveryBoxItem(Properties settings) { super(settings); }

    @Override public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity,
                                                             InteractionHand hand) {
        if (!(entity instanceof Player target) || target == user) return InteractionResult.PASS;
        if (user.level().isClientSide) requestDelivery(user, target);
        return InteractionResult.sidedSuccess(user.level().isClientSide);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        // Outside vanilla entity reach, ordinary item use handles the rest of the six-block range.
        if (level.isClientSide) requestDelivery(user, PlayerAim.find(user, RANGE, user::hasLineOfSight));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Environment(EnvType.CLIENT)
    private void requestDelivery(Player user, Player target) {
        if (user.getCooldowns().isOnCooldown(this)) return;
        if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
            user.displayClientMessage(Component.translatable("message.noellesroles.postman.no_target")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        ClientPlayNetworking.send(new PostmanC2SPacket(PostmanC2SPacket.Action.OPEN_DELIVERY, target.getUUID()));
    }
}
