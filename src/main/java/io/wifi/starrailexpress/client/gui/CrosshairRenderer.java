// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SRE;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
public class CrosshairRenderer {
    private static final ResourceLocation CROSSHAIR = SRE.watheId("hud/crosshair");
    public static void renderCrosshair(@NotNull Minecraft client, @NotNull LocalPlayer player, GuiGraphics context,
            DeltaTracker tickCounter) {
        if (!client.options.getCameraType().isFirstPerson())
            return;
        RenderSystem.enableBlend();
        context.pose().pushPose();
        {
            RenderSystem.blendFuncSeparate(SourceFactor.ONE_MINUS_DST_COLOR, DestFactor.ONE_MINUS_SRC_COLOR,
                    SourceFactor.ONE, DestFactor.ZERO);
            context.pose().pushPose();
            context.pose().translate(context.guiWidth() / 2f - 1.5f, context.guiHeight() / 2f - 1.5f, 0);
            context.blitSprite(CROSSHAIR, 0, 0, 3, 3);
            context.pose().popPose();
            if (client.options.attackIndicator().get() == AttackIndicatorStatus.CROSSHAIR) {
                float f = player.getAttackStrengthScale(0.0F);
                if (f < 1.0f) {
                    int barX = context.guiWidth() / 2 - 8;
                    int barY = context.guiHeight() / 2 - 7 + 16;
                    int barWidth = 16;
                    int barHeight = 2;
                    int progressWidth = (int) (f * (float) barWidth);
                    progressWidth = Math.max(progressWidth, 1);
                    int bgColor = 0x80000000;
                    context.fill(barX, barY, barX + progressWidth, barY + barHeight, bgColor);
                    int progressColor = 0x80DDDDDD;
                    context.fill(barX, barY, barX + progressWidth, barY + barHeight, progressColor);
                }
            }
        }
        context.pose().popPose();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
