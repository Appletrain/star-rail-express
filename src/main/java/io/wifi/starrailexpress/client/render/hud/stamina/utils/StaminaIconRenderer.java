// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina.utils;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
public class StaminaIconRenderer {
    private static final ResourceLocation[] ICONS = {
        ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_empty_icon"), ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_1_icon"),
        ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_2_icon"), ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_3_icon"),
        ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_4_icon"), ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_5_icon"),
        ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_icon")
    };
    private static final int ICON_SIZE = 9;
    private static final int GAP = 0;
    private static final int TOTAL_ICONS = 10;
    private static final int STAGES_PER_ICON = 6;
    private static final int TOTAL_STAGES = TOTAL_ICONS * STAGES_PER_ICON;
    private static float lastValue = -1f;
    private static long lastDecreaseTime = 0L;
    private static final long BLINK_DURATION_MS = 300L;
    public static void update(float currentValue) {
        if (lastValue < 0) {
            lastValue = currentValue;
        } else if (currentValue < lastValue - 0.001f) { lastDecreaseTime = System.currentTimeMillis(); }
        lastValue = currentValue;
    }
    public static void render(GuiGraphics guiGraphics, float value) {
        render(guiGraphics, value, false);
    }
    public static void render(GuiGraphics guiGraphics, float value, boolean exhausted) {
        int totalStage = Math.round(value * TOTAL_STAGES);
        totalStage = Mth.clamp(totalStage, 0, TOTAL_STAGES);
        boolean blinking = System.currentTimeMillis() - lastDecreaseTime < BLINK_DURATION_MS;
        if (exhausted) {
            RenderSystem.setShaderColor(1.0f, 0.45f, 0.45f, 1.0f);
        } else if (blinking) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        } else { RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f); }
        for (int i = 0; i < TOTAL_ICONS; i++) {
            int startStage = i * STAGES_PER_ICON;
            int stage = totalStage - startStage;
            stage = Mth.clamp(stage, 0, STAGES_PER_ICON);
            ResourceLocation icon = ICONS[stage];
            int x = i * (ICON_SIZE + GAP);
            int y = 0;
            guiGraphics.blitSprite(icon, x, y, ICON_SIZE, ICON_SIZE);
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }
}
