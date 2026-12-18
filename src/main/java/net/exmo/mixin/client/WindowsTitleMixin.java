// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class WindowsTitleMixin {
    @ModifyReturnValue(method = "createTitle", at = @At("RETURN"))
    private String sre$appendVersion(String title) {
        int mode = title.indexOf(" - ");
        String version = " - StarRailExpress " + FabricLoader.getInstance()
                .getModContainer("starrailexpress").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return mode < 0 ? title + version : title.substring(0, mode) + version + title.substring(mode);
    }
}
