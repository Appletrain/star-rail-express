// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.special.better_vigilante.BetterVigilantePlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(SREClient.class)
public abstract class InstinctMixin {
    @Shadow
    public static KeyMapping instinctKeybind;
    @Inject(method = "isInstinctEnabled", at = @At("HEAD"), cancellable = true)
    private static void b(CallbackInfoReturnable<Boolean> cir) {
        Player player = Minecraft.getInstance().player;
        if (player == null)
            return;
        if (org.agmas.noellesroles.client.scene.SceneFogClient.isLocalPlayerInFog()) {
            cir.setReturnValue(false);
            cir.cancel();
            return;
        }
        if (PelicanManager.isStashed(player)) {
            cir.setReturnValue(false);
            cir.cancel();
            return;
        }
        if (player.hasEffect(org.agmas.noellesroles.init.ModEffects.EERIE_DOMAIN)) {
            cir.setReturnValue(false);
            cir.cancel();
            return;
        }
        SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent.isRole(player, ModRoles.BETTER_VIGILANTE)) {
            var betterC = BetterVigilantePlayerComponent.KEY.getNullable(player);
            if (betterC != null && betterC.lastStandActivated) {
                cir.setReturnValue(true);
                cir.cancel();
            }
        }
    }
}
