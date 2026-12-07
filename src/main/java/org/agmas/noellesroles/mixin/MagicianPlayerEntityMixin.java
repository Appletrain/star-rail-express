// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Player.class)
public class MagicianPlayerEntityMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void noellesroles$handleFakeBatAttack(Entity target, CallbackInfo ci) {
        Player player = (Player) (Object) this;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        var magicianRole = TMMRoles.ROLES.get(ModRoles.MAGICIAN_ID);
        if (magicianRole != null && gameWorld.isRole(player, magicianRole) && player.getMainHandItem().is(ModItems.FAKE_BAT) &&
                target instanceof Player) {
            if (player.getCooldowns().isOnCooldown(ModItems.FAKE_BAT)) {
                ci.cancel();
                return;
            }
            player.getCooldowns().addCooldown(ModItems.FAKE_BAT, 20);
            Player targetPlayer = (Player) target;
            double knockbackStrength = 0.3;
            double dx = targetPlayer.getX() - player.getX();
            double dy = targetPlayer.getY() - player.getY();
            double dz = targetPlayer.getZ() - player.getZ();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > 0) {
                dx /= distance;
                dy /= distance;
                dz /= distance;
                targetPlayer.setDeltaMovement(targetPlayer.getDeltaMovement().x() + dx * knockbackStrength,
                        targetPlayer.getDeltaMovement().y() + dy * knockbackStrength + 0.2,
                        targetPlayer.getDeltaMovement().z() + dz * knockbackStrength
                );
                targetPlayer.hurtMarked = true;
            }
            ci.cancel();
        }
    }
}
