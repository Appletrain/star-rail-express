// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.compat.sodium_extra;
import me.flashyreese.mods.sodiumextra.client.SodiumExtraClientMod;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(value = Level.class)
public class SodiumExtraLoadedMixin {
    static { SodiumExtraClientMod.options().renderSettings.lightUpdates = true; }
}
