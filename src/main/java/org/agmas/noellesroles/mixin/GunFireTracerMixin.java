// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.gunfx.GunTracers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GunShootPayload.Receiver.class)
public abstract class GunFireTracerMixin {
    @Inject(method = "receive(Lio/wifi/starrailexpress/network/original/GunShootPayload;"
            + "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V", at = @At("TAIL"))
    private void noellesroles$gunTracer(GunShootPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayer player = context.player();
        if (!player.getMainHandItem().is(TMMItemTags.GUNS)) { return; }
        Entity hit = payload.target() >= 0 ? player.serverLevel().getEntity(payload.target()) : null;
        GunTracers.broadcast(player, hit, 30.0D);
    }
}
