// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.items;
import io.wifi.starrailexpress.contract.client.PlayerPoseRenderRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import java.util.HashMap;
import java.util.UUID;
@Mixin(ItemInHandLayer.class)
public class HeldItemFeatureRendererMixin {
    @Unique
    private static boolean sre$shouldHideLocalLayerItem(Player player, boolean mainHand) {
        return player instanceof LocalPlayer
                && (mainHand ? SREClient.hideLocalMainHandItemInLayer : SREClient.hideLocalOffHandItemInLayer);
    }
    @WrapOperation(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    public ItemStack nrs$changeOffHandItemStack(LivingEntity instance, Operation<ItemStack> original) {
        ItemStack ret = original.call(instance);
        for (var i : TMMItems.INVISIBLE_ITEMS) {
            if (ret.is(i)) { return ItemStack.EMPTY; }
        }
        if (instance instanceof Player player) {
            if (sre$shouldHideLocalLayerItem(player, false)) { return ItemStack.EMPTY; }
            var eventRes = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, ret, false);
            if (eventRes != null) { return eventRes; }
        }
        return ret;
    }
    @WrapOperation(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    public ItemStack nrs$changeMainHandItemStack(LivingEntity instance, Operation<ItemStack> original) {
        ItemStack ret = original.call(instance);
        for (var i : TMMItems.INVISIBLE_ITEMS) {
            if (ret.is(i)) { return ItemStack.EMPTY; }
        }
        if (instance instanceof Player player) {
            if (sre$shouldHideLocalLayerItem(player, true)) { return ItemStack.EMPTY; }
            var eventRes = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, ret, true);
            if (eventRes != null) { return eventRes; }
        }
        if (SREClient.moodComponent != null && SREClient.moodComponent.isLowerThanMid() && !instance.isInvisible()) {
            HashMap<UUID, ItemStack> psychosisItems = SREClient.moodComponent.getPsychosisItems();
            UUID uuid = instance.getUUID();
            if (psychosisItems.containsKey(uuid)) { ret = psychosisItems.get(uuid); }
        }
        return ret;
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void sre$hideHeldItems(PoseStack poses, MultiBufferSource buffers, int light, LivingEntity entity,
                                   float walk, float speed, float partialTick, float age, float yaw, float pitch,
                                   CallbackInfo ci) {
        if (PlayerPoseRenderRegistry.HIDE_HELD_ITEMS.invoker().hide(entity)) ci.cancel();
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void sre$drawHeldItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                                  PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        var model = ((RenderLayer<?, ?>) (Object) this).getParentModel();
        if (PlayerPoseRenderRegistry.HELD_ITEM.invoker().render(model, entity, stack, context, arm, poses, buffers, light)) {
            ci.cancel();
        }
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("TAIL"))
    private void sre$afterHeldItems(PoseStack poses, MultiBufferSource buffers, int light, LivingEntity entity,
                                    float walk, float speed, float partialTick, float age, float yaw, float pitch,
                                    CallbackInfo ci) {
        var model = ((RenderLayer<?, ?>) (Object) this).getParentModel();
        PlayerPoseRenderRegistry.AFTER_HELD_ITEMS.invoker().render(model, entity, poses, buffers, light);
    }
}
