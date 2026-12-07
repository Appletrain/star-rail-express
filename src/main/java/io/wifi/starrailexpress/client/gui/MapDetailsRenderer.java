// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.NotNull;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
public class MapDetailsRenderer {
    public static String mapId = "";
    public static String mapDescription = "";
    public static String mapAuthor = "";
    private static long displayStartTime = 0L;
    private static final long DISPLAY_DURATION = 10000L;
    private static final long FADE_DURATION = 1000L;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int AUTHOR_COLOR = 0xFFCCCCCC;
    private static final int DESC_COLOR = 0xFFAAAAAA;
    private static final float TITLE_SCALE = 2.0f;
    private static final float AUTHOR_SCALE = 1.2f;
    private static final float DESC_SCALE = 0.9f;
    private static final int LEFT_MARGIN = 30;
    private static final int TOP_MARGIN = 30;
    private static final int LINE_SPACING = 5;
    private static final float VIGNETTE_INTENSITY = 0.3f;
    private static final int VIGNETTE_COLOR = 0x80000000;
    private static final float MAX_BLACK_BAR_HEIGHT = 0.25f;
    private static float currentBarHeightRatio = 0f;
    private static float titleOffsetX = 0f;
    private static float titlePulse = 0f;
    private static float titleSlideX = 0f;
    private static float authorSlideX = 0f;
    public static void renderHud(Font font, @NotNull LocalPlayer player, FakeGuiGraphics context, float delta) {
        if (mapId.isEmpty() || System.currentTimeMillis() - displayStartTime > DISPLAY_DURATION) {
            if (!mapId.isEmpty()) { clearMapDetails(); }
            return;
        }
        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        long elapsed = System.currentTimeMillis() - displayStartTime;
        float alpha = 1.0f;
        if (elapsed < FADE_DURATION) {
            alpha = (float) elapsed / FADE_DURATION;
        } else if (elapsed > DISPLAY_DURATION - FADE_DURATION) { alpha = (float) (DISPLAY_DURATION - elapsed) / FADE_DURATION; }
        int alphaInt = (int) (alpha * 255);
        if (alphaInt <= 0)
            return;
        updateAnimations(delta, elapsed);
        updateBlackBarAnimation(elapsed);
        context.pose().pushPose();
        renderBlackBars(context, screenWidth, screenHeight, alphaInt);
        renderFullscreenEffects(context, screenWidth, screenHeight, alphaInt);
        AtomicReference<String> mapNameKey = new AtomicReference<>("map." + mapId + ".name");
        AtomicReference<String> mapDescKey = new AtomicReference<>("map." + mapId + ".desc");
        MapConfig.getInstance().getMaps().stream().filter(map -> map.id.equals(mapId)).findFirst().ifPresent(map -> {
                    mapNameKey.set(map.displayName);
                    mapDescKey.set(map.description);
                });
        String mapName = Language.getInstance().getOrDefault(mapNameKey.get());
        if (mapName.equals(mapNameKey.get())) { mapName = mapId; }
        String mapDesc = Language.getInstance().getOrDefault(mapDescKey.get());
        renderTopLeftContent(context, font, mapName, mapDesc, alphaInt);
        context.pose().popPose();
    }
    private static void updateAnimations(float delta, long elapsed) {
        titleOffsetX = (float) Math.sin(elapsed * 0.001f) * 0.5f;
        titlePulse = (float) Math.sin(elapsed * 0.002f) * 0.05f + 1.0f;
        if (elapsed < FADE_DURATION) {
            float t = (float) elapsed / FADE_DURATION;
            float eased = 1f - (1f - t) * (1f - t);
            titleSlideX = -40f * (1f - eased);
            long authorDelay = 200;
            float authorT = (FADE_DURATION > authorDelay)
                    ? Math.max(0f, (float) (elapsed - authorDelay) / (FADE_DURATION - authorDelay))
                    : 1f;
            float authorEased = 1f - (1f - authorT) * (1f - authorT);
            authorSlideX = -20f * (1f - authorEased);
        } else {
            titleSlideX = 0f;
            authorSlideX = 0f;
        }
    }
    private static void updateBlackBarAnimation(long elapsed) {
        if (elapsed > DISPLAY_DURATION) {
            currentBarHeightRatio = 0f;
            return;
        }
        if (elapsed < FADE_DURATION) {
            float t = (float) elapsed / FADE_DURATION;
            float eased = 1f - (1f - t) * (1f - t);
            currentBarHeightRatio = MAX_BLACK_BAR_HEIGHT * eased;
        } else { currentBarHeightRatio = MAX_BLACK_BAR_HEIGHT; }
    }
    private static void renderBlackBars(FakeGuiGraphics context, int screenWidth, int screenHeight, int alphaInt) {
        if (currentBarHeightRatio <= 0f || alphaInt <= 0)
            return;
        int barHeight = (int) (screenHeight * currentBarHeightRatio);
        int barColor = alphaInt << 24;
        context.fill(0, 0, screenWidth, barHeight, barColor);
        int bottomBarY = screenHeight - barHeight;
        context.fill(0, bottomBarY, screenWidth, screenHeight, barColor);
    }
    private static void renderFullscreenEffects(FakeGuiGraphics context, int screenWidth, int screenHeight, int alpha) {
        renderVignette(context, screenWidth, screenHeight, alpha);
        renderFilmGrain(context, screenWidth, screenHeight, alpha);
        renderScanlines(context, screenWidth, screenHeight, alpha);
        renderVintageNoise(context, screenWidth, screenHeight, alpha);
    }
    private static void renderVignette(FakeGuiGraphics context, int screenWidth, int screenHeight, int alpha) {
        int centerX = screenWidth / 2;
        int centerY = screenHeight / 2;
        int maxDistance = (int) Math.sqrt(centerX * centerX + centerY * centerY);
        int vignetteAlpha = (int) (VIGNETTE_INTENSITY * alpha * 0.7f);
        for (int radius = maxDistance; radius > maxDistance * 0.7; radius--) {
            float distanceRatio = (float) (maxDistance - radius) / (maxDistance * 0.3f);
            int circleAlpha = (int) (vignetteAlpha * distanceRatio * 0.3f);
            int circleColor = (circleAlpha << 24) | 0x000000;
            int left = centerX - radius;
            int top = centerY - radius;
            int right = centerX + radius;
            int bottom = centerY + radius;
            if (left < 0)
                left = 0;
            if (top < 0)
                top = 0;
            if (right > screenWidth)
                right = screenWidth;
            if (bottom > screenHeight)
                bottom = screenHeight;
            context.fill(left, top, right, top + 1, circleColor);
            context.fill(left, bottom - 1, right, bottom, circleColor);
            context.fill(left, top, left + 1, bottom, circleColor);
            context.fill(right - 1, top, right, bottom, circleColor);
        }
    }
    private static void renderFilmGrain(FakeGuiGraphics context, int screenWidth, int screenHeight, int alpha) {
        long time = System.currentTimeMillis();
        int grainAlpha = (int) (alpha * 0.1f);
        for (int i = 0; i < 50; i++) {
            float x = (float) ((time * 0.5 + i * 100) % screenWidth);
            float y = (float) ((Math.sin(time * 0.001 + i) * 100 + i * 20) % screenHeight);
            int grainColor = (grainAlpha << 24) | 0xFFFFFF;
            context.fill((int) x, (int) y, (int) x + 1, (int) y + 1, grainColor);
        }
    }
    private static void renderScanlines(FakeGuiGraphics context, int screenWidth, int screenHeight, int alpha) {
        int lineAlpha = (int) (alpha * 0.05f);
        for (int y = 0; y < screenHeight; y += 2) { context.fill(0, y, screenWidth, y + 1, (lineAlpha << 24) | 0x000000); }
    }
    private static void renderVintageNoise(FakeGuiGraphics context, int screenWidth, int screenHeight, int alpha) {
        long time = System.currentTimeMillis();
        java.util.Random random = new java.util.Random(time / 100);
        int noiseCount = 30;
        int noiseAlpha = (int) (alpha * 0.04f);
        for (int i = 0; i < noiseCount; i++) {
            int x = random.nextInt(screenWidth);
            int y = random.nextInt(screenHeight);
            int size = random.nextInt(2) + 1;
            int noiseColor = (noiseAlpha << 24) | (random.nextBoolean() ? 0xFFFFFF : 0x000000);
            context.fill(x, y, x + size, y + size, noiseColor);
        }
    }
    private static void renderTopLeftContent(FakeGuiGraphics context, Font font, String mapName, String mapDesc, int alpha) {
        int currentY = TOP_MARGIN;
        renderTitle(context, font, mapName, currentY, alpha);
        currentY += (int) (font.lineHeight * TITLE_SCALE) + LINE_SPACING;
        renderAuthor(context, font, currentY, alpha);
        currentY += (int) (font.lineHeight * AUTHOR_SCALE) + LINE_SPACING;
        if (!mapDesc.isEmpty() && !mapDesc.equals("map." + mapId + ".desc")) {
            renderDescription(context, font, SREClient.gameComponent.gameMode.getName().getString() + "\n" + mapDesc,
                    currentY, alpha);
        } else { renderDescription(context, font, SREClient.gameComponent.gameMode.getName().getString(), currentY, alpha); }
        renderMapId(context, font, alpha);
    }
    private static void renderTitle(FakeGuiGraphics context, Font font, String title, int y, int alpha) {
        context.pose().pushPose();
        int titleX = LEFT_MARGIN + (int) titleOffsetX + (int) titleSlideX;
        context.pose().translate(titleX, y, 0);
        float finalScale = TITLE_SCALE * titlePulse;
        context.pose().scale(finalScale, finalScale, 1.0f);
        int shadowColor = (alpha << 24) | 0x000000;
        context.drawString(font, title, 1, 1, shadowColor, false);
        int titleColor = (alpha << 24) | TITLE_COLOR;
        context.drawString(font, title, 0, 0, titleColor, false);
        context.pose().popPose();
    }
    private static void renderAuthor(FakeGuiGraphics context, Font font, int y, int alpha) {
        context.pose().pushPose();
        int authorX = LEFT_MARGIN + (int) authorSlideX;
        context.pose().translate(authorX, y, 0);
        context.pose().scale(AUTHOR_SCALE, AUTHOR_SCALE, 1.0f);
        String author = "allinTOKYO canyuesama haiman wifi_left guanzheqwq biantwin";
        int shadowColor = (alpha << 24) | 0x000000;
        context.drawString(font, author, 1, 1, shadowColor, false);
        int authorColor = (alpha << 24) | AUTHOR_COLOR;
        context.drawString(font, author, 0, 0, authorColor, false);
        context.pose().popPose();
    }
    private static void renderDescription(FakeGuiGraphics context, Font font, String description, int y, int alpha) {
        int maxDescWidth = context.guiWidth() - LEFT_MARGIN - 20;
        List<FormattedCharSequence> lines = font.split(Component.literal(description), maxDescWidth);
        int linesToShow = Math.min(2, lines.size());
        context.pose().pushPose();
        int descX = LEFT_MARGIN + (int) authorSlideX;
        context.pose().translate(descX, y, 0);
        context.pose().scale(DESC_SCALE, DESC_SCALE, 1.0f);
        for (int i = 0; i < linesToShow; i++) {
            FormattedCharSequence line = lines.get(i);
            if (i == linesToShow - 1 && lines.size() > linesToShow) {
                String text = line.toString();
                if (text.length() > 3) {
                    text = text.substring(0, text.length() - 3) + "...";
                    line = FormattedCharSequence.forward(text, Style.EMPTY);
                }
            }
            int shadowColor = (alpha << 24) | 0x000000;
            context.drawString(font, line, 1, 1 + i * (font.lineHeight + LINE_SPACING), shadowColor, false);
            int lineColor = (alpha << 24) | DESC_COLOR;
            context.drawString(font, line, 0, 0 + i * (font.lineHeight + LINE_SPACING), lineColor, false);
        }
        context.pose().popPose();
    }
    private static void renderMapId(FakeGuiGraphics context, Font font, int alpha) {
        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        String mapIdDisplay = "MAP: " + mapId;
        int mapIdWidth = font.width(mapIdDisplay);
        int mapIdX = screenWidth - mapIdWidth - 20;
        int mapIdY = screenHeight - 30;
        int shadowColor = (alpha << 24) | 0x000000;
        context.drawString(font, mapIdDisplay, mapIdX + 1, mapIdY + 1, shadowColor, false);
        int idColor = (alpha << 24) | 0x888888;
        context.drawString(font, mapIdDisplay, mapIdX, mapIdY, idColor, false);
    }
    public static void setMapDetails(String mapId, String mapDescription, String mapAuthor) {
        MapDetailsRenderer.mapId = mapId;
        MapDetailsRenderer.mapDescription = mapDescription;
        MapDetailsRenderer.mapAuthor = mapAuthor != null ? mapAuthor : "";
        displayStartTime = System.currentTimeMillis() + GameConstants.FADE_TIME / 20 * 1000;
        titleOffsetX = 0f;
        titlePulse = 1.0f;
        titleSlideX = 0f;
        authorSlideX = 0f;
        currentBarHeightRatio = 0f;
    }
    public static void setMapDetails(String mapId, String mapDescription) { setMapDetails(mapId, mapDescription, ""); }
    public static void clearMapDetails() {
        mapId = "";
        mapDescription = "";
        mapAuthor = "";
        currentBarHeightRatio = 0f;
        titleSlideX = 0f;
        authorSlideX = 0f;
    }
    public static void triggerMapDetails(String mapId) {
        AtomicReference<String> displayName = new AtomicReference<>(mapId);
        AtomicReference<String> description = new AtomicReference<>("");
        AtomicReference<String> author = new AtomicReference<>("");
        MapConfig.getInstance().getMaps().stream().filter(map -> map.id.equals(mapId)).findFirst().ifPresent(map -> {
                    displayName.set(map.displayName);
                    description.set(map.description);
                    author.set("allinTOKYO canyuesama haiman wifi_left guanzheqwq biantwin Luo_Ye_Ruo_Shui");
                });
        setMapDetails(mapId, description.get(), author.get());
    }
}
