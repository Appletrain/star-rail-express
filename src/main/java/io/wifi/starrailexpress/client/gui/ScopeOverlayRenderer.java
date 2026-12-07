// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
@Environment(EnvType.CLIENT)
public class ScopeOverlayRenderer {
    private static boolean inScopeView = false;
    public static boolean isInScopeView() { return inScopeView; }
    public static void setInScopeView(boolean inScopeView) {
        ScopeOverlayRenderer.inScopeView = inScopeView;
        if (inScopeView) {
            Minecraft.getInstance().options.smoothCamera = true;
        } else{ Minecraft.getInstance().options.smoothCamera = false; }
    }
    public static void renderScopeOverlay(GuiGraphics context, DeltaTracker tickCounter) {
        if (!inScopeView)
            return;
        Minecraft client = Minecraft.getInstance();
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int centerX = screenWidth / 2;
        int centerY = screenHeight / 2;
        int viewRadius = Math.min(screenWidth, screenHeight) / 3;
        context.pose().pushPose();
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int margin = 10;
        int coverRadius = Math.max(screenWidth, screenHeight) / 2 + margin;
        context.fill(0, 0, screenWidth, centerY - viewRadius, 0xFF000000);
        context.fill(0, centerY + viewRadius, screenWidth, screenHeight, 0xFF000000);
        for (int y = centerY - viewRadius; y <= centerY + viewRadius; y++) {
            int xOffset = (int) Math.sqrt(viewRadius * viewRadius - (y - centerY) * (y - centerY));
            context.fill(0, y, centerX - xOffset, y + 1, 0xFF000000);
            context.fill(centerX + xOffset, y, screenWidth, y + 1, 0xFF000000);
        }
        int crosshairThickness = 2;
        int crosshairLength = 15;
        context.fill(centerX - crosshairLength, centerY - crosshairThickness / 2,
                centerX + crosshairLength, centerY + crosshairThickness / 2, 0xFFFFFFFF);
        context.fill(centerX - crosshairThickness / 2, centerY - crosshairLength,
                centerX + crosshairThickness / 2, centerY + crosshairLength, 0xFFFFFFFF);
        int circleRadius = viewRadius;
        int circleThickness = 2;
        for (int angle = 0; angle < 360; angle += 1) {
            double rad = Math.toRadians(angle);
            int x1 = centerX + (int) (Math.cos(rad) * (circleRadius - circleThickness / 2));
            int y1 = centerY + (int) (Math.sin(rad) * (circleRadius - circleThickness / 2));
            int x2 = centerX + (int) (Math.cos(rad) * (circleRadius + circleThickness / 2));
            int y2 = centerY + (int) (Math.sin(rad) * (circleRadius + circleThickness / 2));
            context.fill(x1, y1, x2 + 1, y2 + 1, 0xFFDDDDDD);
        }
        int tickLength = 8;
        int tickThickness = 1;
        for (int i = -3; i <= 3; i++) {
            if (i == 0)
                continue;
            int tickY = centerY + i * 12;
            context.fill(centerX - tickLength / 2, tickY - tickThickness / 2,
                    centerX + tickLength / 2, tickY + tickThickness / 2, 0xFFAAAAAA);
        }
        for (int i = -3; i <= 3; i++) {
            if (i == 0)
                continue;
            int tickX = centerX + i * 12;
            context.fill(tickX - tickThickness / 2, centerY - tickLength / 2,
                    tickX + tickThickness / 2, centerY + tickLength / 2, 0xFFAAAAAA);
        }
        context.pose().popPose();
        RenderSystem.disableBlend();
    }
}
