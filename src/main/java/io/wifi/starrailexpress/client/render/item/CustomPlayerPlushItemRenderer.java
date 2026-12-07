// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.item;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.client.model.entity.CustomPlayerPlushModel;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import org.agmas.noellesroles.client.renderer.SREPlushBlockEntityRenderer;
public class CustomPlayerPlushItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    @Override public void render(ItemStack stack, ItemDisplayContext mode, PoseStack poseStack, MultiBufferSource buffers,
            int light, int overlay) {
        ResourceLocation texture = stack.getOrDefault(SREDataComponentTypes.TEXTURE, null);
        RenderType renderType = SREPlushBlockEntityRenderer.getRenderType(texture);
        if (renderType == null || texture == null) {
            ResolvableProfile resolvableProfile = stack.get(DataComponents.PROFILE);
            renderType = SREPlushBlockEntityRenderer.getRenderType(resolvableProfile);
        }
        poseStack.pushPose();
        VertexConsumer vc = buffers.getBuffer(renderType);
        CustomPlayerPlushModel.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
}
