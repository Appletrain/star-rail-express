// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import io.wifi.starrailexpress.SRE;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ByteBufferBuilder.class)
public abstract class ByteBufferBuilderOverflowMixin {
    @Unique
    private static final long SRE$WARN_AT = Integer.MAX_VALUE / 2L;
    @Shadow
    private int writeOffset;
    @Unique
    private boolean sre$warned;
    @ModifyVariable(method = "reserve", at = @At("HEAD"), argsOnly = true)
    private int sre$failBeforeOffsetOverflow(int size) {
        long next = (long) this.writeOffset + size;
        if (next > Integer.MAX_VALUE) {
            throw new IllegalStateException("ByteBufferBuilder overflowed 2 GiB (writeOffset=" + this.writeOffset
                    + ", reserve=" + size + "). A renderer is filling one batch without bound.");
        }
        if (next > SRE$WARN_AT && !this.sre$warned) {
            this.sre$warned = true;
            SRE.LOGGER.warn("[SRE] ByteBufferBuilder passed 1 GiB in a single batch (writeOffset={}); "
                    + "this batch is on course to kill the JVM.", this.writeOffset, new Throwable("emitter"));
        }
        return size;
    }
    @Inject(method = { "clear", "discard" }, at = @At("TAIL"))
    private void sre$rearmWarning(CallbackInfo ci) { this.sre$warned = false; }
}
