// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.trapper;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.entity.TripwireTrapEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GunShootPayload.Receiver.class)
public class TrapperTrapGunPayloadMixin {
    @Inject(method = "receive", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/util/HorseDamageUtil;tryDamageHorse(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/player/Player;FD)Z"))
    private void handleTripwireTarget(GunShootPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayer player = context.player();
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) return;
        ItemStack mainHand = player.getMainHandItem();
        if (!mainHand.is(TMMItemTags.GUNS)) return;
        if (player.serverLevel().getEntity(payload.target()) instanceof TripwireTrapEntity wire
                && !wire.isRemoved()
                && wire.distanceToSqr(player) <= 65.0 * 65.0
                && hasTripwireLineOfSight(player, wire)) {
            wire.shotDown(player);
        }
    }
    private static boolean hasTripwireLineOfSight(ServerPlayer player, TripwireTrapEntity wire) {
        if (player.hasLineOfSight(wire)) { return true; }
        return player.level().clip(new ClipContext(
                player.getEyePosition(), wire.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
}
