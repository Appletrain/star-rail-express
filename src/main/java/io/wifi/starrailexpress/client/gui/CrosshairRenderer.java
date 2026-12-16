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
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;

public class CrosshairRenderer {
    public static final int COOLDOWN_TRACK_WIDTH = 16;
    public static final int COOLDOWN_TRACK_HEIGHT = 2;
    private static final ResourceLocation CROSSHAIR = ResourceLocation.fromNamespaceAndPath("wathe", "hud/crosshair");

    /** Computes the clamped progress fill width inside {@code [1, trackWidth]}. */
    public static int computeAttackProgressWidth(float attackStrengthScale, int trackWidth) {
        int safeTrack = Math.max(1, trackWidth);
        int w = (int) (Mth.clamp(attackStrengthScale, 0.0f, 1.0f) * safeTrack);
        return Mth.clamp(w, 1, safeTrack);
    }

    public static void renderCrosshair(@NotNull Minecraft client, @NotNull LocalPlayer player, GuiGraphics context,
                                       DeltaTracker tickCounter) {
        if (!client.options.getCameraType().isFirstPerson() || ScopeOverlayRenderer.isInScopeView()) {
            return;
        }
        RenderSystem.enableBlend();
        context.pose().pushPose();
        RenderSystem.blendFuncSeparate(SourceFactor.ONE_MINUS_DST_COLOR, DestFactor.ONE_MINUS_SRC_COLOR,
                SourceFactor.ONE, DestFactor.ZERO);
        context.pose().pushPose();
        context.pose().translate(context.guiWidth() / 2f - 1.5f, context.guiHeight() / 2f - 1.5f, 0);
        context.blitSprite(CROSSHAIR, 0, 0, 3, 3);
        context.pose().popPose();
        RenderSystem.defaultBlendFunc();

        if (client.options.attackIndicator().get() == AttackIndicatorStatus.CROSSHAIR) {
            float f = player.getAttackStrengthScale(0.0F);
            if (f < 1.0f) {
                int barX = context.guiWidth() / 2 - COOLDOWN_TRACK_WIDTH / 2;
                int barY = context.guiHeight() / 2 + 9;
                int barWidth = COOLDOWN_TRACK_WIDTH;
                int barHeight = COOLDOWN_TRACK_HEIGHT;
                int progressWidth = computeAttackProgressWidth(f, barWidth);

                // Full-width recessed nocturnal brass track (fixes bug where bg stopped at progressWidth)
                int frameCol = TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrassDark(), 0xAA);
                context.fill(barX - 1, barY - 1, barX + barWidth + 1, barY + barHeight + 1, frameCol);
                context.fill(barX, barY, barX + barWidth, barY + barHeight, TrainHudChrome.GROOVE_BG);
                context.fill(barX, barY, barX + progressWidth, barY + barHeight, TrainHudChrome.activeBrassHi());
            }
        }
        context.pose().popPose();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
