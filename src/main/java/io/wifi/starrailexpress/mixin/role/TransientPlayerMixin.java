package io.wifi.starrailexpress.mixin.role;

import io.wifi.starrailexpress.contract.role.TransientDummyMarker;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(PlayerList.class)
public abstract class TransientPlayerMixin {
    @Inject(method = "load", at = @At("HEAD"), cancellable = true)
    private void sre$prepareTransient(ServerPlayer player, CallbackInfoReturnable<Optional<CompoundTag>> cir) {
        if (player instanceof TransientDummyMarker dummy) {
            dummy.prepareSpawn();
            cir.setReturnValue(Optional.empty());
        }
    }

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void sre$skipTransient(ServerPlayer player, CallbackInfo ci) {
        if (player instanceof TransientDummyMarker) ci.cancel();
    }
}
