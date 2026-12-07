// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.sodium;
import io.wifi.starrailexpress.content.entity.FirecrackerEntity;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value = SodiumWorldRenderer.class, remap = false)
public class SodiumWorldRendererMixin {
    @Inject(method = "isEntityVisible", at = @At("HEAD"), cancellable = true)
    private void sre$keepGameplayEntitiesVisible(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof PlayerBodyEntity || entity instanceof PuppeteerBodyEntity || entity instanceof WheelchairEntity
                || entity instanceof ItemEntity || entity instanceof NoteEntity || entity instanceof FirecrackerEntity) {
            cir.setReturnValue(true);
        }
    }
}
