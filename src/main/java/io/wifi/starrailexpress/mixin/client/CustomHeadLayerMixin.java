// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.render.entity.EmojiHelmetRenderer;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
@Mixin(net.minecraft.client.renderer.entity.layers.CustomHeadLayer.class)
public abstract class CustomHeadLayerMixin<T extends LivingEntity, M extends EntityModel<T> & HeadedModel>
        extends RenderLayer<T, M> {
    public CustomHeadLayerMixin(RenderLayerParent<T, M> renderLayerParent) { super(renderLayerParent); }
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void sre$renderEmojiHelmetOnFace(PoseStack poseStack, MultiBufferSource bufferSource, int light,
            T livingEntity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
            float netHeadYaw, float headPitch, CallbackInfo ci) {
        ItemStack stack = livingEntity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        if (!stack.is(TMMItems.EMOJI_HELMET)) { return; }
        ci.cancel();
        if (!(livingEntity instanceof Player player) || player.isInvisible()) { return; }
        if (!SRE.isLobby && !SREClient.isInLobby) {
            if (player.hasEffect(ModEffects.DISGUISE)) { return; }
            var worldModifiers = WorldModifierComponent.KEY.getNullable(player.level());
            if (worldModifiers != null && worldModifiers.isModifier(player, SEModifiers.JEB_)) { return; }
        }
        poseStack.pushPose();
        this.getParentModel().getHead().translateAndRotate(poseStack);
        EmojiHelmetRenderer.renderOnFace(stack, poseStack, bufferSource);
        poseStack.popPose();
    }

    @WrapOperation(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem("
                            + "Lnet/minecraft/world/entity/LivingEntity;"
                            + "Lnet/minecraft/world/item/ItemStack;"
                            + "Lnet/minecraft/world/item/ItemDisplayContext;Z"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void sre$renderHeadItem(ItemInHandRenderer renderer, LivingEntity entity, ItemStack stack,
            ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light,
            Operation<Void> original) {
        if (!io.wifi.starrailexpress.contract.client.PlayerLayerEvents.HEAD_ITEM.invoker().draw(
                renderer, entity, stack, context, leftHand, pose, buffers, light)) {
            original.call(renderer, entity, stack, context, leftHand, pose, buffers, light);
        }
    }
}
