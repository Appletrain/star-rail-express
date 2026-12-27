// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.server;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.util.AutosaveBatch;
import io.wifi.starrailexpress.util.AdvancementCandidates;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import java.util.Map;
import java.util.function.BiConsumer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.BufferedWriter;
import java.nio.charset.Charset;
import java.nio.file.OpenOption;
import java.nio.file.Path;

@Mixin(PlayerAdvancements.class)
abstract class AdvancementWriteMixin implements AdvancementCandidates.Owner {
    @Shadow @Final private Map<AdvancementHolder, AdvancementProgress> progress;
    @Unique private final AdvancementCandidates<AdvancementHolder, AdvancementProgress> sre$candidates =
            new AdvancementCandidates<>();

    @Override public void sre$prepareProgress() {
        sre$candidates.prepare(progress, AdvancementProgress::hasProgress);
    }

    @Inject(method = {"reload", "startProgress"}, at = @At("HEAD"))
    private void sre$resetCandidates(CallbackInfo ci) { sre$candidates.invalidate(); }

    @WrapOperation(method = "asData", at = @At(value = "INVOKE", remap = false,
            target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"))
    private void sre$collect(Map<AdvancementHolder, AdvancementProgress> all,
                             BiConsumer<AdvancementHolder, AdvancementProgress> vanilla, Operation<Void> original) {
        if (all != progress || !sre$candidates.visitIfCurrent(all, vanilla)) original.call(all, vanilla);
    }

    @WrapOperation(method = "save", at = @At(value = "INVOKE", remap = false,
            target = "Ljava/nio/file/Files;newBufferedWriter(Ljava/nio/file/Path;Ljava/nio/charset/Charset;[Ljava/nio/file/OpenOption;)Ljava/io/BufferedWriter;"))
    private BufferedWriter sre$write(Path path, Charset charset, OpenOption[] options, Operation<BufferedWriter> original) {
        var batch = AutosaveBatch.current();
        if (batch == null) return original.call(path, charset, options);
        return batch.writer(path, charset, options);
    }
}
