// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.util.AutosaveBatch;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.BufferedOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

@Mixin(PlayerDataStorage.class)
abstract class PlayerDataWriteMixin {
    @Inject(method = "load(Lnet/minecraft/world/entity/player/Player;)Ljava/util/Optional;", at = @At("HEAD"))
    private void sre$readBarrier(Player player, CallbackInfoReturnable<Optional<CompoundTag>> ci) {
        AutosaveBatch.flushDisconnects();
    }

    // The tag has already been populated on the server thread, including all mod components.
    // Move the entire file transaction together, including creation of the vanilla temporary file.
    @Inject(method = "save", cancellable = true, at = @At(value = "INVOKE", remap = false,
            target = "Ljava/nio/file/Files;createTempFile(Ljava/nio/file/Path;Ljava/lang/String;Ljava/lang/String;[Ljava/nio/file/attribute/FileAttribute;)Ljava/nio/file/Path;"))
    private void sre$writeSnapshot(Player player, CallbackInfo ci, @Local CompoundTag tag, @Local Path directory) {
        var batch = AutosaveBatch.current();
        if (batch == null) {
            AutosaveBatch.flushDisconnects();
            return;
        }
        String id = player.getStringUUID();
        CompoundTag frozen = tag.copy();
        Path target = directory.resolve(id + ".dat");
        batch.write(target, () -> {
            Path temp = Files.createTempFile(directory, id + "-", ".dat");
            try (var out = new BufferedOutputStream(Files.newOutputStream(temp))) {
                NbtIo.writeCompressed(frozen, out);
            }
            Util.safeReplaceFile(target, temp, directory.resolve(id + ".dat_old"));
        });
        ci.cancel();
    }
}
