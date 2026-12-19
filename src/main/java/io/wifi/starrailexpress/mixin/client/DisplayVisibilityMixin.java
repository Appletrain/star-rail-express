package io.wifi.starrailexpress.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.api.registry.RoleComponents;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.api.role.RoleClient;
import io.wifi.starrailexpress.contract.client.RoleViewEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Synced display markers use the format namespace:tag:owner-uuid. Fail closed for unbound viewers. */
@Mixin(DisplayRenderer.class)
public abstract class DisplayVisibilityMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/Display;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void sre$ownerOnly(Display display, float yaw, float tick, PoseStack poses,
                               MultiBufferSource buffers, int light, CallbackInfo ci) {
        var name = display.getCustomName();
        if (name == null) return;
        String marker = name.getString();
        var tag = RoleViewEvents.ownerOnlyTag(marker);
        if (tag == null) return;
        var viewer = Minecraft.getInstance().player;
        var role = RoleClient.getCachedPlayerRole();
        var perception = role == null ? null : RolePacks.components(role.identifier()).get(RoleComponents.PERCEPTION);
        if (viewer == null || viewer.isSpectator() || !RoleClient.isGameRunning()
                || perception == null || !tag.equals(perception.ownerOnlyDisplayTag())
                || !RoleViewEvents.ownsDisplay(tag, marker, viewer.getStringUUID())) ci.cancel();
    }
}
