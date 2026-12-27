// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import io.wifi.starrailexpress.util.LoginAdmission;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(MinecraftServer.class)
abstract class LoginAdmissionMixin implements LoginAdmission.Owner {
    @Unique private final LoginAdmission sre$admission = new LoginAdmission();

    @Override public LoginAdmission sre$loginAdmission() { return sre$admission; }

    // tickCount has already advanced when vanilla is about to tick its children.
    @Inject(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;tickChildren(Ljava/util/function/BooleanSupplier;)V"))
    private void sre$admitPlayers(BooleanSupplier timeLeft, CallbackInfo ci) {
        sre$admission.advance(((MinecraftServer) (Object) this).getTickCount());
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void sre$clearAdmissions(CallbackInfo ci) {
        sre$admission.stop();
    }
}
