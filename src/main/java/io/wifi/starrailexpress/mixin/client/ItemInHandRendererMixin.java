// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import net.minecraft.world.entity.HumanoidArm;
import io.wifi.starrailexpress.client.RoleClientAssets;
import io.wifi.starrailexpress.contract.client.PlayerPoseRenderRegistry;
import net.minecraft.world.InteractionHand;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Shadow protected abstract void renderPlayerArm(PoseStack pose, MultiBufferSource buffer,
            int light, float equippedProgress, float swingProgress, HumanoidArm side);
    @Shadow private ItemStack mainHandItem;
    @Shadow private ItemStack offHandItem;
    @Unique private ItemStack noellesroles$savedMain = null;
    @Unique private ItemStack noellesroles$savedOff = null;
    @WrapOperation(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack noellesroles$redirectMainhandTick(LocalPlayer player, Operation<ItemStack> original) { return noellesroles$resolveHand(player, true, original.call(player)); }
    @WrapOperation(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack noellesroles$redirectOffhandTick(LocalPlayer player, Operation<ItemStack> original) { return noellesroles$resolveHand(player, false, original.call(player)); }
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void noellesroles$preRender(float f, PoseStack poseStack, MultiBufferSource.BufferSource bufferSource,
            LocalPlayer localPlayer, int i, CallbackInfo ci) {
        if (AdvancedCameraDirector.shouldOverride() || io.wifi.starrailexpress.contract.client.PlayerDimensionsAndRenderApi.HIDE_HANDS.invoker().test(localPlayer)) {
            ci.cancel();
            return;
        }
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.renderHands(f, poseStack, bufferSource, i,
                    (poses, side, equip) -> renderPlayerArm(poses, bufferSource, i, equip, 0.0F, side))) {
                ci.cancel();
                return;
            }
        }
        PlayerPoseRenderRegistry.BEFORE_HANDS.invoker().render(f, poseStack, bufferSource, localPlayer, i);
        ItemStack resolvedMain = noellesroles$resolveHand(localPlayer, true, localPlayer.getMainHandItem());
        if (resolvedMain != mainHandItem) {
            noellesroles$savedMain = mainHandItem;
            mainHandItem = resolvedMain;
        }
        ItemStack resolvedOff = noellesroles$resolveHand(localPlayer, false, localPlayer.getOffhandItem());
        if (resolvedOff != offHandItem) {
            noellesroles$savedOff = offHandItem;
            offHandItem = resolvedOff;
        }
    }
    @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
    private void noellesroles$postRender(float f, PoseStack poseStack, MultiBufferSource.BufferSource bufferSource,
            LocalPlayer localPlayer, int i, CallbackInfo ci) {
        if (noellesroles$savedMain != null) {
            mainHandItem = noellesroles$savedMain;
            noellesroles$savedMain = null;
        }
        if (noellesroles$savedOff != null) {
            offHandItem = noellesroles$savedOff;
            noellesroles$savedOff = null;
        }
    }
    private static ItemStack noellesroles$resolveHand(LocalPlayer player, boolean mainHand, ItemStack original) {
        ItemStack eventRes = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, original, mainHand);
        return PlayerPoseRenderRegistry.FIRST_PERSON.invoker().resolve(player,
                mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, eventRes != null ? eventRes : original);
    }
}
