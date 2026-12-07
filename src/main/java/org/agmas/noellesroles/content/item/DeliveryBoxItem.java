// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.PostmanC2SPacket;
public class DeliveryBoxItem extends Item {
    public DeliveryBoxItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(user)) { return InteractionResultHolder.pass(stack); }
        if (!user.isCreative()) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
            if (gameWorld == null || !gameWorld.isRunning()) { return InteractionResultHolder.pass(stack); }
            if (user.hasEffect(ModEffects.SAFE_TIME) || user.hasEffect(ModEffects.USED_BANED)) {
                return InteractionResultHolder.fail(stack);
            }
        }
        if (user.getCooldowns().isOnCooldown(this)) { return InteractionResultHolder.fail(stack); }
        if (world.isClientSide) {
            return handleClientUse(user, stack);
        }
        user.getCooldowns().addCooldown(this, 60);
        return InteractionResultHolder.sidedSuccess(user.getItemInHand(hand), false);
    }
    @Environment(EnvType.CLIENT)
    private static InteractionResultHolder<ItemStack> handleClientUse(Player user, ItemStack stack) {
        Minecraft client = Minecraft.getInstance();
        HitResult hitResult = client.hitResult;
        if (hitResult != null && hitResult.getType() == HitResult.Type.ENTITY) {
            EntityHitResult entityHit = (EntityHitResult) hitResult;
            Entity target = entityHit.getEntity();
            if (target instanceof Player targetPlayer && !targetPlayer.equals(user)
                    && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
                ClientPlayNetworking.send(new PostmanC2SPacket(PostmanC2SPacket.Action.OPEN_DELIVERY, targetPlayer.getUUID()));
                return InteractionResultHolder.sidedSuccess(stack, true);
            }
        }
        user.displayClientMessage(Component.translatable("message.noellesroles.postman.no_target")
                .withStyle(ChatFormatting.RED), true);
        return InteractionResultHolder.fail(stack);
    }
    @Override public boolean isFoil(ItemStack stack) { return false; }
}
