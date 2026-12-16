// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 「星夜快车 · 始发路线简报铭牌 (Route Departure Briefing Plaque)」
 *
 * <p>彻底移除遮挡半屏的 25% 上下纯黑电影黑边、逐像素噪点/扫描线/暗角循环及 {@code 1.2f / 0.9f / titlePulse}
 * 非整数像素缩放；统一于 {@link FakeGuiGraphics} 20-TPS 缓存安全的 {@code 1.0f} 整数像素摩洛哥深蓝与古铜切角铭牌，
 * 锚定于底部体力槽上方安全带（{@code bottomY = screenH - 46}），与 L2 {@code RoundWelcomeHudRenderer} 登车横幅及两侧 HUD 零碰撞。</p>
 */
public class MapDetailsRenderer {
    public static String mapId = "";
    public static String mapDescription = "";
    public static String mapAuthor = "";

    public static final long DISPLAY_DURATION_MS = 9000L;
    public static final long FADE_IN_DURATION_MS = 450L;
    public static final long FADE_OUT_DURATION_MS = 750L;
    public static final int BOTTOM_CLEARANCE_PX = 46;

    private static final String DEFAULT_ROUTE_ARCHITECTS =
            "allinTOKYO · canyuesama · haiman · wifi_left · guanzheqwq · biantwin";

    private static long displayStartTime = 0L;
    private static volatile boolean auditPreviewActive = false;
    private static boolean renderedThisTick = false;
    private static volatile @Nullable String auditTitleOverride = null;
    private static volatile @Nullable String auditDescOverride = null;
    private static volatile @Nullable String auditAuthorOverride = null;

    /**
     * Pure layout calculator for the bottom-center Route Departure Briefing Plaque.
     *
     * <p>Guarantees zero overlap with L2's {@code RoundWelcomeHudRenderer} center boarding banner
     * ({@code y <= 199} at {@code 640x360}, {@code y <= 154} at {@code 480x270}), bottom stamina bar
     * ({@code y = screenH - 40}), bottom hotbar ({@code y = screenH - 22}), and left/right corner HUDs.</p>
     */
    public static Rect computeBriefingPlaqueBounds(
            int screenWidth,
            int screenHeight,
            int row1ContentWidth,
            int row2ContentWidth,
            boolean hasThirdRow
    ) {
        int maxAllowedW = Math.max(176, Math.min(316, screenWidth - 188));
        int desiredW = Math.max(192, Math.max(row1ContentWidth, row2ContentWidth) + 28);
        int plaqueW = Math.min(maxAllowedW, desiredW);
        boolean showThirdRow = hasThirdRow && screenHeight >= 310;
        int plaqueH = showThirdRow ? 44 : 34;
        int bottomY = Math.max(plaqueH + 12, screenHeight - BOTTOM_CLEARANCE_PX);
        int topY = bottomY - plaqueH;
        int leftX = (screenWidth - plaqueW) / 2;
        return new Rect(leftX, topY, plaqueW, plaqueH);
    }

    /**
     * Deterministic audit preview hook for {@code UiMasterAuditSelfTest} ({@code r08_13_map_details_briefing_plaque_640x360}).
     * Forces the {@code 1.0f} chamfered Route Departure Briefing Plaque ({@code bottomY = screenH - 46})
     * onto the HUD at steady {@code 1.0f} opacity without depending on map-area triggers or {@code welcomeTime}.
     */
    public static void setAuditPreviewBriefing(
            boolean active,
            @Nullable String routeTitle,
            @Nullable String routeSubtitle
    ) {
        if (!active) {
            clearAuditOverrides();
            return;
        }
        auditPreviewActive = true;
        if (mapId == null || mapId.isBlank()) {
            mapId = "orient_express";
        }
        mapDescription = routeSubtitle != null ? routeSubtitle.trim() : "";
        auditTitleOverride = (routeTitle != null && !routeTitle.isBlank())
                ? routeTitle.trim()
                : "东方快车 · 寒霜峡谷线";
        auditDescOverride = routeSubtitle != null ? routeSubtitle.trim() : "";
        auditAuthorOverride = null;
        displayStartTime = System.currentTimeMillis() - 1500L;
        markHudDirtySafe();
    }

    public static boolean isAuditPreviewBriefingActive() {
        return auditPreviewActive;
    }

    public static void beginHudTick() {
        renderedThisTick = false;
    }

    public static void renderAuditPreviewIfNotRenderedThisTick(
            Font font,
            @NotNull LocalPlayer player,
            FakeGuiGraphics context,
            float delta
    ) {
        if (auditPreviewActive && !renderedThisTick) {
            renderHud(font, player, context, delta);
        }
    }

    public static void setAuditPreviewRoute(
            @Nullable String id,
            @Nullable String titleOverride,
            @Nullable String descOverride,
            @Nullable String authorOverride
    ) {
        if (id == null || id.isBlank()) {
            clearAuditOverrides();
            return;
        }
        auditPreviewActive = true;
        mapId = id.trim();
        mapDescription = descOverride != null ? descOverride : "";
        mapAuthor = authorOverride != null ? authorOverride : DEFAULT_ROUTE_ARCHITECTS;
        auditTitleOverride = titleOverride;
        auditDescOverride = descOverride;
        auditAuthorOverride = authorOverride;
        displayStartTime = System.currentTimeMillis() - 1500L;
        markHudDirtySafe();
    }

    public static void clearAuditOverrides() {
        boolean wasAudit = auditPreviewActive;
        auditPreviewActive = false;
        auditTitleOverride = null;
        auditDescOverride = null;
        auditAuthorOverride = null;
        if (wasAudit) {
            mapId = "";
            mapDescription = "";
            mapAuthor = "";
        }
        markHudDirtySafe();
    }

    public static void resetSessionState() {
        auditPreviewActive = false;
        auditTitleOverride = null;
        auditDescOverride = null;
        auditAuthorOverride = null;
        mapId = "";
        mapDescription = "";
        mapAuthor = "";
        displayStartTime = 0L;
        renderedThisTick = false;
        markHudDirtySafe();
    }

    private static void markHudDirtySafe() {
        try {
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        } catch (Throwable ignored) {
        }
    }

    public static void renderHud(Font font, @NotNull LocalPlayer player, FakeGuiGraphics context, float delta) {
        if (!auditPreviewActive && (mapId == null || mapId.isEmpty())) {
            return;
        }
        String activeId = (mapId == null || mapId.isEmpty()) ? "orient_express" : mapId;
        long now = System.currentTimeMillis();
        long elapsed = now - displayStartTime;
        if (!auditPreviewActive) {
            if (elapsed < 0L) {
                return;
            }
            if (elapsed > DISPLAY_DURATION_MS) {
                clearMapDetails();
                return;
            }
        }

        renderedThisTick = true;
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        float alpha;
        int slideY = 0;
        if (auditPreviewActive || lowMotion) {
            alpha = 1.0f;
        } else if (elapsed < FADE_IN_DURATION_MS) {
            float u = Mth.clamp(elapsed / (float) FADE_IN_DURATION_MS, 0.0f, 1.0f);
            float inv = 1.0f - u;
            float eased = 1.0f - inv * inv * inv;
            alpha = eased;
            slideY = Math.round((1.0f - eased) * 4.0f);
        } else if (elapsed > DISPLAY_DURATION_MS - FADE_OUT_DURATION_MS) {
            float rem = (DISPLAY_DURATION_MS - elapsed) / (float) FADE_OUT_DURATION_MS;
            alpha = Mth.clamp(rem, 0.0f, 1.0f);
        } else {
            alpha = 1.0f;
        }

        if (Math.round(alpha * 255.0f) < NocturnalUiMotion.MIN_RENDERABLE_TEXT_ALPHA) {
            return;
        }

        String resolvedTitle = resolveRouteTitle(activeId);
        String resolvedDesc = resolveRouteDescription(activeId);
        String resolvedMode = resolveActiveModeName();
        String resolvedAuthor = resolveRouteAuthor();

        String eyebrowPrefix = translateOrFallback("hud.sre.route_intro.prefix", "始发路线");
        String leftHeader = resolvedTitle.startsWith(eyebrowPrefix)
                ? resolvedTitle
                : (eyebrowPrefix + " · " + resolvedTitle);
        String rightBadge = !resolvedMode.isEmpty()
                ? resolvedMode
                : ("[" + activeId.toUpperCase(Locale.ROOT) + "]");

        String row2Raw;
        String row3Raw = "";
        if (!resolvedDesc.isEmpty()) {
            row2Raw = resolvedDesc;
            if (!resolvedAuthor.isEmpty()) {
                String archPrefix = translateOrFallback("hud.sre.route_intro.architect", "路线设计");
                row3Raw = archPrefix + ": " + resolvedAuthor;
            }
        } else if (!resolvedAuthor.isEmpty()) {
            String archPrefix = translateOrFallback("hud.sre.route_intro.architect", "路线设计");
            row2Raw = archPrefix + ": " + resolvedAuthor;
        } else {
            String codePrefix = translateOrFallback("hud.sre.route_intro.code", "区段编号");
            row2Raw = codePrefix + ": " + activeId.toUpperCase(Locale.ROOT);
        }

        int screenW = context.guiWidth();
        int screenH = context.guiHeight();
        int row1NeededW = 14 + font.width(leftHeader) + 12 + font.width(rightBadge);
        int row2NeededW = Math.min(316, Math.max(font.width(row2Raw), font.width(row3Raw)));
        boolean wantsThirdRow = !row3Raw.isEmpty();

        Rect bounds = computeBriefingPlaqueBounds(screenW, screenH, row1NeededW, row2NeededW, wantsThirdRow);
        int px = bounds.x();
        int py = bounds.y() + slideY;
        int pw = bounds.w();
        int ph = bounds.h();
        boolean hasThirdRow = ph >= 42 && !row3Raw.isEmpty();

        int topBg = TrainHudChrome.withAlpha(0xDD111B31, alpha);
        int botBg = TrainHudChrome.withAlpha(0xEA080E1B, alpha);
        int borderCol = TrainHudChrome.withAlpha(TrainHudChrome.BRASS, alpha * 0.86f);
        int cornerHi = TrainHudChrome.withAlpha(TrainHudChrome.BRASS_HI, alpha * 0.92f);

        TrainHudChrome.drawChamferPlaque(context, px, py, pw, ph, topBg, botBg, borderCol, cornerHi);

        // Top inner warm-brass hairline & horizontal divider under Row 1
        int hairlineCol = TrainHudChrome.withAlpha(TrainHudChrome.BRASS_HI, alpha * 0.24f);
        int dividerCol = TrainHudChrome.withAlpha(TrainHudChrome.BRASS_DIM, alpha * 0.42f);
        if ((hairlineCol >>> 24) >= 4) {
            context.fill(px + 3, py + 1, px + pw - 3, py + 2, hairlineCol);
        }
        if ((dividerCol >>> 24) >= 4) {
            context.fill(px + 8, py + 17, px + pw - 8, py + 18, dividerCol);
        }

        int diamondCol = TrainHudChrome.withAlpha(TrainHudChrome.BRASS_HI, alpha);
        TrainHudChrome.drawMicroDiamond(context, px + 8, py + 9, diamondCol);

        // Row 1: Route Title (left) + GameMode / Route Code (right) at strict 1.0f integer scale
        int badgeMaxW = Math.max(44, pw / 3);
        String fitBadge = clipPlain(font, rightBadge, badgeMaxW);
        int badgeW = font.width(fitBadge);
        int badgeX = px + pw - 8 - badgeW;

        int titleLeftX = px + 14;
        int titleMaxW = Math.max(48, badgeX - titleLeftX - 8);
        String fitHeader = clipPlain(font, leftHeader, titleMaxW);

        int primaryCol = TrainHudChrome.withAlpha(TrainHudChrome.TEXT_PRIMARY, alpha);
        int brassCol = TrainHudChrome.withAlpha(TrainHudChrome.BRASS_HI, alpha);
        int secondaryCol = TrainHudChrome.withAlpha(TrainHudChrome.TEXT_SECONDARY, alpha);
        int mutedCol = TrainHudChrome.withAlpha(TrainHudChrome.TEXT_MUTED, alpha);

        TrainHudChrome.drawSafeString(context, font, fitHeader, titleLeftX, py + 5, primaryCol, true);
        TrainHudChrome.drawSafeString(context, font, fitBadge, badgeX, py + 5, brassCol, true);

        // Row 2 (& optional Row 3 on >= 310p viewports): strict 1.0f integer scale
        int contentMaxW = Math.max(60, pw - 16);
        String fitRow2 = clipPlain(font, row2Raw, contentMaxW);
        TrainHudChrome.drawSafeString(context, font, fitRow2, px + 8, py + 21, secondaryCol, true);

        if (hasThirdRow) {
            String fitRow3 = clipPlain(font, row3Raw, contentMaxW);
            TrainHudChrome.drawSafeString(context, font, fitRow3, px + 8, py + 32, mutedCol, false);
        }
    }

    private static String resolveRouteTitle(String id) {
        if (auditTitleOverride != null && !auditTitleOverride.isBlank()) {
            return auditTitleOverride.trim();
        }
        AtomicReference<String> mapNameKey = new AtomicReference<>("map." + id + ".name");
        try {
            MapConfig cfg = MapConfig.getInstance();
            if (cfg != null && cfg.getMaps() != null) {
                cfg.getMaps().stream()
                        .filter(map -> map != null && id.equals(map.id) && map.displayName != null)
                        .findFirst()
                        .ifPresent(map -> mapNameKey.set(map.displayName));
            }
        } catch (Throwable ignored) {
        }
        try {
            String localized = Language.getInstance().getOrDefault(mapNameKey.get());
            if (localized != null && !localized.isBlank() && !localized.equals(mapNameKey.get())) {
                return TrainHudChrome.cleanPlainText(Component.literal(localized));
            }
        } catch (Throwable ignored) {
        }
        return id;
    }

    private static String resolveRouteDescription(String id) {
        if (auditDescOverride != null) {
            return auditDescOverride.trim();
        }
        AtomicReference<String> mapDescKey = new AtomicReference<>(
                (mapDescription != null && !mapDescription.isBlank()) ? mapDescription : ("map." + id + ".desc")
        );
        try {
            MapConfig cfg = MapConfig.getInstance();
            if (cfg != null && cfg.getMaps() != null) {
                cfg.getMaps().stream()
                        .filter(map -> map != null && id.equals(map.id) && map.description != null && !map.description.isBlank())
                        .findFirst()
                        .ifPresent(map -> mapDescKey.set(map.description));
            }
        } catch (Throwable ignored) {
        }
        String keyOrLiteral = mapDescKey.get();
        if (keyOrLiteral == null || keyOrLiteral.isBlank()) {
            return "";
        }
        try {
            String localized = Language.getInstance().getOrDefault(keyOrLiteral);
            if (localized != null && !localized.isBlank() && !localized.equals("map." + id + ".desc")) {
                String clean = TrainHudChrome.cleanPlainText(Component.literal(localized))
                        .replace('\n', ' ')
                        .replace('\r', ' ')
                        .trim();
                if (!clean.equals(keyOrLiteral) || !keyOrLiteral.startsWith("map.")) {
                    return clean;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String resolveActiveModeName() {
        try {
            if (SREClient.gameComponent != null && SREClient.gameComponent.getGameMode() != null) {
                Component modeName = SREClient.gameComponent.getGameMode().getName();
                if (modeName != null) {
                    return TrainHudChrome.cleanPlainText(modeName);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String resolveRouteAuthor() {
        if (auditAuthorOverride != null) {
            return auditAuthorOverride.trim();
        }
        if (mapAuthor != null && !mapAuthor.isBlank()) {
            return mapAuthor.trim().replace("  ", " ").replace(" ", " · ");
        }
        return DEFAULT_ROUTE_ARCHITECTS;
    }

    private static String translateOrFallback(String key, String fallback) {
        try {
            Language lang = Language.getInstance();
            if (lang != null && lang.has(key)) {
                return lang.getOrDefault(key);
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static String clipPlain(Font font, @Nullable String raw, int maxWidth) {
        if (raw == null || raw.isEmpty() || maxWidth <= 0) {
            return "";
        }
        if (font.width(raw) <= maxWidth) {
            return raw;
        }
        String dots = "..";
        int dw = font.width(dots);
        if (maxWidth <= dw) {
            return font.plainSubstrByWidth(raw, maxWidth);
        }
        return font.plainSubstrByWidth(raw, maxWidth - dw) + dots;
    }

    public static void setMapDetails(String mapId, String mapDescription, String mapAuthor) {
        clearAuditOverrides();
        MapDetailsRenderer.mapId = mapId != null ? mapId : "";
        MapDetailsRenderer.mapDescription = mapDescription != null ? mapDescription : "";
        MapDetailsRenderer.mapAuthor = mapAuthor != null ? mapAuthor : "";
        displayStartTime = System.currentTimeMillis() + (GameConstants.FADE_TIME / 20L) * 1000L;
    }

    public static void setMapDetails(String mapId, String mapDescription) {
        setMapDetails(mapId, mapDescription, "");
    }

    public static void clearMapDetails() {
        mapId = "";
        mapDescription = "";
        mapAuthor = "";
        clearAuditOverrides();
    }

    public static void triggerMapDetails(String mapId) {
        AtomicReference<String> description = new AtomicReference<>("");
        AtomicReference<String> author = new AtomicReference<>("");
        try {
            MapConfig cfg = MapConfig.getInstance();
            if (cfg != null && cfg.getMaps() != null) {
                cfg.getMaps().stream().filter(map -> map != null && map.id.equals(mapId)).findFirst().ifPresent(map -> {
                    description.set(map.description != null ? map.description : "");
                    author.set("allinTOKYO canyuesama haiman wifi_left guanzheqwq biantwin Luo_Ye_Ruo_Shui");
                });
            }
        } catch (Throwable ignored) {
        }
        setMapDetails(mapId, description.get(), author.get());
    }
}
