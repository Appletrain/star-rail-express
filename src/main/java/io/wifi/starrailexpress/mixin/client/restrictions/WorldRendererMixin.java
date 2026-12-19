// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.restrictions;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import net.minecraft.client.Camera;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(LevelRenderer.class)
public class WorldRendererMixin {
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getTeamColor()I"))
    public int render(int original, @Local Entity entity) {
        if (SRE.isLobby)
            return original;
        var highlight = SREClient.getCachedInstinctHighlight(entity);
        return highlight.isEmpty() ? original : highlight.getAsInt();
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean sre$renderSelf(boolean original, @Local(argsOnly = true) Camera camera) {
        return original || RoleViewRules.get().renderSelf(camera);
    }
}
