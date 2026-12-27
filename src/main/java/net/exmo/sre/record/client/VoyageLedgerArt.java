// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.Arrays;
import java.util.Locale;

/**
 * Procedural 2D Art Deco visual primitives and vintage sealing-wax color palette
 * for {@link MatchRecordsScreen} ("Star-Night Express · Voyage Ledger & Incident Logbook").
 *
 * <p>100% procedural immediate-mode geometry ({@code DefaultVertexFormat.POSITION_COLOR}),
 * exact {@link NocturnalUiMotion#CHAMFER_INSET_K} mitered 45-degree borders, Level -1 guilloche
 * security wells, zero texture-atlas consumption, strict 1.0x integer-pixel typography, and full
 * {@link SleeperModalChrome#isLowMotion()} compatibility.</p>
 */
public final class VoyageLedgerArt {

    // ==================== 1. Surface & Brass Tokens ====================

    /** Pure black ~35% neutral backdrop dim (zero 1.21 Gaussian blur). */
    public static final int BACKDROP_DIM_ALPHA = 0x59;

    /** High-opacity (>= 95.7%) deep sapphire / midnight-ink outer shell gradient. */
    public static final int SHELL_TOP = 0xF4121C32;
    public static final int SHELL_BOTTOM = 0xF8090F1D;
    public static final int SHELL_SHEEN = 0x1E263D6B;

    /** Single-row 26px obsidian nameplate header & 28px integrated bottom action dock. */
    public static final int HEADER_BG_TOP = 0xFF070B16;
    public static final int HEADER_BG_BOT = 0xFF0A1020;
    public static final int DOCK_BG_TOP = 0xB8060A14;
    public static final int DOCK_BG_BOT = 0xD8050811;

    /** Recessed deep-indigo velvet wells (high opacity to block chat/watermark bleed). */
    public static final int WELL_LEFT_TOP = 0xE6060A15;
    public static final int WELL_LEFT_BOT = 0xF0080D1B;
    public static final int WELL_RIGHT_TOP = 0xEA070C18;
    public static final int WELL_RIGHT_BOT = 0xF2080E1D;
    public static final int WELL_BORDER = 0x4C8A6A35;

    /** Brushed Orient Brass double-border tokens. */
    public static final int BRASS_HI = 0xFFF4D894;
    public static final int BRASS = 0xFFD0A658;
    public static final int BRASS_INNER = 0x668A6A35;
    public static final int BRASS_DIM = 0xFF8A6A35;
    public static final int BRASS_DARK = 0xFF47371F;

    /** Typography hierarchy (strictly >= #9AA7BE for operational hints). */
    public static final int TEXT_CHAMPAGNE = 0xFFF4EAD2;
    public static final int TEXT_IVORY = 0xFFECE3CE;
    public static final int TEXT_SILVER_BLUE = 0xFFA3B1C8;
    public static final int TEXT_MUTED_BLUE = 0xFF7E8CA6;
    public static final int TEXT_DISABLED = 0xFF5F6778;

    // ==================== 2. Low-Saturation Vintage Ink / Sealing-Wax Palette ====================

    /** Innocent / Passenger Pine Green (#47B384). */
    public static final int INK_INNOCENT = 0xFF47B384;
    /** Vigilante Peacock Blue (#4FA7C4). */
    public static final int INK_VIGILANTE = 0xFF4FA7C4;
    /** Neutral Amber Gold (#E0A445). */
    public static final int INK_NEUTRAL = 0xFFE0A445;
    /** Killer-aligned Neutral Crimson Violet (#A978D4). */
    public static final int INK_KILLER_NEUTRAL = 0xFFA978D4;
    /** Killer Wine Ruby (#D45560). */
    public static final int INK_KILLER = 0xFFD45560;
    /** Unknown / Neutral Bronze (#9A8258) & No-Winner Dark Bronze (#7A623E). */
    public static final int INK_UNKNOWN = 0xFF9A8258;
    public static final int INK_NO_WINNER = 0xFF7A623E;

    public static final float SHELL_CHAMFER = 6.0f;

    public enum ButtonStyle {
        PRIMARY,
        SECONDARY,
        DANGER,
        ICON
    }

    public record EventNodeVisual(int color, boolean diamond) {
    }

    private VoyageLedgerArt() {
    }

    // ==================== 3. Semantic Color & Component Sanitization ====================

    public static int factionInkColor(int faction) {
        return switch (faction) {
            case 1 -> INK_INNOCENT;
            case 2 -> INK_NEUTRAL;
            case 3 -> INK_KILLER_NEUTRAL;
            case 4 -> INK_KILLER;
            case 5 -> INK_VIGILANTE;
            default -> INK_UNKNOWN;
        };
    }

    /**
     * Lifts dark custom role/faction inks via HSL hue-preserving brightening while keeping
     * vivid chroma ({@code 0.68..0.88}) so deep killer crimson never turns into pastel pink.
     */
    public static int brightenFactionInk(int rgbOrArgb) {
        return NocturnalUiMotion.liftColorHsl(rgbOrArgb, 0.54f, 0.68f, 0.88f);
    }

    public static int resolveWinnerAccent(@Nullable String winningTeam, @Nullable Component winningTitle) {
        if (winningTeam != null && !winningTeam.isBlank()) {
            String key = winningTeam.trim().toLowerCase(Locale.ROOT);
            if (key.contains("vigilante")) {
                return INK_VIGILANTE;
            }
            if (key.contains("neutral_for_killer") || key.contains("accomplice") || key.contains("conspirator")) {
                return INK_KILLER_NEUTRAL;
            }
            if (key.contains("killer") || key.contains("murder") || key.contains("wolf") || key.contains("impostor")) {
                return INK_KILLER;
            }
            if (key.contains("innocent") || key.contains("civilian") || key.contains("passenger")) {
                return INK_INNOCENT;
            }
            if (key.contains("neutral") || key.contains("loose") || key.contains("fool")
                    || key.contains("jester") || key.contains("lover")) {
                return INK_NEUTRAL;
            }
        }
        if (winningTitle != null) {
            TextColor tc = winningTitle.getStyle().getColor();
            if (tc != null) {
                int mapped = remapRgbToVintage(tc.getValue());
                if ((mapped & 0x00FFFFFF) != (TEXT_IVORY & 0x00FFFFFF)
                        && (mapped & 0x00FFFFFF) != (TEXT_SILVER_BLUE & 0x00FFFFFF)) {
                    return 0xFF000000 | (mapped & 0x00FFFFFF);
                }
            }
            String plain = StringUtil.stripColor(winningTitle.getString()).toLowerCase(Locale.ROOT);
            if (!plain.isBlank()) {
                if (plain.contains("无获胜") || plain.contains("no winner") || plain.contains("平局") || plain.contains("draw")) {
                    return INK_NO_WINNER;
                }
                if (plain.contains("义警") || plain.contains("vigilante")) {
                    return INK_VIGILANTE;
                }
                if (plain.contains("杀手") || plain.contains("凶手") || plain.contains("killer") || plain.contains("狼")) {
                    return INK_KILLER;
                }
                if (plain.contains("平民") || plain.contains("乘客") || plain.contains("好人")
                        || plain.contains("innocent") || plain.contains("passenger") || plain.contains("civilian")) {
                    return INK_INNOCENT;
                }
                if (plain.contains("中立") || plain.contains("小丑") || plain.contains("愚者") || plain.contains("neutral")) {
                    return INK_NEUTRAL;
                }
            }
            return BRASS;
        }
        return (winningTeam != null && !winningTeam.isBlank()) ? BRASS : INK_NO_WINNER;
    }

    public static EventNodeVisual classifyEventNode(@Nullable String eventType, boolean hidden) {
        if (eventType != null) {
            String t = eventType.trim().toUpperCase(Locale.ROOT);
            if (t.contains("KILL") || t.contains("POISON") || t.contains("DETONATE") || t.contains("ARMOR_BREAK")) {
                return new EventNodeVisual(INK_KILLER, true);
            }
            if (t.equals("STORE_BUY") || t.contains("TASK") || t.contains("ECON") || t.contains("COIN")) {
                return new EventNodeVisual(INK_NEUTRAL, true);
            }
            if (t.equals("GAME_START") || t.equals("GAME_END") || t.equals("CHANGE_ROLE")
                    || t.equals("PLAYER_REVIVAL") || t.startsWith("BLACKOUT")) {
                return new EventNodeVisual(INK_VIGILANTE, true);
            }
        }
        if (hidden) {
            return new EventNodeVisual(INK_NEUTRAL, false);
        }
        return new EventNodeVisual(BRASS, false);
    }

    /**
     * Remaps harsh vanilla Minecraft neon colors (such as {@code #55FF55} or {@code #FF5555})
     * and overly dark / hyper-saturated custom colors into the Star-Night Express low-saturation
     * vintage sealing-wax palette.
     */
    public static int remapRgbToVintage(int rgb24) {
        int c = rgb24 & 0x00FFFFFF;
        return switch (c) {
            case 0x55FF55, 0x00AA00, 0x00FF00, 0x00BC16 -> INK_INNOCENT & 0x00FFFFFF;
            case 0xFF5555, 0xAA0000, 0xFF0000 -> INK_KILLER & 0x00FFFFFF;
            case 0x55FFFF, 0x00AAAA, 0x5555FF -> INK_VIGILANTE & 0x00FFFFFF;
            case 0x0000AA -> 0x6A90C8;
            case 0xFFFF55, 0xFFAA00 -> INK_NEUTRAL & 0x00FFFFFF;
            case 0xFF55FF, 0xAA00AA -> INK_KILLER_NEUTRAL & 0x00FFFFFF;
            case 0xFFFFFF -> TEXT_IVORY & 0x00FFFFFF;
            case 0xAAAAAA -> TEXT_SILVER_BLUE & 0x00FFFFFF;
            case 0x555555, 0x000000 -> TEXT_MUTED_BLUE & 0x00FFFFFF;
            default -> {
                int r = (c >>> 16) & 0xFF;
                int g = (c >>> 8) & 0xFF;
                int b = c & 0xFF;
                if (g >= 220 && r <= 110 && b <= 110) {
                    yield INK_INNOCENT & 0x00FFFFFF;
                }
                if (r >= 230 && g <= 95 && b <= 95) {
                    yield INK_KILLER & 0x00FFFFFF;
                }
                int max = Math.max(r, Math.max(g, b));
                int min = Math.min(r, Math.min(g, b));
                if (max == 0) {
                    yield TEXT_MUTED_BLUE & 0x00FFFFFF;
                }
                float v = max / 255.0f;
                float s = (max - min) / (float) max;
                if (s <= 0.72f && v >= 0.45f) {
                    yield c;
                }
                if (v < 0.45f && s >= 0.55f) {
                    // Preserve hue & vintage chroma on dark faction colors (e.g. deep killer crimson) via HSL lift
                    int lifted = NocturnalUiMotion.liftColorHsl(c, 0.52f, 0.45f, 0.54f) & 0x00FFFFFF;
                    yield lifted;
                }
                float[] hsv = rgbToHsv(r, g, b);
                if (hsv[1] > 0.72f) {
                    hsv[1] = Math.min(0.68f, 0.60f + (hsv[1] - 0.72f) * 0.28f);
                }
                if (hsv[2] < 0.45f) {
                    hsv[2] = 0.52f + hsv[2] * 0.28f;
                }
                yield hsvToRgb(hsv[0], hsv[1], hsv[2]);
            }
        };
    }

    private static float[] rgbToHsv(int r, int g, int b) {
        float rf = r / 255.0f;
        float gf = g / 255.0f;
        float bf = b / 255.0f;
        float max = Math.max(rf, Math.max(gf, bf));
        float min = Math.min(rf, Math.min(gf, bf));
        float d = max - min;
        float h = 0.0f;
        if (d > 1.0e-5f) {
            if (max == rf) {
                h = ((gf - bf) / d) % 6.0f;
            } else if (max == gf) {
                h = ((bf - rf) / d) + 2.0f;
            } else {
                h = ((rf - gf) / d) + 4.0f;
            }
            h /= 6.0f;
            if (h < 0.0f) {
                h += 1.0f;
            }
        }
        float s = max <= 1.0e-5f ? 0.0f : (d / max);
        return new float[]{h, s, max};
    }

    private static int hsvToRgb(float h, float s, float v) {
        if (s <= 1.0e-5f) {
            int gray = Mth.clamp(Math.round(v * 255.0f), 0, 255);
            return (gray << 16) | (gray << 8) | gray;
        }
        float hf = (h - (float) Math.floor(h)) * 6.0f;
        int sector = (int) Math.floor(hf);
        float f = hf - sector;
        float p = v * (1.0f - s);
        float q = v * (1.0f - s * f);
        float t = v * (1.0f - s * (1.0f - f));
        float rf, gf, bf;
        switch (sector) {
            case 0 -> { rf = v; gf = t; bf = p; }
            case 1 -> { rf = q; gf = v; bf = p; }
            case 2 -> { rf = p; gf = v; bf = t; }
            case 3 -> { rf = p; gf = q; bf = v; }
            case 4 -> { rf = t; gf = p; bf = v; }
            default -> { rf = v; gf = p; bf = q; }
        }
        int ri = Mth.clamp(Math.round(rf * 255.0f), 0, 255);
        int gi = Mth.clamp(Math.round(gf * 255.0f), 0, 255);
        int bi = Mth.clamp(Math.round(bf * 255.0f), 0, 255);
        return (ri << 16) | (gi << 8) | bi;
    }

    public static MutableComponent vintageRestyle(@Nullable Component component, int defaultArgb) {
        if (component == null) {
            return Component.empty();
        }
        ComponentContents contents = component.getContents();
        MutableComponent copy;
        if (contents instanceof TranslatableContents tc) {
            Object[] origArgs = tc.getArgs();
            Object[] newArgs = new Object[origArgs.length];
            for (int i = 0; i < origArgs.length; i++) {
                if (origArgs[i] instanceof Component argComp) {
                    newArgs[i] = vintageRestyle(argComp, defaultArgb);
                } else {
                    newArgs[i] = origArgs[i];
                }
            }
            copy = Component.translatableWithFallback(tc.getKey(), tc.getFallback(), newArgs);
        } else {
            String rawStr = contents.toString();
            if ("empty".equals(rawStr) && component.getString().isEmpty() && component.getSiblings().isEmpty()) {
                return Component.empty();
            }
            copy = component.plainCopy();
            String literal = copy.getString();
            if (literal.indexOf('\u00A7') >= 0) {
                copy = Component.literal(StringUtil.stripColor(literal));
            }
        }

        Style style = component.getStyle();
        TextColor tc = style.getColor();
        int targetRgb = tc != null ? remapRgbToVintage(tc.getValue()) : (defaultArgb & 0x00FFFFFF);
        Style newStyle = style.withColor(TextColor.fromRgb(targetRgb)).withBold(false);
        copy.setStyle(newStyle);

        for (Component sibling : component.getSiblings()) {
            copy.append(vintageRestyle(sibling, 0xFF000000 | targetRgb));
        }
        return copy;
    }

    public static String cleanSingleLine(@Nullable Component component) {
        if (component == null) {
            return "";
        }
        return TrainHudChrome.cleanPlainText(component);
    }

    public static String truncate(Font font, @Nullable String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        int ew = font.width(ellipsis);
        if (maxWidth <= ew) {
            return font.plainSubstrByWidth(text, maxWidth);
        }
        return font.plainSubstrByWidth(text, maxWidth - ew) + ellipsis;
    }

    public static int withAlpha(int rgb, int alpha) {
        return ((Mth.clamp(alpha, 0, 255)) << 24) | (rgb & 0x00FFFFFF);
    }

    // ==================== 4. High-Level Procedural Chrome Primitives ====================

    public static void drawNeutralBackdrop(GuiGraphics g, int screenW, int screenH, long openedAtMs) {
        float fade = 1.0f;
        if (!SleeperModalChrome.isMotionDisabled() && openedAtMs > 0L) {
            float t = Mth.clamp((Util.getMillis() - openedAtMs) / 110.0f, 0.0f, 1.0f);
            float inv = 1.0f - t;
            fade = 1.0f - inv * inv * inv;
        }
        NocturnalUiMotion.drawDitheredBackdrop(
                g, screenW, screenH, (BACKDROP_DIM_ALPHA / 255.0f) * fade, (0x24 / 255.0f) * fade);
    }

    public static void drawLedgerShell(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            int headerH,
            int dockH
    ) {
        float c = SHELL_CHAMFER;
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        Batch geo = Batch.begin(g);

        // 1) Ambient drop shadow (no blur shader, bounded spread so compact 480x270 never touches hotbar)
        boolean compactHeight = h < 220;
        if (lowMotion) {
            float down = compactHeight ? 1.8f : 2.5f;
            geo.chamferOctagonV(x - 1.5f, y + 1.5f, w + 3.0f, h + down,
                    NocturnalUiMotion.outerChamfer(c, 1.5f), 0x36000000, 0x36000000);
        } else {
            int steps = compactHeight ? 3 : 4;
            float stepScale = compactHeight ? 1.2f : 1.7f;
            for (int i = steps; i >= 1; i--) {
                float sp = i * stepScale;
                int sa = Math.round(30.0f * (steps + 1 - i) / (float) steps);
                int sc = sa << 24;
                geo.chamferOctagonV(x - sp * 0.45f, y + sp * 0.45f + 0.8f, w + sp * 0.9f, h + sp * 0.45f,
                        NocturnalUiMotion.outerChamfer(c, sp * 0.45f), sc, sc);
            }
        }

        // 2) Main high-opacity (>= 95.7%) deep midnight-sapphire casket plate
        geo.chamferOctagonV(x, y, w, h, c, SHELL_TOP, SHELL_BOTTOM);

        // 3) Single-layer top obsidian nameplate header (~26px) with exact inner chamfer
        float crownC = NocturnalUiMotion.innerChamfer(c, 1.0f);
        geo.topCrownOctagonV(x + 1.0f, y + 1.0f, w - 2.0f, headerH - 1.0f, crownC,
                HEADER_BG_TOP, HEADER_BG_BOT);
        geo.rectV(x + 2.0f, y + headerH, x + w - 2.0f, y + headerH + 12.0f, SHELL_SHEEN, 0x00121C32);

        // Header bottom double brass divider beam + center diamond lock
        float hy = y + headerH;
        geo.rect(x + 3.0f, hy - 0.5f, x + w - 3.0f, hy + 0.45f, 0xC4D0A658);
        geo.rect(x + 3.0f, hy + 0.45f, x + w - 3.0f, hy + 1.35f, 0x66000000);
        geo.rect(x + 7.0f, hy + 1.35f, x + w - 7.0f, hy + 1.95f, 0x508A6A35);
        geo.diamond(x + w * 0.5f, hy + 0.2f, 2.6f, 2.4f, BRASS_HI);

        // 4) Integrated bottom action dock (~28px) with exact inner chamfer
        float dy = y + h - dockH;
        geo.bottomCrownOctagonV(x + 1.0f, dy, w - 2.0f, dockH - 1.0f, crownC,
                DOCK_BG_TOP, DOCK_BG_BOT);
        geo.rect(x + 3.0f, dy - 0.5f, x + w - 3.0f, dy + 0.4f, 0x888A6A35);
        geo.rect(x + 6.0f, dy + 0.4f, x + w - 6.0f, dy + 1.2f, 0x44000000);

        // 5) Exact CHAMFER_INSET_K 45-degree octagonal dual antique brushed-brass border
        geo.chamferOutline(x, y, w, h, c, 1.15f, BRASS, BRASS_HI, BRASS_DARK);
        float innerInset = 2.4f;
        geo.chamferOutline(
                x + innerInset, y + innerInset, w - innerInset * 2.0f, h - innerInset * 2.0f,
                NocturnalUiMotion.innerChamfer(c, innerInset), 0.70f,
                BRASS_INNER, BRASS_INNER, 0x4C47371F);

        // 6) 4 corner Art Deco stepped brass flourishes & seated diamond micro-rivets
        drawCornerRivetFlourish(geo, x + 5.4f, y + 5.4f, 1.0f, 1.0f);
        drawCornerRivetFlourish(geo, x + w - 5.4f, y + 5.4f, -1.0f, 1.0f);
        drawCornerRivetFlourish(geo, x + 5.4f, y + h - 5.4f, 1.0f, -1.0f);
        drawCornerRivetFlourish(geo, x + w - 5.4f, y + h - 5.4f, -1.0f, -1.0f);

        geo.end();
    }

    private static void drawCornerRivetFlourish(Batch geo, float ox, float oy, float dx, float dy) {
        int hi = dy > 0.0f ? BRASS_HI : BRASS;
        int mid = 0x8AA88344;
        geo.line(ox, oy + dy * 2.8f, ox, oy + dy * 9.8f, 0.8f, mid);
        geo.line(ox + dx * 2.8f, oy, ox + dx * 9.8f, oy, 0.8f, mid);
        geo.line(ox + dx * 2.1f, oy + dy * 4.2f, ox + dx * 2.1f, oy + dy * 7.6f, 0.6f, BRASS_INNER);
        geo.line(ox + dx * 4.2f, oy + dy * 2.1f, ox + dx * 7.6f, oy + dy * 2.1f, 0.6f, BRASS_INNER);
        geo.diamond(ox + dx * 2.2f, oy + dy * 2.2f + 0.35f, 1.9f, 1.9f, BRASS_DARK);
        geo.diamond(ox + dx * 2.2f, oy + dy * 2.2f, 1.4f, 1.4f, hi);
    }

    public static void drawRecessedWell(GuiGraphics g, int x, int y, int w, int h, boolean rightPane) {
        int top = rightPane ? WELL_RIGHT_TOP : WELL_LEFT_TOP;
        int bot = rightPane ? WELL_RIGHT_BOT : WELL_LEFT_BOT;
        float chamfer = 3.0f;
        Batch geo = Batch.begin(g);
        geo.chamferOctagonV(x, y, w, h, chamfer, top, bot);
        geo.appendGuillocheWaves(x, y, w, h, NocturnalUiMotion.GUILLOCHE_BRASS_INK);
        float ic = NocturnalUiMotion.innerChamfer(chamfer, 0.8f);
        geo.rectV(x + 0.8f + ic, y + 0.8f, x + w - 0.8f - ic, y + 3.2f, 0x5E000000, 0x00000000);
        geo.rectH(x + 0.8f, y + 0.8f + ic, x + 2.8f, y + h - 0.8f - ic, 0x42000000, 0x00000000);
        geo.chamferOutline(x, y, w, h, chamfer, 0.85f, WELL_BORDER, 0x4247371F, 0x5E8A6A35);
        geo.end();
    }

    public static void drawChamferedPill(
            GuiGraphics g,
            float x,
            float y,
            float w,
            float h,
            float chamfer,
            int bgTop,
            int bgBot,
            int borderArgb
    ) {
        Batch geo = Batch.begin(g);
        geo.chamferOctagonV(x, y, w, h, chamfer, bgTop, bgBot);
        if ((borderArgb >>> 24) > 0) {
            geo.chamferOutline(x, y, w, h, chamfer, 0.78f, borderArgb, borderArgb, borderArgb);
        }
        geo.end();
    }

    public static void drawChamferedButton(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            String label,
            ButtonStyle style,
            boolean active,
            boolean hovered
    ) {
        boolean hl = active && hovered;
        int top;
        int bot;
        int bdrTop;
        int bdrSide;
        int bdrBot;
        int txt;

        if (!active) {
            top = 0x940D1322;
            bot = 0xA4080C17;
            bdrTop = bdrSide = bdrBot = 0x44686052;
            txt = TEXT_DISABLED;
        } else {
            switch (style) {
                case PRIMARY -> {
                    top = hl ? 0xF42B4272 : 0xEE1E3056;
                    bot = hl ? 0xF81A2A4D : 0xF4121E39;
                    bdrTop = BRASS_HI;
                    bdrSide = hl ? BRASS_HI : BRASS;
                    bdrBot = hl ? BRASS_DIM : BRASS_DARK;
                    txt = hl ? BRASS_HI : TEXT_CHAMPAGNE;
                }
                case DANGER -> {
                    top = hl ? 0xF058202A : 0xE63D151D;
                    bot = hl ? 0xF4391219 : 0xEC260B11;
                    int crimsonRim = brightenFactionInk(INK_KILLER);
                    bdrTop = hl ? 0xFFFF98A0 : crimsonRim;
                    bdrSide = hl ? crimsonRim : INK_KILLER;
                    bdrBot = 0xFF6B222A;
                    txt = hl ? TEXT_CHAMPAGNE : 0xFFF2B6BC;
                }
                case ICON -> {
                    top = hl ? 0xE6263861 : 0xB80E162B;
                    bot = hl ? 0xEE172442 : 0xCC090E1C;
                    bdrTop = hl ? BRASS_HI : 0xAA8A6A35;
                    bdrSide = hl ? BRASS : 0x888A6A35;
                    bdrBot = hl ? BRASS_DIM : 0x6647371F;
                    txt = hl ? BRASS_HI : TEXT_SILVER_BLUE;
                }
                default -> {
                    top = hl ? 0xEC213259 : 0xE014203B;
                    bot = hl ? 0xF214203C : 0xEA0C1325;
                    bdrTop = hl ? BRASS_HI : BRASS;
                    bdrSide = hl ? BRASS : 0x998A6A35;
                    bdrBot = hl ? BRASS_DIM : BRASS_DARK;
                    txt = hl ? TEXT_CHAMPAGNE : TEXT_SILVER_BLUE;
                }
            }
        }

        float c = style == ButtonStyle.ICON ? 2.2f : 2.8f;
        float bdrThickness = hl ? 1.05f : 0.85f;
        Batch geo = Batch.begin(g);
        geo.chamferOctagonV(x, y, w, h, c, top, bot);
        if (active) {
            int specAlpha = hl ? 0x42 : 0x22;
            float ic = NocturnalUiMotion.innerChamfer(c, bdrThickness);
            geo.rect(x + bdrThickness + ic, y + bdrThickness, x + w - bdrThickness - ic, y + bdrThickness + 0.75f,
                    withAlpha(BRASS_HI, specAlpha));
        }
        geo.chamferOutline(x, y, w, h, c, bdrThickness, bdrSide, bdrTop, bdrBot);
        if (style == ButtonStyle.PRIMARY && active && w >= 58) {
            if (h >= 16) {
                float inset = 1.9f;
                geo.chamferOutline(x + inset, y + inset, w - inset * 2.0f, h - inset * 2.0f,
                        NocturnalUiMotion.innerChamfer(c, inset), 0.55f,
                        BRASS_INNER, BRASS_INNER, 0x3847371F);
            }
            geo.diamond(x + 6.0f, y + h * 0.5f, 1.6f, 1.6f, bdrTop);
            geo.diamond(x + w - 6.0f, y + h * 0.5f, 1.6f, 1.6f, bdrTop);
        }
        geo.end();

        int maxTextW = style == ButtonStyle.PRIMARY && w >= 58 ? (w - 18) : (w - 6);
        String shown = truncate(font, label, Math.max(6, maxTextW));
        int tx = x + (w - font.width(shown)) / 2;
        int ty = y + (h - 8) / 2;
        NocturnalUiMotion.drawSafeString(g, font, shown, tx, ty, txt, active && style != ButtonStyle.ICON);
    }

    public static void drawHeaderRailWings(
            GuiGraphics g,
            int leftStart,
            int titleLeft,
            int titleRight,
            int rightEnd,
            float cy
    ) {
        Batch geo = Batch.begin(g);
        float leftSpan = (titleLeft - 7) - (leftStart + 4);
        if (leftSpan >= 18.0f) {
            float x0 = leftStart + 4.0f;
            float x1 = titleLeft - 7.0f;
            geo.rectH(x0, cy - 0.35f, x1, cy + 0.35f, 0x10D0A658, 0x62D0A658);
            if (leftSpan >= 42.0f) {
                geo.rectH(x0 + 12.0f, cy - 2.1f, x1 - 4.0f, cy - 1.55f, 0x008A6A35, 0x388A6A35);
                geo.rectH(x0 + 12.0f, cy + 1.55f, x1 - 4.0f, cy + 2.1f, 0x008A6A35, 0x388A6A35);
            }
            geo.diamond(x1 + 1.8f, cy, 1.4f, 1.4f, 0x99D0A658);
        }
        float rightSpan = (rightEnd - 4) - (titleRight + 7);
        if (rightSpan >= 18.0f) {
            float x0 = titleRight + 7.0f;
            float x1 = rightEnd - 4.0f;
            geo.rectH(x0, cy - 0.35f, x1, cy + 0.35f, 0x62D0A658, 0x10D0A658);
            if (rightSpan >= 42.0f) {
                geo.rectH(x0 + 4.0f, cy - 2.1f, x1 - 12.0f, cy - 1.55f, 0x388A6A35, 0x008A6A35);
                geo.rectH(x0 + 4.0f, cy + 1.55f, x1 - 12.0f, cy + 2.1f, 0x388A6A35, 0x008A6A35);
            }
            geo.diamond(x0 - 1.8f, cy, 1.4f, 1.4f, 0x99D0A658);
        }
        geo.end();
    }

    public static void drawModeToggleCapsule(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            String label,
            boolean expandedActive,
            boolean hovered
    ) {
        int top = expandedActive
                ? (hovered ? 0xF42D4474 : 0xF022355C)
                : (hovered ? 0xEC1C2C4E : 0xE0111A32);
        int bot = expandedActive
                ? (hovered ? 0xF81B2B4E : 0xF414213E)
                : (hovered ? 0xF2121D36 : 0xEA0A1020);
        int bdrTop = expandedActive
                ? BRASS_HI
                : (hovered ? BRASS_HI : 0xBD8A6A35);
        int bdrSide = expandedActive
                ? BRASS_HI
                : (hovered ? BRASS : 0x9E8A6A35);
        int bdrBot = expandedActive
                ? BRASS
                : (hovered ? BRASS_DIM : 0x7E8A6A35);
        int gem = expandedActive ? BRASS_HI : (hovered ? BRASS : TEXT_SILVER_BLUE);
        int txt = expandedActive ? BRASS_HI : (hovered ? TEXT_CHAMPAGNE : TEXT_SILVER_BLUE);

        String bodyText = label != null ? label.trim() : "";
        String keyBadge = null;
        if (bodyText.endsWith(" [D]") && w >= 54) {
            bodyText = bodyText.substring(0, bodyText.length() - 4).trim();
            keyBadge = "D";
        }

        int keyW = keyBadge != null ? (font.width(keyBadge) + 7) : 0;
        int keyH = Math.max(10, h - 5);
        int keyX = x + w - 4 - keyW;
        int keyY = y + (h - keyH) / 2;

        Batch geo = Batch.begin(g);
        geo.chamferOctagonV(x, y, w, h, 2.8f, top, bot);
        if (expandedActive) {
            geo.rect(x + 3.0f, y + 0.9f, x + w - 3.0f, y + 1.85f, 0x42F4D894);
            geo.rectH(x + 1.5f, y + 1.5f, x + w * 0.45f, y + h - 1.5f, 0x22F4D894, 0x0014213E);
        }
        geo.chamferOutline(x, y, w, h, 2.8f, (expandedActive || hovered) ? 1.0f : 0.8f, bdrSide, bdrTop, bdrBot);

        float gemCx = x + 7.2f;
        float gemCy = y + h * 0.5f;
        if (expandedActive) {
            geo.diamond(gemCx, gemCy, 3.3f, 3.3f, 0x3EF4D894);
            geo.diamond(gemCx, gemCy, 2.1f, 2.1f, gem);
        } else {
            geo.hollowDiamond(gemCx, gemCy, 2.2f, 2.2f, 0.8f, gem);
        }

        if (keyBadge != null) {
            int kBg = expandedActive ? 0xD8131E38 : 0xCC080D1B;
            int kBdr = expandedActive ? 0xCC8A6A35 : 0x778A6A35;
            geo.chamferOctagonV(keyX, keyY, keyW, keyH, 1.6f, kBg, kBg);
            geo.chamferOutline(keyX, keyY, keyW, keyH, 1.6f, 0.65f, kBdr, kBdr, kBdr);
        }
        geo.end();

        int textLeft = x + 13;
        int textRight = keyBadge != null ? (keyX - 3) : (x + w - 4);
        int availW = Math.max(10, textRight - textLeft);
        String shown = truncate(font, bodyText, availW);
        int tx = textLeft + Math.max(0, (availW - font.width(shown)) / 2);
        int ty = y + (h - 8) / 2;
        NocturnalUiMotion.drawSafeString(g, font, shown, tx, ty, txt, expandedActive);

        if (keyBadge != null) {
            int kx = keyX + (keyW - font.width(keyBadge)) / 2;
            int ky = keyY + (keyH - 8) / 2;
            NocturnalUiMotion.drawSafeString(g, font, keyBadge, kx, ky,
                    expandedActive ? BRASS_HI : (hovered ? BRASS_HI : BRASS), false);
        }
    }

    /**
     * Draws a 3px fine brushed-brass scrollbar ONLY when {@code maxScroll > 0}.
     */
    public static void drawFineBrassScrollbar(
            GuiGraphics g,
            int x,
            int y,
            int h,
            float scrollOffset,
            int maxScroll,
            int totalContentH,
            boolean hoveredOrDragging
    ) {
        if (maxScroll <= 0 || h <= 8) {
            return;
        }
        float rw = 3.0f;
        float ratio = Mth.clamp((float) h / Math.max(1.0f, (float) totalContentH), 0.06f, 1.0f);
        float thumbH = Math.max(16.0f, h * ratio);
        float travel = Math.max(0.0f, h - thumbH);
        float thumbY = y + Mth.clamp(scrollOffset / Math.max(1.0f, (float) maxScroll), 0.0f, 1.0f) * travel;

        Batch geo = Batch.begin(g);
        geo.rect(x, y, x + rw, y + h, 0x8C04070E);
        geo.rect(x + 0.4f, y, x + rw - 0.4f, y + h, 0x268A6A35);
        int tTop = hoveredOrDragging ? BRASS_HI : BRASS;
        int tBot = hoveredOrDragging ? BRASS : BRASS_DIM;
        geo.rectV(x, thumbY, x + rw, thumbY + thumbH, tTop, tBot);
        geo.rect(x + 0.4f, thumbY + 0.5f, x + rw - 0.4f, Math.min(thumbY + thumbH, thumbY + 2.0f), 0x55FFFFFF);
        geo.end();
    }

    public static void drawEmptyPostmark(GuiGraphics g, int cx, int cy) {
        Batch geo = Batch.begin(g);
        int ringOuter = 0x778A6A35;
        int ringInner = 0x488A6A35;
        int accent = 0xAAC8A25A;
        geo.ring(cx, cy, 12.2f, 13.4f, 20, ringOuter);
        geo.ring(cx, cy, 8.8f, 9.6f, 16, ringInner);
        geo.line(cx - 20.0f, cy - 3.0f, cx - 14.5f, cy - 3.0f, 0.8f, ringInner);
        geo.line(cx - 22.0f, cy, cx - 14.5f, cy, 0.9f, ringOuter);
        geo.line(cx - 20.0f, cy + 3.0f, cx - 14.5f, cy + 3.0f, 0.8f, ringInner);
        geo.line(cx + 14.5f, cy - 3.0f, cx + 20.0f, cy - 3.0f, 0.8f, ringInner);
        geo.line(cx + 14.5f, cy, cx + 22.0f, cy, 0.9f, ringOuter);
        geo.line(cx + 14.5f, cy + 3.0f, cx + 20.0f, cy + 3.0f, 0.8f, ringInner);
        geo.hollowDiamond(cx, cy, 4.6f, 4.6f, 0.9f, accent);
        geo.diamond(cx, cy, 1.9f, 1.9f, BRASS_HI);
        geo.end();
    }

    public static void drawLocomotiveCrest(GuiGraphics g, int cx, int cy, int accentColor, boolean warning) {
        int wingCol = withAlpha(accentColor, 0x88);
        int coreCol = warning ? INK_KILLER : BRASS_HI;
        Batch geo = Batch.begin(g);
        for (int side = -1; side <= 1; side += 2) {
            geo.line(cx + side * 11.0f, cy - 2.5f, cx + side * 30.0f, cy - 2.5f, 0.9f, wingCol);
            geo.line(cx + side * 13.0f, cy, cx + side * 25.0f, cy, 0.8f, withAlpha(accentColor, 0x5E));
            geo.line(cx + side * 11.0f, cy + 2.5f, cx + side * 19.0f, cy + 2.5f, 0.7f, withAlpha(accentColor, 0x40));
        }
        geo.hollowDiamond(cx, cy, 8.2f, 8.2f, 1.05f, withAlpha(accentColor, 0xB8));
        geo.hollowDiamond(cx, cy, 5.0f, 5.0f, 0.75f, withAlpha(BRASS_HI, 0x66));
        geo.diamond(cx, cy, 2.3f, 2.3f, coreCol);
        geo.end();
    }

    // ==================== 5. Immediate-Mode 2D Vector Quad Batch ====================

    public static final class Batch {
        private final Matrix4f pose;
        private final float alphaMul;
        private float[] pos = new float[256];
        private int[] col = new int[128];
        private int count;

        private Batch(GuiGraphics g) {
            g.flush();
            this.pose = new Matrix4f(g.pose().last().pose());
            this.alphaMul = NocturnalUiMotion.currentUiAlpha();
        }

        public static Batch begin(GuiGraphics g) {
            return new Batch(g);
        }

        public void end() {
            if (count == 0) {
                return;
            }
            BufferBuilder builder = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < count; i++) {
                builder.addVertex(pose, pos[i * 2], pos[i * 2 + 1], 0.0f).setColor(col[i]);
            }
            MeshData mesh = builder.build();
            if (mesh == null) {
                return;
            }
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            try {
                BufferUploader.drawWithShader(mesh);
            } finally {
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.enableCull();
                RenderSystem.disableDepthTest();
                RenderSystem.disableBlend();
            }
        }

        private void v(float x, float y, int argb) {
            int modulated = alphaMul >= 0.999f
                    ? argb
                    : ((Mth.clamp(Math.round(((argb >>> 24) & 0xFF) * alphaMul), 0, 255) << 24) | (argb & 0x00FFFFFF));
            if (count == col.length) {
                col = Arrays.copyOf(col, col.length * 2);
                pos = Arrays.copyOf(pos, pos.length * 2);
            }
            pos[count * 2] = x;
            pos[count * 2 + 1] = y;
            col[count++] = modulated;
        }

        public void quad(float x0, float y0, int c0, float x1, float y1, int c1,
                         float x2, float y2, int c2, float x3, float y3, int c3) {
            v(x0, y0, c0);
            v(x1, y1, c1);
            v(x2, y2, c2);
            v(x3, y3, c3);
        }

        public void tri(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2) {
            quad(x0, y0, c0, x1, y1, c1, x2, y2, c2, x2, y2, c2);
        }

        public void rect(float x0, float y0, float x1, float y1, int c) {
            quad(x0, y0, c, x1, y0, c, x1, y1, c, x0, y1, c);
        }

        public void rectV(float x0, float y0, float x1, float y1, int top, int bot) {
            quad(x0, y0, top, x1, y0, top, x1, y1, bot, x0, y1, bot);
        }

        public void rectH(float x0, float y0, float x1, float y1, int left, int right) {
            quad(x0, y0, left, x1, y0, right, x1, y1, right, x0, y1, left);
        }

        public void line(float x0, float y0, float x1, float y1, float width, int c) {
            float dx = x1 - x0;
            float dy = y1 - y0;
            float len = Mth.sqrt(dx * dx + dy * dy);
            if (len < 1.0e-4f) {
                return;
            }
            float nx = -dy / len * (width * 0.5f);
            float ny = dx / len * (width * 0.5f);
            quad(x0 + nx, y0 + ny, c, x1 + nx, y1 + ny, c, x1 - nx, y1 - ny, c, x0 - nx, y0 - ny, c);
        }

        public void diamond(float cx, float cy, float rx, float ry, int c) {
            quad(cx, cy - ry, c, cx + rx, cy, c, cx, cy + ry, c, cx - rx, cy, c);
        }

        public void hollowDiamond(float cx, float cy, float rx, float ry, float width, int c) {
            float irx = Math.max(0.0f, rx - width * 1.4142135f);
            float iry = Math.max(0.0f, ry - width * 1.4142135f);
            if (irx <= 0.05f || iry <= 0.05f) {
                diamond(cx, cy, rx, ry, c);
                return;
            }
            quad(cx, cy - ry, c, cx + rx, cy, c, cx + irx, cy, c, cx, cy - iry, c);
            quad(cx + rx, cy, c, cx, cy + ry, c, cx, cy + iry, c, cx + irx, cy, c);
            quad(cx, cy + ry, c, cx - rx, cy, c, cx - irx, cy, c, cx, cy + iry, c);
            quad(cx - rx, cy, c, cx, cy - ry, c, cx, cy - iry, c, cx - irx, cy, c);
        }

        public void triangleRight(float xLeft, float cy, float w, float halfH, int c) {
            tri(xLeft, cy - halfH, c, xLeft + w, cy, c, xLeft, cy + halfH, c);
        }

        public void ring(float cx, float cy, float rIn, float rOut, int segs, int c) {
            for (int i = 0; i < segs; i++) {
                float a0 = i * Mth.TWO_PI / segs;
                float a1 = (i + 1) * Mth.TWO_PI / segs;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quad(cx + c0 * rOut, cy + s0 * rOut, c,
                        cx + c1 * rOut, cy + s1 * rOut, c,
                        cx + c1 * rIn, cy + s1 * rIn, c,
                        cx + c0 * rIn, cy + s0 * rIn, c);
            }
        }

        public void chamferOctagonV(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.max(0.0f, Math.min(c, Math.min(w, h) * 0.49f));
            if (k <= 0.05f) {
                rectV(x, y, x + w, y + h, top, bot);
                return;
            }
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            int lower = TrainHudChrome.lerpColor(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x + k, y, top, x + w - k, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w - k, y + h, bot, x + k, y + h, bot);
        }

        public void topCrownOctagonV(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.max(0.0f, Math.min(c, Math.min(w * 0.48f, h * 0.90f)));
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            quad(x + k, y, top, x + w - k, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h, bot, x, y + h, bot);
        }

        public void bottomCrownOctagonV(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.max(0.0f, Math.min(c, Math.min(w * 0.48f, h * 0.90f)));
            int lower = TrainHudChrome.lerpColor(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x, y, top, x + w, y, top, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w - k, y + h, bot, x + k, y + h, bot);
        }

        public void leftSpine(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.max(0.0f, Math.min(c, Math.min(w, h * 0.48f)));
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            int lower = TrainHudChrome.lerpColor(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x + k, y, top, x + w, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w, y + h, bot, x + k, y + h, bot);
        }

        public void appendGuillocheWaves(float x, float y, float w, float h, int primaryWaveArgb) {
            float marginX = Math.max(5.0f, Math.min(w * 0.25f, 7.0f));
            float xStart = x + marginX;
            float xEnd = x + w - marginX;
            if (xEnd - xStart < 14.0f || h < 14.0f) {
                return;
            }
            float pitchY = 11.5f;
            float segW = 9.0f;
            float amp = 1.05f;
            float freq = 0.21f;
            int row = 0;
            for (float baseY = y + 9.0f; baseY < y + h - 7.0f; baseY += pitchY, row++) {
                float phaseOffset = (row & 1) * 1.5707964f;
                float curX = xStart;
                while (curX < xEnd - 0.5f) {
                    float nextX = Math.min(xEnd, curX + segW);
                    float y0a = baseY + amp * Mth.sin((curX - xStart) * freq + phaseOffset);
                    float y1a = baseY + amp * Mth.sin((nextX - xStart) * freq + phaseOffset);
                    line(curX, y0a, nextX, y1a, 0.55f, primaryWaveArgb);
                    if ((row & 1) == 0) {
                        float y0b = baseY - amp * 0.78f * Mth.sin((curX - xStart) * freq + phaseOffset + 0.65f);
                        float y1b = baseY - amp * 0.78f * Mth.sin((nextX - xStart) * freq + phaseOffset + 0.65f);
                        line(curX, y0b, nextX, y1b, 0.45f, NocturnalUiMotion.GUILLOCHE_STEEL_INK);
                    }
                    curX = nextX;
                }
            }
        }

        /**
         * True outer-to-inner 8-quad mitered octagon ring using {@link NocturnalUiMotion#innerChamfer(float, float)}.
         */
        public void chamferOutline(float x, float y, float w, float h, float c, float thickness,
                                   int sideColor, int topColor, int botColor) {
            if (thickness <= 1.0e-4f || w <= 0.0f || h <= 0.0f) {
                return;
            }
            float c0 = Math.max(0.0f, Math.min(c, Math.min(w, h) * 0.49f));
            float iw = w - 2.0f * thickness;
            float ih = h - 2.0f * thickness;
            if (iw <= 0.0f || ih <= 0.0f) {
                chamferOctagonV(x, y, w, h, c0, topColor, botColor);
                return;
            }
            float ix = x + thickness;
            float iy = y + thickness;
            float c1 = Math.min(NocturnalUiMotion.innerChamfer(c0, thickness), Math.min(iw, ih) * 0.49f);

            float ox0 = x, ox1 = x + w;
            float oy0 = y, oy1 = y + h;
            float ix0 = ix, ix1 = ix + iw;
            float iy0 = iy, iy1 = iy + ih;

            float p0x = ox0 + c0, p0y = oy0;
            float p1x = ox1 - c0, p1y = oy0;
            float p2x = ox1,      p2y = oy0 + c0;
            float p3x = ox1,      p3y = oy1 - c0;
            float p4x = ox1 - c0, p4y = oy1;
            float p5x = ox0 + c0, p5y = oy1;
            float p6x = ox0,      p6y = oy1 - c0;
            float p7x = ox0,      p7y = oy0 + c0;

            float q0x = ix0 + c1, q0y = iy0;
            float q1x = ix1 - c1, q1y = iy0;
            float q2x = ix1,      q2y = iy0 + c1;
            float q3x = ix1,      q3y = iy1 - c1;
            float q4x = ix1 - c1, q4y = iy1;
            float q5x = ix0 + c1, q5y = iy1;
            float q6x = ix0,      q6y = iy1 - c1;
            float q7x = ix0,      q7y = iy0 + c1;

            quad(p0x, p0y, topColor, p1x, p1y, topColor, q1x, q1y, topColor, q0x, q0y, topColor);
            quad(p1x, p1y, topColor, p2x, p2y, sideColor, q2x, q2y, sideColor, q1x, q1y, topColor);
            quad(p2x, p2y, sideColor, p3x, p3y, botColor, q3x, q3y, botColor, q2x, q2y, sideColor);
            quad(p3x, p3y, botColor, p4x, p4y, botColor, q4x, q4y, botColor, q3x, q3y, botColor);
            quad(p4x, p4y, botColor, p5x, p5y, botColor, q5x, q5y, botColor, q4x, q4y, botColor);
            quad(p5x, p5y, botColor, p6x, p6y, sideColor, q6x, q6y, sideColor, q5x, q5y, botColor);
            quad(p6x, p6y, sideColor, p7x, p7y, topColor, q7x, q7y, topColor, q6x, q6y, sideColor);
            quad(p7x, p7y, topColor, p0x, p0y, topColor, q0x, q0y, topColor, q7x, q7y, topColor);
        }
    }
}
