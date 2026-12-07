// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.puppeteer;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GunShootPayload.Receiver.class)
public class PuppeteerBodyGunPayloadMixin {
    @Inject(method = "receive", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/util/HorseDamageUtil;tryDamageHorse(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/player/Player;FD)Z"))
    private void handlePuppeteerBodyTarget(GunShootPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayer player = context.player();
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) return;
        ItemStack mainHandStack = player.getMainHandItem();
        if (!mainHandStack.is(TMMItemTags.GUNS)) { return; }
        if (player.serverLevel().getEntity(payload.target()) instanceof PuppeteerBodyEntity bodyEntity
                && !bodyEntity.isRemoved()
                && bodyEntity.distanceToSqr(player) <= 65.0 * 65.0
                && player.hasLineOfSight(bodyEntity)) {
            bodyEntity.playerHurt(player, GameConstants.DeathReasons.PUPPETEER_GUN);
        }
    }
}
