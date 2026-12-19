// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.restrictions;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.AllowOtherCameraType;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.rules.RoleVisibilityRules;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(Options.class)
public class GameOptionsMixin {
    @ModifyReturnValue(method = "getCameraType", at = @At("RETURN"))
    public CameraType getPerspective(CameraType original) {
        if (SREClient.isInLobby) { return original; }
        if (Minecraft.getInstance() == null)
            return original;
        if (Minecraft.getInstance().player == null)
            return original;
        var camera = AllowOtherCameraType.EVENT.invoker().onGetCameraType(original, Minecraft.getInstance().player);
        if (camera != AllowOtherCameraType.ReturnCameraType.NO_CHANGE) {
            switch (camera) {
                case AllowOtherCameraType.ReturnCameraType.FIRST_PERSON:
                    return CameraType.FIRST_PERSON;
                case AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK:
                    return CameraType.THIRD_PERSON_BACK;
                case AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_FRONT:
                    return CameraType.THIRD_PERSON_FRONT;
                default:
            }
        }
        LocalPlayer localPlayer = Minecraft.getInstance().player;
        if (!GameUtils.isGameRunning(localPlayer))
            return original;
        if (GameUtils.isPlayerAliveAndSurvival(localPlayer)) {
            if (SREClient.gameComponent != null) {
                final var role = SREClient.gameComponent.getRole(localPlayer);
                if (RoleVisibilityRules.canRoleUseOtherPerson(role)) {
                    return original;
                }
            }
            return CameraType.FIRST_PERSON;
        } else { return original; }
    }

    @Inject(method = "getSoundSourceVolume", at = @At("HEAD"), cancellable = true)
    private void sre$freezeSound(CallbackInfoReturnable<Float> cir) {
        if (RoleViewRules.get().frozen()) cir.setReturnValue(0.0F);
    }
}
