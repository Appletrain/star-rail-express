// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.ui;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TooltipRenderUtil.class)
public abstract class TooltipBackgroundRendererMixin {
    @WrapMethod(method = "renderTooltipBackground")
    private static void render(GuiGraphics graphics, int x, int y, int width, int height, int z, Operation<Void> original) {
        if (SREClient.isPlayerAliveAndInSurvival()
                || NocturnalUiMotion.isNocturnalTooltipScreen(Minecraft.getInstance().screen)) {
            NocturnalUiMotion.renderNocturnalTooltipFrame(graphics, x, y, width, height, z);
        } else {
            original.call(graphics, x, y, width, height, z);
        }
    }
}
