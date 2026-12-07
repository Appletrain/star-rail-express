// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
public final class MapStatusBarHudRenderer {
    private static final ResourceLocation WARMTH_ICON = Noellesroles.id("stamina/warmth_icon");
    private static final ResourceLocation THIRST_ICON = Noellesroles.id("stamina/thirst_icon");
    private static final ResourceLocation HUNGER_ICON = ResourceLocation.fromNamespaceAndPath("minecraft", "hud/food_full");
    private static final ResourceLocation POLLUTION_ICON = Noellesroles.id("stamina/pollution_icon");
    private static final int BAR_WIDTH = 120;
    private static final int BAR_HEIGHT = 2;
    private static final int ICON_SIZE = 9;
    private static final int ICON_GAP = 4;
    private static final float LOW_THRESHOLD = 0.35f;
    private static final float LOW_THRESHOLD_1 = 0.3f;
    private static final float LOW_THRESHOLD_2 = 0.25f;
    private static final float LOW_THRESHOLD_3 = 0.2f;
    private static final float LOW_THRESHOLD_4 = 0.15f;
    private static final float LOW_THRESHOLD_5 = 0.1f;
    private static final float HIGH_THRESHOLD = 0.65f;
    private static final float HIGH_THRESHOLD_1 = 0.7f;
    private static final float HIGH_THRESHOLD_2 = 0.75f;
    private static final float HIGH_THRESHOLD_3 = 0.8f;
    private static final float HIGH_THRESHOLD_4 = 0.85f;
    private static final float HIGH_THRESHOLD_5 = 0.9f;
    private static final int THIRST_EDGE_COLOR = 0xFF4488FF;
    private static final int WARMTH_EDGE_COLOR = 0xFFFFFAFA;
    private static final int HUNGER_EDGE_COLOR = 0xFFC89632;
    private static final int POLLUTION_EDGE_COLOR = 0xFF888888;
    private static long lastWarnedTime = 0;
    private static boolean warningVisible = false;
    private MapStatusBarHudRenderer() {
    }
    public static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(client.player.level());
        if (gameComponent == null || !gameComponent.isRunning()) { return; }
        if (!SREClient.isPlayerAliveAndInSurvival()) { return; }
        MapStatusBarType type = MapStatusBarClientState.type();
        if (type == MapStatusBarType.NONE) { return; }
        if (SREClient.areaComponent != null) { type = SREClient.areaComponent.areasSettings.mapStatusBar; }
        if (type == MapStatusBarType.NONE) { return; }
        float value = (float) MapStatusBarClientState.value() / MapStatusBarClientState.maxValue();
        boolean critical = false;
        if (type == MapStatusBarType.POLLUTION) {
            if (value >= HIGH_THRESHOLD) {
                critical = true;
                int warnGap = 20;
                float intensity = 0.5f;
                if (value >= HIGH_THRESHOLD_5) {
                    warnGap = 5; intensity = 1f;
                } else if (value >= HIGH_THRESHOLD_4) {
                    warnGap = 10; intensity = 0.9f;
                } else if (value >= HIGH_THRESHOLD_3) {
                    warnGap = 20; intensity = 0.8f;
                } else if (value >= HIGH_THRESHOLD_2) {
                    warnGap = 30; intensity = 0.7f;
                } else if (value >= HIGH_THRESHOLD_1) { warnGap = 40; intensity = 0.6f; }
                long nowTime = client.level.getGameTime();
                if (lastWarnedTime <= 0 || nowTime - lastWarnedTime >= warnGap) {
                    StaminaRenderer.triggerScreenEdgeEffect(POLLUTION_EDGE_COLOR, Math.max(warnGap * 50L, 200L), intensity);
                    showStatusWarning(client, type);
                    lastWarnedTime = nowTime;
                }
            }
        } else if (value < LOW_THRESHOLD) {
            critical = true;
            int warnGap = 20;
            float intensity = 0.5f;
            if (value < LOW_THRESHOLD_5) {
                warnGap = 5;
                intensity = 1f;
            } else if (value < LOW_THRESHOLD_4) {
                warnGap = 10;
                intensity = 0.9f;
            } else if (value < LOW_THRESHOLD_3) {
                warnGap = 20;
                intensity = 0.8f;
            } else if (value < LOW_THRESHOLD_2) {
                warnGap = 30;
                intensity = 0.7f;
            } else if (value < LOW_THRESHOLD_1) {
                warnGap = 40;
                intensity = 0.6f;
            }
            long nowTime = client.level.getGameTime();
            if (lastWarnedTime <= 0 || nowTime - lastWarnedTime >= warnGap) {
                int edgeColor = switch (type) {
                    case WARMTH -> WARMTH_EDGE_COLOR;
                    case THIRST -> THIRST_EDGE_COLOR;
                    case HUNGER -> HUNGER_EDGE_COLOR;
                    default -> 0xFFFFFFFF;
                };
                StaminaRenderer.triggerScreenEdgeEffect(edgeColor, Math.max(warnGap * 50L, 200L), intensity);
                showStatusWarning(client, type);
                lastWarnedTime = nowTime;
            }
        }
        if (!critical && warningVisible) {
            warningVisible = false;
            lastWarnedTime = 0;
            if (client.player != null) { client.gui.overlayMessageTime = 0; }
        } else if (critical) { warningVisible = true; }
        int barX = graphics.guiWidth() / 2 - BAR_WIDTH / 2;
        int barY = graphics.guiHeight() - 28;
        int iconX = barX - ICON_SIZE - ICON_GAP;
        int iconY = barY - ICON_SIZE / 2 + BAR_HEIGHT / 2;
        graphics.blitSprite(icon(type), iconX, iconY, ICON_SIZE, ICON_SIZE);
        graphics.fill(barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, 0x66000000);
        int fillWidth = Math.round(BAR_WIDTH * value);
        if (fillWidth > 0) { graphics.fill(barX, barY, barX + fillWidth, barY + BAR_HEIGHT, color(type, value)); }
    }
    private static ResourceLocation icon(MapStatusBarType type) {
        return switch (type) {
            case WARMTH -> WARMTH_ICON;
            case THIRST -> THIRST_ICON;
            case HUNGER -> HUNGER_ICON;
            case POLLUTION -> POLLUTION_ICON;
            default -> HUNGER_ICON;
        };
    }
    private static int color(MapStatusBarType type, float value) {
        if (type == MapStatusBarType.POLLUTION) {
            if (value > 0.8f) return 0xFFDD3333;
            return 0xFFAAAAAA;
        }
        if (value < 0.2f) { return 0xFFDD3333; }
        return switch (type) {
            case WARMTH -> 0xFFFF8830;
            case THIRST -> 0xFF4488FF;
            case HUNGER -> 0xFFC89632;
            default -> 0xFFFFFFFF;
        };
    }
    private static void showStatusWarning(Minecraft client, MapStatusBarType type) {
        if (client.player == null) { return; }
        Component msg = switch (type) {
            case WARMTH -> Component.translatable("status_bar.warn.warmth");
            case THIRST -> Component.translatable("status_bar.warn.thirst");
            case HUNGER -> Component.translatable("status_bar.warn.hunger");
            case POLLUTION -> Component.translatable("status_bar.warn.pollution");
            default -> null;
        };
        if (msg != null) { client.player.displayClientMessage(msg, true); }
    }
}
