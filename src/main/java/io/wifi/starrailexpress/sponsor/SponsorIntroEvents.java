// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.sponsor;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.packet.OpenIntroPayload;
public final class SponsorIntroEvents {
    private SponsorIntroEvents() {
    }
    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (isSponsorIntro(stack)) {
                if (!world.isClientSide() && player instanceof ServerPlayer sp) {
                    ServerPlayNetworking.send(sp, new OpenIntroPayload());
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (isSponsorIntro(stack)) {
                if (!world.isClientSide() && player instanceof ServerPlayer sp) {
                    ServerPlayNetworking.send(sp, new OpenIntroPayload());
                }
                return InteractionResultHolder.success(stack);
            }
            return InteractionResultHolder.pass(stack);
        });
    }
    private static boolean isSponsorIntro(ItemStack stack) { return stack.has(SREDataComponentTypes.SPONSOR_INTRO); }
}
