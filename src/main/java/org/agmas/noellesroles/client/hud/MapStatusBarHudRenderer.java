// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.Noellesroles;

/**
 * Environmental map status bar (Warmth / Thirst / Hunger / Pollution) styled as a chamfered
 * {@link TrainHudChrome} micro-track positioned at {@code guiHeight - 45}, cleanly clearing
 * {@code StaminaRenderer} ({@code guiHeight - 35}) and the hotbar ({@code guiHeight - 22}).
 */
public final class MapStatusBarHudRenderer {
    private static final ResourceLocation WARMTH_ICON = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/warmth_icon");
    private static final ResourceLocation THIRST_ICON = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/thirst_icon");
    private static final ResourceLocation HUNGER_ICON = ResourceLocation.fromNamespaceAndPath("minecraft", "hud/food_full");
    private static final ResourceLocation POLLUTION_ICON = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/pollution_icon");

    public static final int OUTER_WIDTH = 124;
    public static final int OUTER_HEIGHT = 5;
    public static final int CENTER_Y_OFFSET_FROM_BOTTOM = 45;
    private static final int ICON_SIZE = 9;
    private static final int ICON_GAP = 5;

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

    private static final int THIRST_EDGE_COLOR = 0xFF7CC6E8;
    private static final int WARMTH_EDGE_COLOR = 0xFFE6A945;
    private static final int HUNGER_EDGE_COLOR = 0xFFD0A658;
    private static final int POLLUTION_EDGE_COLOR = 0xFF8E8575;

    private static long lastWarnedTime = 0;
    private static boolean warningVisible = false;
    private static boolean renderedThisFrame = false;

    private MapStatusBarHudRenderer() {
    }

    public static boolean isRenderedThisFrame() {
        return renderedThisFrame;
    }

    /** Pure layout calculator returning the center Y of the map status micro-track. */
    public static int computeCenterY(int guiHeight) {
        return guiHeight - CENTER_Y_OFFSET_FROM_BOTTOM;
    }

    public static void render(GuiGraphics graphics) {
        renderedThisFrame = false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui) {
            return;
        }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(client.player.level());
        if (gameComponent == null || !gameComponent.isRunning() || !SREClient.isPlayerAliveAndInSurvival()) {
            return;
        }
        MapStatusBarType type = MapStatusBarClientState.type();
        if (type == MapStatusBarType.NONE) {
            return;
        }
        if (SREClient.areaComponent != null) {
            type = SREClient.areaComponent.areasSettings.mapStatusBar;
        }
        if (type == MapStatusBarType.NONE) {
            return;
        }

        int maxVal = Math.max(1, MapStatusBarClientState.maxValue());
        float value = Mth.clamp((float) MapStatusBarClientState.value() / maxVal, 0.0f, 1.0f);
        boolean critical = false;
        if (type == MapStatusBarType.POLLUTION) {
            if (value >= HIGH_THRESHOLD) {
                critical = true;
                int warnGap = 20;
                float intensity = 0.5f;
                if (value >= HIGH_THRESHOLD_5) {
                    warnGap = 5;
                    intensity = 1f;
                } else if (value >= HIGH_THRESHOLD_4) {
                    warnGap = 10;
                    intensity = 0.9f;
                } else if (value >= HIGH_THRESHOLD_3) {
                    warnGap = 20;
                    intensity = 0.8f;
                } else if (value >= HIGH_THRESHOLD_2) {
                    warnGap = 30;
                    intensity = 0.7f;
                } else if (value >= HIGH_THRESHOLD_1) {
                    warnGap = 40;
                    intensity = 0.6f;
                }
                long nowTime = client.level.getGameTime();
                if (lastWarnedTime <= 0 || nowTime - lastWarnedTime >= warnGap) {
                    if (!SleeperModalChrome.isLowMotion()) {
                        StaminaRenderer.triggerScreenEdgeEffect(POLLUTION_EDGE_COLOR, Math.max(warnGap * 50L, 200L), intensity);
                    }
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
                    default -> TrainHudChrome.BRASS;
                };
                if (!SleeperModalChrome.isLowMotion()) {
                    StaminaRenderer.triggerScreenEdgeEffect(edgeColor, Math.max(warnGap * 50L, 200L), intensity);
                }
                showStatusWarning(client, type);
                lastWarnedTime = nowTime;
            }
        }
        if (!critical && warningVisible) {
            warningVisible = false;
            lastWarnedTime = 0;
            if (client.player != null) {
                client.gui.overlayMessageTime = 0;
            }
        } else if (critical) {
            warningVisible = true;
        }

        renderedThisFrame = true;
        int centerX = graphics.guiWidth() / 2;
        int centerY = computeCenterY(graphics.guiHeight());
        int x = centerX - OUTER_WIDTH / 2;
        int y = centerY - OUTER_HEIGHT / 2;
        int x1 = x + OUTER_WIDTH;
        int y1 = y + OUTER_HEIGHT;
        int innerW = OUTER_WIDTH - 2;

        int borderCol = critical ? TrainHudChrome.STATE_DANGER : TrainHudChrome.activeBrassDim();
        int capCol = critical ? TrainHudChrome.STATE_DANGER : TrainHudChrome.activeBrass();
        int fillBody = color(type, value);
        int fillHi = TrainHudChrome.lerpColor(fillBody, TrainHudChrome.activeBrassHi(), 0.42f);

        // End-caps + recessed nocturnal brass micro-track
        graphics.fill(x - 2, y + 1, x, y1 - 1, capCol);
        graphics.fill(x1, y + 1, x1 + 2, y1 - 1, capCol);
        graphics.fill(x, y, x1, y + 1, borderCol);
        graphics.fill(x, y1 - 1, x1, y1, borderCol);
        graphics.fill(x, y + 1, x + 1, y1 - 1, borderCol);
        graphics.fill(x1 - 1, y + 1, x1, y1 - 1, borderCol);
        graphics.fill(x + 1, y + 1, x1 - 1, y1 - 1, TrainHudChrome.GROOVE_BG);

        int fillWidth = Math.round(innerW * value);
        if (fillWidth > 0) {
            int fx0 = x + 1;
            int fx1 = fx0 + fillWidth;
            graphics.fill(fx0, y + 1, fx1, y + 2, fillHi);
            graphics.fill(fx0, y + 2, fx1, y1 - 1, fillBody);
        }

        // Left chamfered brass icon tray
        int iconX = x - ICON_GAP - ICON_SIZE;
        int iconY = centerY - ICON_SIZE / 2;
        TrainHudChrome.drawChamferPlaque(graphics, iconX - 1, iconY - 1, ICON_SIZE + 2, ICON_SIZE + 2,
                TrainHudChrome.activeSurfaceSubTop(), TrainHudChrome.activeSurfaceSubBottom(),
                critical ? TrainHudChrome.STATE_DANGER : TrainHudChrome.activeBrassDark(), 0);
        graphics.blitSprite(icon(type), iconX, iconY, ICON_SIZE, ICON_SIZE);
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
            return value > 0.8f ? TrainHudChrome.STATE_DANGER : 0xFFA29A8C;
        }
        if (value < 0.2f) {
            return TrainHudChrome.STATE_DANGER;
        }
        return switch (type) {
            case WARMTH -> TrainHudChrome.STATE_WARN;
            case THIRST -> TrainHudChrome.STATE_FROZEN;
            case HUNGER -> TrainHudChrome.BRASS;
            default -> TrainHudChrome.TEXT_PRIMARY;
        };
    }

    private static void showStatusWarning(Minecraft client, MapStatusBarType type) {
        if (client.player == null) {
            return;
        }
        Component msg = switch (type) {
            case WARMTH -> Component.translatable("status_bar.warn.warmth");
            case THIRST -> Component.translatable("status_bar.warn.thirst");
            case HUNGER -> Component.translatable("status_bar.warn.hunger");
            case POLLUTION -> Component.translatable("status_bar.warn.pollution");
            default -> null;
        };
        if (msg != null) {
            client.player.displayClientMessage(msg, true);
        }
    }
}
