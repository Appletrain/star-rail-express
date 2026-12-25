// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeBat;
import io.wifi.starrailexpress.contract.client.PlayerPoseRenderRegistry;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerRenderer.class)
public abstract class SrePlayerRenderAdapterMixin {
    @Inject(method = "getArmPose", at = @At("TAIL"), cancellable = true)
    private static void tmm$customArmPose(@NotNull AbstractClientPlayer player,
            @NotNull InteractionHand hand, CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
        ItemStack heldStack = player.getItemInHand(hand);
        if (heldStack.is(TMMItemTags.HELD_LIKE_BAT_ITEMS) || heldStack.getItem() instanceof HeldLikeBat) {
            cir.setReturnValue(HumanoidModel.ArmPose.CROSSBOW_CHARGE);
        }
        cir.setReturnValue(PlayerPoseRenderRegistry.ARM_POSE.invoker().resolve(player, hand, cir.getReturnValue()));
    }
    @ModifyExpressionValue(method = "getArmPose", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack tmm$changeNoteAndPsychosisItemsArmPos(@NotNull ItemStack original,
            @NotNull AbstractClientPlayer player,
            @NotNull InteractionHand hand) {
        boolean showDefibrillatorChargingPose = player.isUsingItem()
                && player.getUsedItemHand() == hand
                && original.getItem() instanceof org.agmas.noellesroles.content.item.DefibrillatorItem;
        if (hand.equals(InteractionHand.MAIN_HAND)) {
            if (!showDefibrillatorChargingPose) {
                for (var i : TMMItems.INVISIBLE_ITEMS) {
                    if (i != null && original.is(i)) { return ItemStack.EMPTY; }
                }
            }
            var eventRes = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, original, true);
            if (eventRes != null) { return eventRes; }
            if (SREClient.moodComponent != null && SREClient.moodComponent.isLowerThanMid() && !player.isInvisible()) {
                HashMap<UUID, ItemStack> psychosisItems = SREClient.moodComponent.getPsychosisItems();
                UUID uuid = player.getUUID();
                if (psychosisItems.containsKey(uuid)) { return psychosisItems.get(uuid); }
            }
        } else {
            if (!showDefibrillatorChargingPose) {
                for (var i : TMMItems.INVISIBLE_ITEMS) {
                    if (i != null && original.is(i)) { return ItemStack.EMPTY; }
                }
            }
            var eventRes = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, original, false);
            if (eventRes != null) { return eventRes; }
        }
        return original;
    }


    @WrapMethod(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V")
    protected void tmm$disableNameTags(AbstractClientPlayer abstractClientPlayerEntity, Component text,
            PoseStack matrixStack, MultiBufferSource vertexConsumerProvider, int i, float f, Operation<Void> original) {
        if (SREClient.isInLobby) { original.call(abstractClientPlayerEntity, text, matrixStack, vertexConsumerProvider, i, f); }
    }

    @Inject(method = "getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true)
    private void sre$texture(AbstractClientPlayer player, CallbackInfoReturnable<ResourceLocation> cir) {
        var texture = RoleViewRules.get().texture(player);
        if (texture != null) cir.setReturnValue(texture);
    }

    @ModifyExpressionValue(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/PlayerSkin;texture()Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation sre$handTexture(ResourceLocation original) {
        return RoleViewRules.get().handTexture(original);
    }

    @WrapOperation(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getSkin()Lnet/minecraft/client/resources/PlayerSkin;"))
    private PlayerSkin sre$handSkin(AbstractClientPlayer player, Operation<PlayerSkin> original) {
        var skin = RoleViewRules.get().handSkin(player);
        return skin == null ? original.call(player) : skin;
    }

    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void sre$drawPlayer(AbstractClientPlayer player, float yaw, float partialTick,
            PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (OnRenderRoleName.RENDER_MODEL.invoker().draw(player, yaw, partialTick, poses, buffers, light)
                || RoleViewRules.get().drawPlayer(player, yaw, partialTick, poses, buffers, light)) ci.cancel();
    }

    @WrapMethod(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V")
    private void sre$adjustBodyYaw(AbstractClientPlayer player, PoseStack pose, float age, float yaw,
            float partialTick, float scale, Operation<Void> original) {
        float adjusted = io.wifi.starrailexpress.contract.client.PlayerLayerEvents.BODY_YAW.invoker()
                .apply(player, yaw, partialTick);
        original.call(player, pose, age, adjusted, partialTick, scale);
    }
}
