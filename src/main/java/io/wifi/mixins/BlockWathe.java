// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins;
import dev.doctor4t.wathe.Wathe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
@Mixin(Wathe.class)
public class BlockWathe {
    @Overwrite(remap = false)
    public void onInitialize() {
    }
}
