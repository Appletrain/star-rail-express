// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.util.AutosaveBatch;
import net.minecraft.stats.ServerStatsCounter;
import org.apache.commons.io.FileUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.File;

@Mixin(ServerStatsCounter.class)
abstract class StatsWriteMixin {
    @WrapOperation(method = "save", at = @At(value = "INVOKE", remap = false,
            target = "Lorg/apache/commons/io/FileUtils;writeStringToFile(Ljava/io/File;Ljava/lang/String;)V"))
    private void sre$write(File path, String text, Operation<Void> original) {
        var batch = AutosaveBatch.current();
        if (batch == null) original.call(path, text);
        else batch.write(path.toPath(), () -> FileUtils.writeStringToFile(path, text));
    }
}
