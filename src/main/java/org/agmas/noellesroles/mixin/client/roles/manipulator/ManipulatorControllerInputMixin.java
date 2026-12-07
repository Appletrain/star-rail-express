// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.manipulator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(KeyboardInput.class)
public abstract class ManipulatorControllerInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void noe$freezeControllerBody(boolean isSneaking, float sneakSpeed, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null)
            return;
        ManipulatorPlayerComponent comp = ManipulatorPlayerComponent.KEY.getNullable(client.player);
        if (comp != null && comp.isControlling && comp.target != null) {
            Input self = (Input) (Object) this;
            self.up = false;
            self.down = false;
            self.left = false;
            self.right = false;
            self.jumping = false;
            self.shiftKeyDown = false;
            self.forwardImpulse = 0f;
            self.leftImpulse = 0f;
        }
    }
}
