package io.wifi.starrailexpress.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.content.entity.GrenadeEntity;
import io.wifi.starrailexpress.contract.client.RoleViewEvents;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;

/** Only regular grenades opt into projectile skins. Timed and sticky grenades keep their own renderers. */
public final class GrenadeRenderer extends ThrownItemRenderer<GrenadeEntity> {
    public GrenadeRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public void render(GrenadeEntity entity, float yaw, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        var viewer = net.minecraft.client.Minecraft.getInstance().getCameraEntity();
        if (entity.tickCount < 2 && viewer != null && viewer.distanceToSqr(entity) < 12.25D) {
            super.render(entity, yaw, partialTick, pose, buffers, light);
            return;
        }
        if (!RoleViewEvents.RENDER_PROJECTILE.invoker().render(entity, entity.getItem(), yaw, partialTick,
                pose, buffers, light)) super.render(entity, yaw, partialTick, pose, buffers, light);
    }
}
