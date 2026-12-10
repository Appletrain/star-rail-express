// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * 「星夜卧铺列车 · 暗皮革与古董拉丝黄铜」局外常驻 HUD 统一视觉与流式布局辅助器。
 *
 * <p>设计约束：
 * <ul>
 *   <li>与 {@code habitrain_core} 的 {@code RailArt} / {@code DecoArt} 以及 {@code UnifiedSkillHud} 严格共享色彩令牌；</li>
 *   <li>面向 {@link FakeGuiGraphics} 的全部方法仅调用受 {@code OptimizedTextRenderer} 录制且捕获
 *       {@code Matrix4f} 的 {@code fill}、{@code fillGradient}、{@code drawString}，零原生顶点与零 GL 状态篡改；</li>
 *   <li>零新增方块或 GUI 图集贴图，零每帧重型对象分配。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class TrainHudChrome {

    // ==================== 1. 统一设计令牌 ====================

    /** 暗摩洛哥皮革主底板渐变（上 -> 下）。 */
    public static final int SURFACE_TOP = 0xE6131F35;
    public static final int SURFACE_BOTTOM = 0xEE0A1120;

    /** 次级半透明暗皮革弱底板（电报信息卡等）。 */
    public static final int SURFACE_SUB_TOP = 0xB8131F35;
    public static final int SURFACE_SUB_BOTTOM = 0xC80A1120;

    /** 右上角一体化低对比度局内态势窄条令牌（约 55%~62% 轻薄午夜蓝黑 + 1px 暗古铜细边，零铆钉零厚金边）。 */
    public static final int STATUS_STRIP_TOP = 0x8C121D31;
    public static final int STATUS_STRIP_BOTTOM = 0xA0090F1C;
    public static final int STATUS_STRIP_BORDER = 0x788A6A35;
    public static final int STATUS_STRIP_DIVIDER = 0x488A6A35;
    public static final int STATUS_STRIP_MODE_TEXT = 0xFFC4B699;
    public static final int STATUS_STRIP_FOLD_HINT = 0x998E8575;
    public static final int STATUS_STRIP_COIN_DIGIT = 0xFFE6CE96;
    public static final int STATUS_STRIP_COIN_ICON = 0xFFC8A055;

    /** 悬挂式站台发车钟深午夜皮革底（对齐 RailArt.PANEL_TOP / PANEL_BOTTOM）。 */
    public static final int CLOCK_TOP = 0xF2111A36;
    public static final int CLOCK_BOTTOM = 0xF7080D1F;
    public static final int CLOCK_SHEEN = 0x551C2A55;

    /** 凹槽表尺与快捷栏槽位内衬底色。 */
    public static final int GROOVE_BG = 0xD0080D1A;
    public static final int SLOT_WELL_TOP = 0xDC060A14;
    public static final int SLOT_WELL_BOTTOM = 0xCC0B1324;

    /** 古董拉丝黄铜（Orient Antiqued Brass）。 */
    public static final int BRASS_HI = 0xFFF4D894;
    public static final int BRASS = 0xFFD0A658;
    public static final int BRASS_DIM = 0xFF8A6A35;
    public static final int BRASS_DARK = 0xFF4A3B22;

    /** 文字层级：香槟暖白主字、暖灰蓝次级信息、暗古铜灰元信息。 */
    public static final int TEXT_PRIMARY = 0xFFF4EAD2;
    public static final int TEXT_SECONDARY = 0xFFA3B4DA;
    public static final int TEXT_MUTED = 0xFF8E8575;

    /** 状态语义色：安全翡翠绿、警戒琥珀、危险/禁用珊瑚绯红、冻结青钢蓝。 */
    public static final int STATE_SAFE = 0xFF63C795;
    public static final int STATE_SAFE_BG = 0xCC0F2922;
    public static final int STATE_SAFE_ROW_BG = 0x660E2820;
    public static final int STATE_WARN = 0xFFE6A945;
    public static final int STATE_WARN_ROW_BG = 0x72332410;
    public static final int STATE_DANGER = 0xFFE86A64;
    public static final int STATE_DANGER_TEXT = 0xFFFF9E94;
    public static final int STATE_DANGER_BG = 0xD9381218;
    public static final int STATE_DANGER_ROW_BG = 0x88381218;
    public static final int STATE_FROZEN = 0xFF7CC6E8;
    public static final int STATE_FROZEN_BG = 0xE60D2032;

    private static final String[] HOTBAR_LABELS = {"1", "2", "3", "4", "5", "6", "7", "8", "9"};
    private static final String COIN_GLYPH = "\uE781";

    // ==================== 2. 跨帧稳定的流式锚点 ====================

    /** 当前 Tick 录制中的顶部中央垂直游标 Y。 */
    private static int tickTopCursorY = 8;
    /** 最近一次完成 Tick 录制后的顶部中央底部锚点（供每帧 StatusBarHUD 稳定读取，杜绝帧间抖动）。 */
    public static int topCenterBottomY = -1;
    /** 右上角票币胶囊底部 Y（供下方列车长电报卡紧贴排布）。 */
    public static int topRightMoneyBottomY = 20;

    // 当前 Tick 暂存的右上角票币与小游戏代币状态（由 HudStoreRenderer 写入，合并进单一右上角态势窄条）
    private static boolean stagedHudBalanceActive = false;
    private static @Nullable RollingBalanceModel stagedHudModel = null;
    private static boolean stagedShowCoin = false;
    private static int stagedGameTokens = 0;
    private static float stagedCoinDelta = 1.0f;

    private TrainHudChrome() {
    }

    public static void beginTopCenterTick() {
        tickTopCursorY = 8;
        clearStagedHudBalance();
    }

    public static void clearStagedHudBalance() {
        stagedHudBalanceActive = false;
        stagedHudModel = null;
        stagedShowCoin = false;
        stagedGameTokens = 0;
        stagedCoinDelta = 1.0f;
    }

    public static void stageTopRightHudBalance(LocalPlayer player, RollingBalanceModel model,
                                               boolean showCoin, int balance, float delta) {
        if (showCoin && model != null && model.getTarget() != balance) {
            model.setTarget(balance);
        }
        SREPlayerMinigameTaskComponent minigameTask = player != null
                ? SREPlayerMinigameTaskComponent.KEY.getNullable(player)
                : null;
        int tokens = minigameTask != null ? minigameTask.getTokens() : 0;
        stagedHudModel = model;
        stagedShowCoin = showCoin && model != null;
        stagedGameTokens = Math.max(0, tokens);
        stagedCoinDelta = delta;
        stagedHudBalanceActive = stagedShowCoin || stagedGameTokens > 0;
    }

    public static void markTopClockRendered(int bottomY) {
        tickTopCursorY = Math.max(tickTopCursorY, bottomY);
    }

    public static int getTickTopCursorY() {
        return tickTopCursorY;
    }

    public static void advanceTickTopCursorY(int nextY) {
        tickTopCursorY = Math.max(tickTopCursorY, nextY);
    }

    public static void commitTopCenterTick() {
        topCenterBottomY = tickTopCursorY;
    }

    /**
     * 获取顶部中央事件进度条（{@code StatusBarHUD}）的起始 Y 坐标。
     * 在首个 Tick 录制完成前后均与发车钟牌、安全时间胶囊保持严丝合缝。
     */
    public static int resolveStatusBarStartY(Minecraft mc) {
        if (topCenterBottomY >= 0) {
            return topCenterBottomY + 4;
        }
        int y = 8;
        if (mc != null && mc.player != null && SREClient.gameComponent != null && SREClient.gameComponent.isRunning()) {
            SRERole role = SREClient.gameComponent.getRole(mc.player);
            boolean canSeeTime = (role != null && role.canSeeTime())
                    || GameUtils.isPlayerSpectatingOrCreative(mc.player)
                    || SREClient.cachedCanSeeTime;
            if (canSeeTime) {
                y = 26;
            }
            if (mc.player.hasEffect(ModEffects.SAFE_TIME)) {
                y += 17;
            }
        }
        return y + 4;
    }

    // ==================== 3. 色彩插值与样式净化工具 ====================

    public static int withAlpha(int rgb, float alpha) {
        int a = Mth.clamp(Math.round(((rgb >>> 24) == 0 ? 255 : (rgb >>> 24)) * Mth.clamp(alpha, 0.0f, 1.0f)), 0, 255);
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    public static int withFixedAlpha(int rgb, int alpha255) {
        return (Mth.clamp(alpha255, 0, 255) << 24) | (rgb & 0x00FFFFFF);
    }

    public static int lerpColor(int c1, int c2, float t) {
        float k = Mth.clamp(t, 0.0f, 1.0f);
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * k);
        int r = Math.round(r1 + (r2 - r1) * k);
        int g = Math.round(g1 + (g2 - g1) * k);
        int b = Math.round(b1 + (b2 - b1) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** 进度语义色平滑插值：古董拉丝金 -> 琥珀警戒色 -> 珊瑚绯红信号灯。 */
    public static int signalProgressColor(float ratio) {
        float p = Mth.clamp(ratio, 0.0f, 1.0f);
        if (p <= 0.5f) {
            return lerpColor(BRASS, STATE_WARN, p * 2.0f);
        }
        return lerpColor(STATE_WARN, STATE_DANGER, (p - 0.5f) * 2.0f);
    }

    /** 提取扁平纯净文本（剥离高饱和 § 调试色码），以统一着色渲染。 */
    public static String cleanPlainText(Component component) {
        if (component == null) {
            return "";
        }
        return StringUtil.stripColor(component.getString()).trim();
    }

    /** 判断 Component 树中是否包含红色/黄色等状态警示样式。 */
    public static int detectAlertLevel(Component component) {
        if (component == null) {
            return 0;
        }
        ComponentContents contents = component.getContents();
        if (contents instanceof TranslatableContents tc) {
            String key = tc.getKey();
            if ("message.tip.cant_use_skill".equals(key) || "message.tip.skill_disabled".equals(key)) {
                return 2; // Danger / skill lock
            }
            if (key != null && key.startsWith("message.tip.death_penalty")) {
                return 1; // Warning
            }
        }
        Optional<Integer> found = component.visit((style, str) -> {
            if (str == null || str.isBlank()) {
                return Optional.empty();
            }
            TextColor tc = style.getColor();
            if (tc != null) {
                int rgb = tc.getValue() & 0x00FFFFFF;
                if (rgb == 0xFF5555 || rgb == 0xAA0000 || rgb == 0xFF0000 || rgb == 0xE86A64) {
                    return Optional.of(2);
                }
                if (rgb == 0xFFFF55 || rgb == 0xFFAA00) {
                    return Optional.of(1);
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        return found.orElse(0);
    }

    @Nullable
    public static String translationKeyOf(Component component) {
        if (component != null && component.getContents() instanceof TranslatableContents tc) {
            return tc.getKey();
        }
        return null;
    }

    /** 从带前缀的提示行（如 {@code message.tip.map_name} 或 {@code message.tip.game_mode}）提取无前缀简标。 */
    public static String extractShortLabel(Component lineComponent) {
        if (lineComponent != null && lineComponent.getContents() instanceof TranslatableContents tc) {
            Object[] args = tc.getArgs();
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof Component argComp) {
                    return cleanPlainText(argComp);
                }
                return StringUtil.stripColor(String.valueOf(args[0])).trim();
            }
        }
        String raw = cleanPlainText(lineComponent);
        int idx = raw.indexOf('：');
        if (idx < 0) {
            idx = raw.indexOf(':');
        }
        return idx >= 0 && idx + 1 < raw.length() ? raw.substring(idx + 1).trim() : raw;
    }

    /** 从 {@code message.tip.map_name} 中提取干净的地图显示名，用于合并「模式 · 地图」单行标题。 */
    public static String extractMapShortName(Component mapLineComponent) {
        return extractShortLabel(mapLineComponent);
    }

    /** 安全绘制文字（FakeGuiGraphics）：严格过滤 alpha < 8，防止原版 Font 将极低透明度当 0xFF 实色闪烁。 */
    public static void drawSafeString(FakeGuiGraphics g, Font font, @Nullable String text,
                                      int x, int y, int argb, boolean shadow) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 8) {
            return;
        }
        g.drawString(font, text, x, y, argb, shadow);
    }

    /** 安全绘制文字（FakeGuiGraphics Component 版）：严格过滤 alpha < 8。 */
    public static void drawSafeString(FakeGuiGraphics g, Font font, @Nullable Component text,
                                      int x, int y, int argb, boolean shadow) {
        if (text == null || (argb >>> 24) < 8) {
            return;
        }
        g.drawString(font, text, x, y, argb, shadow);
    }

    // ==================== 4. 基础切角皮革铭牌原语（FakeGuiGraphics & GuiGraphics 双栈同源） ====================

    /**
     * 在 {@link FakeGuiGraphics} 上绘制 1px 切角暗皮革黄铜底牌（全部使用 fill / fillGradient，100% 兼容按 Tick 矩阵录制与批处理）。
     */
    public static void drawChamferPlaque(FakeGuiGraphics g, int x, int y, int w, int h,
                                         int topColor, int bottomColor, int borderColor, int cornerHighlight) {
        if (w < 4 || h < 4) {
            return;
        }
        int x1 = x + w;
        int y1 = y + h;
        // 柔和底缘投影
        g.fill(x + 2, y1, x1 - 2, y1 + 1, 0x3A000000);
        // 切角主体背景（避开四角各 1px）
        g.fill(x + 1, y, x1 - 1, y + 1, topColor);
        g.fillGradient(x, y + 1, x1, y1 - 1, topColor, bottomColor);
        g.fill(x + 1, y1 - 1, x1 - 1, y1, bottomColor);
        // 1px 切角外框
        g.fill(x + 1, y, x1 - 1, y + 1, borderColor);
        g.fill(x + 1, y1 - 1, x1 - 1, y1, borderColor);
        g.fill(x, y + 1, x + 1, y1 - 1, borderColor);
        g.fill(x1 - 1, y + 1, x1, y1 - 1, borderColor);
        // 四角内折高光柳钉点
        if (cornerHighlight != 0) {
            g.fill(x + 1, y + 1, x + 2, y + 2, cornerHighlight);
            g.fill(x1 - 2, y + 1, x1 - 1, y + 2, cornerHighlight);
            g.fill(x + 1, y1 - 2, x + 2, y1 - 1, cornerHighlight);
            g.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, cornerHighlight);
        }
    }

    /** 在真实每帧 {@link GuiGraphics} 上绘制完全同源的 1px 切角暗皮革黄铜底牌。 */
    public static void drawChamferPlaque(GuiGraphics g, int x, int y, int w, int h,
                                         int topColor, int bottomColor, int borderColor, int cornerHighlight) {
        if (w < 4 || h < 4) {
            return;
        }
        int x1 = x + w;
        int y1 = y + h;
        g.fill(x + 2, y1, x1 - 2, y1 + 1, 0x3A000000);
        g.fill(x + 1, y, x1 - 1, y + 1, topColor);
        g.fillGradient(x, y + 1, x1, y1 - 1, topColor, bottomColor);
        g.fill(x + 1, y1 - 1, x1 - 1, y1, bottomColor);
        g.fill(x + 1, y, x1 - 1, y + 1, borderColor);
        g.fill(x + 1, y1 - 1, x1 - 1, y1, borderColor);
        g.fill(x, y + 1, x + 1, y1 - 1, borderColor);
        g.fill(x1 - 1, y + 1, x1, y1 - 1, borderColor);
        if (cornerHighlight != 0) {
            g.fill(x + 1, y + 1, x + 2, y + 2, cornerHighlight);
            g.fill(x1 - 2, y + 1, x1 - 1, y + 2, cornerHighlight);
            g.fill(x + 1, y1 - 2, x + 2, y1 - 1, cornerHighlight);
            g.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, cornerHighlight);
        }
    }

    /** 绘制 3×3 像素级中心对称小菱形徽记（FakeGuiGraphics）。 */
    public static void drawMicroDiamond(FakeGuiGraphics g, int cx, int cy, int color) {
        g.fill(cx, cy - 1, cx + 1, cy + 2, color);
        g.fill(cx - 1, cy, cx + 2, cy + 1, color);
    }

    /** 绘制 3×3 像素级中心对称小菱形徽记（GuiGraphics）。 */
    public static void drawMicroDiamond(GuiGraphics g, int cx, int cy, int color) {
        g.fill(cx, cy - 1, cx + 1, cy + 2, color);
        g.fill(cx - 1, cy, cx + 2, cy + 1, color);
    }

    // ==================== 5. 区域 A：顶部中央「站台悬挂式黄铜发车钟牌 + 安全时间胶囊 + 事件进度牌」 ====================

    /**
     * 绘制贴顶悬挂的暗皮革黄铜发车钟底牌（呼应 {@code RailArt.drawHangingPanel}）：
     * 顶部两侧 2px 黄铜吊扣、切角深蓝底（#111A36 -> #080D1F）、下缘双线黄铜饰边 + 中心小菱形。
     */
    public static void drawHangingDepartureClock(FakeGuiGraphics g, int centerX, int width, int height, boolean frozen) {
        int x = centerX - width / 2;
        int x1 = x + width;
        int bottom = height; // top = 0
        int topBg = frozen ? STATE_FROZEN_BG : CLOCK_TOP;
        int botBg = frozen ? 0xF2071320 : CLOCK_BOTTOM;
        int mainTrim = frozen ? STATE_FROZEN : BRASS;
        int dimTrim = frozen ? withFixedAlpha(STATE_FROZEN, 0xAA) : BRASS_DIM;
        int hiTrim = frozen ? 0xFFB8E6FA : BRASS_HI;

        // 底缘柔和车站顶棚阴影
        g.fillGradient(x + 3, bottom, x1 - 3, bottom + 4, 0x48000000, 0x00000000);

        // 切角深蓝皮革主体（底角 2px 阶梯切角）
        g.fillGradient(x, 0, x1, bottom - 2, topBg, botBg);
        g.fill(x + 1, bottom - 2, x1 - 1, bottom - 1, botBg);
        g.fill(x + 2, bottom - 1, x1 - 2, bottom, botBg);

        // 上沿柔和受光高光带
        g.fillGradient(x + 1, 0, x1 - 1, 8, CLOCK_SHEEN, 0x001C2A55);

        // 左右竖边框 + 底部切角斜边 + 下缘双线黄铜边
        g.fill(x, 0, x + 1, bottom - 2, dimTrim);
        g.fill(x1 - 1, 0, x1, bottom - 2, dimTrim);
        g.fill(x + 1, bottom - 2, x + 2, bottom - 1, mainTrim);
        g.fill(x1 - 2, bottom - 2, x1 - 1, bottom - 1, mainTrim);
        g.fill(x + 2, bottom - 1, x1 - 2, bottom, mainTrim);
        // 内层细暗铜装饰副线
        g.fill(x + 5, bottom - 3, centerX - 4, bottom - 2, withFixedAlpha(dimTrim, 0x90));
        g.fill(centerX + 5, bottom - 3, x1 - 5, bottom - 2, withFixedAlpha(dimTrim, 0x90));

        // 顶部两侧 2px 黄铜小吊扣
        int lugLeft = x + 9;
        int lugRight = x1 - 11;
        g.fill(lugLeft, 0, lugLeft + 2, 3, mainTrim);
        g.fill(lugLeft, 0, lugLeft + 2, 1, hiTrim);
        g.fill(lugRight, 0, lugRight + 2, 3, mainTrim);
        g.fill(lugRight, 0, lugRight + 2, 1, hiTrim);

        // 钟面两侧微型菱形柳钉与底缘正中黄铜小菱形
        drawMicroDiamond(g, x + 6, 10, dimTrim);
        drawMicroDiamond(g, x1 - 7, 10, dimTrim);
        drawMicroDiamond(g, centerX, bottom - 1, hiTrim);
    }

    /**
     * 在发车钟牌下方流式绘制「剩余安全时间」翡翠暗底黄铜胶囊（取代硬编码 y=40 的刺眼 §a 纯绿裸字）。
     *
     * @return 该胶囊的底部 Y 坐标
     */
    public static int drawSafeTimeCapsule(FakeGuiGraphics g, Font font, int centerX, int topY, int secondsRemaining) {
        int secs = Math.max(0, secondsRemaining);
        Component raw = Component.translatable("hud.noellesroles.safe_time", secs);
        String full = cleanPlainText(raw);
        String secToken = secs + "s";
        String prefix = full;
        String suffix = "";
        int idx = full.lastIndexOf(secToken);
        if (idx >= 0) {
            prefix = full.substring(0, idx);
            suffix = full.substring(idx);
        }

        int prefixW = font.width(prefix);
        int suffixW = font.width(suffix);
        int dotSpace = 7;
        int contentW = dotSpace + prefixW + suffixW;
        int padX = 7;
        int h = 14;
        int w = contentW + padX * 2;
        int x = centerX - w / 2;

        drawChamferPlaque(g, x, topY, w, h,
                STATE_SAFE_BG, 0xDC081A15,
                BRASS_DIM, withFixedAlpha(STATE_SAFE, 0xAA));
        // 左右翡翠细辉光衬边
        g.fill(x + 1, topY + 3, x + 2, topY + h - 3, STATE_SAFE);
        g.fill(x + w - 2, topY + 3, x + w - 1, topY + h - 3, withFixedAlpha(STATE_SAFE, 0x88));

        // 左侧小盾牌/菱形标记 + 翡翠色标签与香槟白秒数混排
        int textY = topY + (h - font.lineHeight) / 2 + 1;
        int cursorX = x + padX;
        drawMicroDiamond(g, cursorX + 1, topY + h / 2, STATE_SAFE);
        cursorX += dotSpace;
        g.drawString(font, prefix, cursorX, textY, STATE_SAFE, true);
        if (!suffix.isEmpty()) {
            g.drawString(font, suffix, cursorX + prefixW, textY, TEXT_PRIMARY, true);
        }
        return topY + h;
    }

    /**
     * 绘制「列车时刻进度牌」（216×13，暗皮革底衬 + BRASS_DIM 外框 + 内部凹槽进度轨 + 古董金->琥珀->绯红信号灯渐变）。
     */
    public static void drawEventStatusBar(GuiGraphics g, Font font, int screenWidth, int y,
                                          String rawTitle, float progressRatio, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        int barW = 216;
        int barH = 13;
        int x = (screenWidth - barW) / 2;
        float clamped = Mth.clamp(progressRatio, 0.0f, 1.0f);

        int signalColor = signalProgressColor(clamped);
        int topBg = withAlpha(SURFACE_TOP, alpha);
        int botBg = withAlpha(SURFACE_BOTTOM, alpha);
        int border = withAlpha(BRASS_DIM, alpha);
        int cornerHi = withAlpha(BRASS, alpha * 0.85f);

        drawChamferPlaque(g, x, y, barW, barH, topBg, botBg, border, cornerHi);

        // 左右两端微型黄铜封口耳扣
        int capCol = withAlpha(BRASS, alpha);
        g.fill(x - 1, y + 4, x, y + barH - 4, capCol);
        g.fill(x + barW, y + 4, x + barW + 1, y + barH - 4, capCol);

        // 牌面内层微弱暖光进度漫反射底纹 + 底部 2px 精密凹槽进度轨（避免亮色进度块直接糊在文字背后）
        int innerW = barW - 6;
        int filledW = Math.round(innerW * clamped);
        if (filledW > 0) {
            g.fill(x + 3, y + 2, x + 3 + filledW, y + barH - 4, withAlpha(signalColor & 0x00FFFFFF, 0.16f * alpha));
        }

        int trackX = x + 3;
        int trackY = y + barH - 3;
        g.fill(trackX, trackY, trackX + innerW, trackY + 2, withAlpha(GROOVE_BG, alpha));
        if (filledW > 0) {
            int barFill = withAlpha(signalColor | 0xFF000000, alpha);
            int barSpec = withAlpha(lerpColor(signalColor | 0xFF000000, BRASS_HI, 0.45f), alpha);
            g.fill(trackX, trackY, trackX + filledW, trackY + 1, barSpec);
            g.fill(trackX, trackY + 1, trackX + filledW, trackY + 2, barFill);
        }

        // 标题与百分比（剥离旧版 §e/§6 裸色码）
        String cleanTitle = StringUtil.stripColor(rawTitle == null ? "" : rawTitle).trim();
        String pctText = Math.round(clamped * 100.0f) + "%";
        int pctW = font.width(pctText);
        int maxTitleW = Math.max(24, barW - 22 - pctW);
        if (font.width(cleanTitle) > maxTitleW) {
            cleanTitle = font.plainSubstrByWidth(cleanTitle, Math.max(8, maxTitleW - font.width("…"))) + "…";
        }

        int textY = y + 2;
        drawMicroDiamond(g, x + 6, y + 5, withAlpha(signalColor | 0xFF000000, alpha));
        g.drawString(font, cleanTitle, x + 11, textY, withAlpha(TEXT_PRIMARY, alpha), true);
        g.drawString(font, pctText, x + barW - 6 - pctW, textY, withAlpha(BRASS_HI, alpha), true);
    }

    // ==================== 6. 区域 B：右上角「黄铜票币胶囊铭牌」（HudStoreRenderer & StoreRenderer 共用） ====================

    /**
     * 统一票币滚动数字模型：消除 {@code HudStoreRenderer} 与 {@code StoreRenderer} 的重复实现，
     * 并修复上游 {@code String.valueOf(float)}（如 {@code "100.0"} 产生 5 位幽灵零位）导致的空白偏移问题。
     */
    /** 局外常驻 HUD 与背包商店共用的票币滚动状态，避免打开背包时重复从 0 滚动。 */
    public static final RollingBalanceModel SHARED_COIN_BALANCE = new RollingBalanceModel();

    public static final class RollingBalanceModel {
        private final java.util.ArrayList<DigitRoller> digits = new java.util.ArrayList<>(6);
        private float target;
        private int lastClientPlayerTick = Integer.MIN_VALUE;

        public void tickOncePerClientTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null) {
                int pt = mc.player.tickCount;
                if (pt == this.lastClientPlayerTick) {
                    return;
                }
                this.lastClientPlayerTick = pt;
            }
            update();
        }

        public void setTarget(float target) {
            this.target = target;
            int intVal = Math.max(0, Mth.floor(target));
            int requiredLen = Math.max(1, String.valueOf(intVal).length());
            while (this.digits.size() < requiredLen) {
                this.digits.add(new DigitRoller(this.digits.isEmpty()));
            }
            int divisor = 1;
            for (int i = 0; i < this.digits.size(); i++) {
                if (i == 0) {
                    this.digits.get(i).setTarget(target);
                } else {
                    this.digits.get(i).setTarget(intVal / divisor);
                }
                divisor *= 10;
            }
        }

        public void update() {
            for (int i = 0; i < this.digits.size(); i++) {
                this.digits.get(i).update();
            }
            int intVal = Math.max(0, Mth.floor(this.target));
            int requiredLen = Math.max(1, String.valueOf(intVal).length());
            while (this.digits.size() > requiredLen) {
                DigitRoller top = this.digits.get(this.digits.size() - 1);
                if (top.isSettledAtZero()) {
                    this.digits.remove(this.digits.size() - 1);
                } else {
                    break;
                }
            }
        }

        public float getTarget() {
            return this.target;
        }

        public int activeDigitCount() {
            int intVal = Math.max(0, Mth.floor(this.target));
            int requiredLen = Math.max(1, String.valueOf(intVal).length());
            return Math.max(requiredLen, this.digits.size());
        }

        public int getWidth(Font font) {
            return font.width(COIN_GLYPH) + 2 + activeDigitCount() * 7;
        }

        public void renderFake(Font font, FakeGuiGraphics g, int rightIconX, int y, int digitColor, int iconColor, float delta) {
            int iconW = font.width(COIN_GLYPH);
            g.drawString(font, COIN_GLYPH, rightIconX - iconW, y, iconColor, true);
            int cursorX = rightIconX - iconW - 2 - 6;
            int count = activeDigitCount();
            for (int i = 0; i < count && i < this.digits.size(); i++) {
                this.digits.get(i).renderFake(font, g, cursorX, y, digitColor, delta);
                cursorX -= 7;
            }
        }

        public void renderReal(Font font, GuiGraphics g, int rightIconX, int y, int digitColor, int iconColor, float delta) {
            int iconW = font.width(COIN_GLYPH);
            g.drawString(font, COIN_GLYPH, rightIconX - iconW, y, iconColor, true);
            int cursorX = rightIconX - iconW - 2 - 6;
            int count = activeDigitCount();
            for (int i = 0; i < count && i < this.digits.size(); i++) {
                this.digits.get(i).renderReal(font, g, cursorX, y, digitColor, delta);
                cursorX -= 7;
            }
        }
    }

    public static final class DigitRoller {
        private static final String[] DIGITS = {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9"};
        private final boolean forceVisible;
        private float target;
        private float value;
        private float lastValue;

        public DigitRoller(boolean forceVisible) {
            this.forceVisible = forceVisible;
        }

        public void setTarget(float target) {
            this.target = Math.max(0.0f, target);
        }

        public void update() {
            this.lastValue = this.value;
            this.value = Mth.lerp(0.26f, this.value, this.target);
            if (Math.abs(this.value - this.target) < 0.03f) {
                this.value = this.target;
            }
        }

        public boolean isSettledAtZero() {
            return !this.forceVisible && this.target < 0.5f && this.value < 0.02f && this.lastValue < 0.02f;
        }

        public void renderFake(Font font, FakeGuiGraphics g, int x, int y, int rgb, float delta) {
            float v = Mth.lerp(delta, this.lastValue, this.value);
            int d0 = Mth.floor(v) % 10;
            int d1 = Mth.floor(v + 1.0f) % 10;
            float frac = v % 1.0f;
            int baseRgb = rgb & 0x00FFFFFF;
            float a0 = (1.0f - Math.abs(frac)) * 255.0f;
            if (v < 1.0f && !this.forceVisible) {
                a0 *= v;
            }
            int c0 = baseRgb | (Mth.clamp((int) a0, 0, 255) << 24);
            int c1 = baseRgb | (Mth.clamp((int) (Math.abs(frac) * 255.0f), 0, 255) << 24);
            g.pose().pushPose();
            g.pose().translate(x, y - frac * (font.lineHeight + 2), 0.0f);
            if ((c0 >>> 24) >= 8) {
                g.drawString(font, DIGITS[d0], 0, 0, c0, true);
            }
            if ((c1 >>> 24) >= 8) {
                g.drawString(font, DIGITS[d1], 0, font.lineHeight + 2, c1, true);
            }
            g.pose().popPose();
        }

        public void renderReal(Font font, GuiGraphics g, int x, int y, int rgb, float delta) {
            float v = Mth.lerp(delta, this.lastValue, this.value);
            int d0 = Mth.floor(v) % 10;
            int d1 = Mth.floor(v + 1.0f) % 10;
            float frac = v % 1.0f;
            int baseRgb = rgb & 0x00FFFFFF;
            float a0 = (1.0f - Math.abs(frac)) * 255.0f;
            if (v < 1.0f && !this.forceVisible) {
                a0 *= v;
            }
            int c0 = baseRgb | (Mth.clamp((int) a0, 0, 255) << 24);
            int c1 = baseRgb | (Mth.clamp((int) (Math.abs(frac) * 255.0f), 0, 255) << 24);
            g.pose().pushPose();
            g.pose().translate(x, y - frac * (font.lineHeight + 2), 0.0f);
            if ((c0 >>> 24) >= 8) {
                g.drawString(font, DIGITS[d0], 0, 0, c0, true);
            }
            if ((c1 >>> 24) >= 8) {
                g.drawString(font, DIGITS[d1], 0, font.lineHeight + 2, c1, true);
            }
            g.pose().popPose();
        }
    }

    /**
     * 在右上角 {@code (guiWidth - 8, 6)} 绘制共用「暗皮革黄铜票币胶囊铭牌」（FakeGuiGraphics 版）。
     */
    public static void renderTicketCoinBadge(Font font, LocalPlayer player, FakeGuiGraphics g,
                                             RollingBalanceModel model, boolean showCoin, int balance, float delta) {
        if (showCoin && model.getTarget() != balance) {
            model.setTarget(balance);
        }
        SREPlayerMinigameTaskComponent minigameTask = SREPlayerMinigameTaskComponent.KEY.getNullable(player);
        int tokens = minigameTask != null ? minigameTask.getTokens() : 0;
        boolean showTokens = tokens > 0;
        if (!showCoin && !showTokens) {
            topRightMoneyBottomY = 6;
            return;
        }

        Component tokenComp = showTokens ? Component.translatable("hud.sre.game_token", tokens) : null;
        int tokenW = tokenComp != null ? font.width(tokenComp) : 0;
        int coinW = showCoin ? model.getWidth(font) : 0;
        int padX = 6;
        int dividerBlockW = (showCoin && showTokens) ? 9 : 0;
        int capsuleH = 16;
        int capsuleW = padX * 2 + coinW + tokenW + dividerBlockW + 2;

        int rightEdge = g.guiWidth() - 8;
        int topY = 5;
        int leftX = rightEdge - capsuleW;

        drawChamferPlaque(g, leftX, topY, capsuleW, capsuleH,
                SURFACE_TOP, SURFACE_BOTTOM, BRASS_DIM, BRASS);
        // 右侧 2px 拉丝黄铜竖向压边（与下方电报铭牌视觉垂直对齐）
        g.fill(rightEdge - 2, topY + 2, rightEdge, topY + capsuleH - 2, BRASS);

        int textY = topY + (capsuleH - font.lineHeight) / 2 + 1;
        int contentRight = rightEdge - padX - 1;

        if (showCoin) {
            g.enableScissor(leftX + 2, topY + 2, rightEdge - 2, topY + capsuleH - 2);
            model.renderFake(font, g, contentRight, textY, BRASS_HI, BRASS, delta);
            g.disableScissor();
            contentRight -= coinW;
        }
        if (showCoin && showTokens) {
            int sepX = contentRight - 4;
            g.fill(sepX, topY + 3, sepX + 1, topY + capsuleH - 3, BRASS_DIM);
            contentRight -= dividerBlockW;
        }
        if (showTokens && tokenComp != null) {
            g.drawString(font, tokenComp, contentRight - tokenW, textY, BRASS, true);
        }
        topRightMoneyBottomY = topY + capsuleH + 4;
    }

    /**
     * 在右上角 {@code (guiWidth - 8, 6)} 绘制精简低对比度「票币徽章」（GuiGraphics 版，供背包商店购买时查阅余额）。
     */
    public static void renderTicketCoinBadge(Font font, LocalPlayer player, GuiGraphics g,
                                             RollingBalanceModel model, boolean showCoin, int balance, float delta) {
        if (showCoin && model.getTarget() != balance) {
            model.setTarget(balance);
        }
        SREPlayerMinigameTaskComponent minigameTask = SREPlayerMinigameTaskComponent.KEY.getNullable(player);
        int tokens = minigameTask != null ? minigameTask.getTokens() : 0;
        boolean showTokens = tokens > 0;
        if (!showCoin && !showTokens) {
            return;
        }

        Component tokenComp = showTokens ? Component.translatable("hud.sre.game_token", tokens) : null;
        int tokenW = tokenComp != null ? font.width(tokenComp) : 0;
        int coinW = showCoin ? model.getWidth(font) : 0;
        int padX = 6;
        int dividerBlockW = (showCoin && showTokens) ? 9 : 0;
        int capsuleH = 15;
        int capsuleW = padX * 2 + coinW + tokenW + dividerBlockW;

        int rightEdge = g.guiWidth() - 8;
        int topY = 6;
        int leftX = rightEdge - capsuleW;

        drawChamferPlaque(g, leftX, topY, capsuleW, capsuleH,
                0xA8121D31, 0xBC090F1C, 0x888A6A35, 0);

        int textY = topY + (capsuleH - font.lineHeight) / 2;
        int contentRight = rightEdge - padX;

        if (showCoin) {
            g.enableScissor(leftX + 2, topY + 1, rightEdge - 2, topY + capsuleH - 1);
            model.renderReal(font, g, contentRight, textY, STATUS_STRIP_COIN_DIGIT, STATUS_STRIP_COIN_ICON, delta);
            g.disableScissor();
            contentRight -= coinW;
        }
        if (showCoin && showTokens) {
            int sepX = contentRight - 5;
            g.fill(sepX, topY + 3, sepX + 1, topY + capsuleH - 3, STATUS_STRIP_DIVIDER);
            contentRight -= dividerBlockW;
        }
        if (showTokens && tokenComp != null) {
            g.drawString(font, tokenComp, contentRight - tokenW, textY, STATUS_STRIP_COIN_ICON, true);
        }
    }

    /**
     * 对局运行中（{@code client.screen == null}）在右上角 {@code (guiWidth - 8, 6)} 绘制唯一一条
     * 一体化低对比度「午夜皮革局内态势窄条」：
     * <ul>
     *   <li>默认折叠态（高约 15px 单行）：{@code 模式 · 地图 | 代币 + 滚动票币 | [H]}；</li>
     *   <li>高优警示（技能禁用/冻结、死亡惩罚、已激活任务透视）即使在折叠态也在单行正下方紧贴展示；</li>
     *   <li>按 {@code H} 展开后在同一容器内向下展开快捷键操作提示与语音/收起提示。</li>
     * </ul>
     *
     * @return 容器底部 {@code Y + 4}（供 {@code StatusEffectRenderer} 紧随其下渲染；若无内容返回 {@code 0}）
     */
    public static int renderUnifiedTopRightStatusStrip(FakeGuiGraphics g, Font font, int topY,
                                                       @Nullable String headerText,
                                                       List<TelegraphEntry> alertRows,
                                                       List<TelegraphEntry> gameplayRows,
                                                       List<String> metaRows,
                                                       boolean expanded,
                                                       @Nullable String foldKeyHint) {
        boolean hasHeader = headerText != null && !headerText.isBlank();
        boolean showCoin = stagedHudBalanceActive && stagedShowCoin && stagedHudModel != null;
        boolean showTokens = stagedHudBalanceActive && stagedGameTokens > 0;
        boolean hasAlerts = alertRows != null && !alertRows.isEmpty();
        boolean hasGameplay = expanded && gameplayRows != null && !gameplayRows.isEmpty();
        boolean hasMeta = expanded && metaRows != null && !metaRows.isEmpty();

        String foldBadge = (foldKeyHint != null && !foldKeyHint.isBlank())
                ? "[" + foldKeyHint + "]"
                : null;
        boolean hasCollapsedAlertDot = !expanded && hasAlerts;

        if (!hasHeader && !showCoin && !showTokens && !hasAlerts && !hasGameplay && !hasMeta) {
            topRightMoneyBottomY = topY;
            return 0;
        }

        final int padX = 6;
        final int topBarH = 15;
        final int rowH = font.lineHeight + 3;
        final int rightEdge = g.guiWidth() - 8;

        Component tokenComp = showTokens ? Component.translatable("hud.sre.game_token", stagedGameTokens) : null;
        int tokenW = tokenComp != null ? font.width(tokenComp) : 0;
        int coinW = showCoin ? stagedHudModel.getWidth(font) : 0;
        int headerW = hasHeader ? font.width(headerText) : 0;

        boolean hasBalanceBlock = showCoin || showTokens;
        int divHeaderBalanceW = (hasHeader && hasBalanceBlock) ? 9 : 0;
        int divTokenCoinW = (showTokens && showCoin) ? 7 : 0;
        int foldBadgeW = foldBadge != null ? font.width(foldBadge) : 0;
        int alertDotW = hasCollapsedAlertDot ? (foldBadge != null ? 6 : 4) : 0;
        boolean hasRightHint = foldBadge != null || hasCollapsedAlertDot;
        int foldGapW = (hasRightHint && (hasHeader || hasBalanceBlock)) ? 6 : 0;

        int topRowContentW = headerW + divHeaderBalanceW + tokenW + divTokenCoinW + coinW
                + foldGapW + foldBadgeW + alertDotW;
        boolean hasTopRow = topRowContentW > 0;

        int maxSubW = 0;
        if (hasAlerts) {
            for (int i = 0; i < alertRows.size(); i++) {
                maxSubW = Math.max(maxSubW, font.width(alertRows.get(i).text()) + 6);
            }
        }
        if (hasGameplay) {
            for (int i = 0; i < gameplayRows.size(); i++) {
                maxSubW = Math.max(maxSubW, font.width(gameplayRows.get(i).text()));
            }
        }
        if (hasMeta) {
            for (int i = 0; i < metaRows.size(); i++) {
                maxSubW = Math.max(maxSubW, font.width(metaRows.get(i)));
            }
        }

        int subRowCount = (hasAlerts ? alertRows.size() : 0)
                + (hasGameplay ? gameplayRows.size() : 0)
                + (hasMeta ? metaRows.size() : 0);

        int topToSubGap = (hasTopRow && subRowCount > 0) ? 3 : 0;
        boolean showMetaDivider = hasMeta && (hasAlerts || hasGameplay);
        int metaDividerH = showMetaDivider ? 4 : 0;

        int stripW = Math.max(topRowContentW, maxSubW) + padX * 2;
        int stripH = (hasTopRow ? topBarH : 3)
                + topToSubGap
                + (subRowCount > 0 ? (subRowCount * rowH + 1) : 0)
                + metaDividerH;
        int stripX = rightEdge - stripW;

        drawChamferPlaque(g, stripX, topY, stripW, stripH,
                STATUS_STRIP_TOP, STATUS_STRIP_BOTTOM, STATUS_STRIP_BORDER, 0);

        int textLeft = stripX + padX;
        int contentRight = rightEdge - padX;
        int curY = topY;

        // 1) 顶栏单行：模式·地图 | 代币 + 滚动金币 | [H] 折叠微标
        if (hasTopRow) {
            int topTextY = topY + (topBarH - font.lineHeight) / 2;
            if (hasHeader) {
                drawSafeString(g, font, headerText, textLeft, topTextY, STATUS_STRIP_MODE_TEXT, true);
            }

            int rightCursor = contentRight;
            if (hasCollapsedAlertDot) {
                int dotColor = resolveCollapsedAlertColor(alertRows);
                drawMicroDiamond(g, rightCursor - 1, topY + topBarH / 2, dotColor);
                rightCursor -= alertDotW;
            }
            if (foldBadge != null) {
                int foldCol = expanded ? withFixedAlpha(STATUS_STRIP_MODE_TEXT, 0xB8) : STATUS_STRIP_FOLD_HINT;
                drawSafeString(g, font, foldBadge, rightCursor - foldBadgeW, topTextY, foldCol, false);
                rightCursor -= foldBadgeW;
            }
            if (hasRightHint && hasBalanceBlock) {
                rightCursor -= foldGapW;
            }
            if (showCoin && stagedHudModel != null) {
                g.enableScissor(stripX + 2, topY + 1, rightEdge - 2, topY + topBarH - 1);
                stagedHudModel.renderFake(font, g, rightCursor, topTextY,
                        STATUS_STRIP_COIN_DIGIT, STATUS_STRIP_COIN_ICON, stagedCoinDelta);
                g.disableScissor();
                rightCursor -= coinW;
            }
            if (showCoin && showTokens) {
                int sepX = rightCursor - 4;
                g.fill(sepX, topY + 3, sepX + 1, topY + topBarH - 3, STATUS_STRIP_DIVIDER);
                rightCursor -= divTokenCoinW;
            }
            if (showTokens && tokenComp != null) {
                drawSafeString(g, font, tokenComp, rightCursor - tokenW, topTextY, STATUS_STRIP_COIN_ICON, true);
                rightCursor -= tokenW;
            }
            if (hasHeader && hasBalanceBlock) {
                int sepX = rightCursor - 5;
                g.fill(sepX, topY + 3, sepX + 1, topY + topBarH - 3, STATUS_STRIP_DIVIDER);
            }
            curY += topBarH;
        } else {
            curY += 3;
        }

        if (topToSubGap > 0) {
            g.fill(textLeft, curY, contentRight, curY + 1, withFixedAlpha(BRASS_DIM, 0x36));
            curY += topToSubGap;
        }

        // 2) 高优警示与激活态微签（即使在 H 折叠态也紧贴顶栏展示，平时为空则严格保持单行 15px）
        if (hasAlerts) {
            for (int i = 0; i < alertRows.size(); i++) {
                TelegraphEntry alert = alertRows.get(i);
                int pillBg;
                int pillAccent;
                int pillText;
                if (alert.alertLevel() >= 2) {
                    pillBg = 0x68381218;
                    pillAccent = STATE_DANGER;
                    pillText = STATE_DANGER_TEXT;
                } else if (alert.positiveState()) {
                    pillBg = STATE_SAFE_ROW_BG;
                    pillAccent = STATE_SAFE;
                    pillText = STATE_SAFE;
                } else {
                    pillBg = 0x5E332410;
                    pillAccent = STATE_WARN;
                    pillText = STATE_WARN;
                }
                g.fill(textLeft - 2, curY - 1, contentRight + 1, curY + font.lineHeight + 1, pillBg);
                g.fill(textLeft - 2, curY - 1, textLeft - 1, curY + font.lineHeight + 1, pillAccent);
                drawSafeString(g, font, alert.text(), textLeft + 3, curY, pillText, true);
                curY += rowH;
            }
        }

        // 3) H 展开态：快捷键操作提示行
        if (hasGameplay) {
            for (int i = 0; i < gameplayRows.size(); i++) {
                TelegraphEntry gp = gameplayRows.get(i);
                int col = gp.positiveState() ? STATE_SAFE : TEXT_SECONDARY;
                drawSafeString(g, font, gp.text(), textLeft, curY, col, true);
                curY += rowH;
            }
        }

        // 4) H 展开态：1px 暗铜细分隔线 + 精简元信息（语音键、按 [H] 收起提示；零水印）
        if (hasMeta) {
            if (showMetaDivider) {
                int divY = curY + 1;
                g.fill(textLeft, divY, contentRight, divY + 1, STATUS_STRIP_DIVIDER);
                curY += metaDividerH;
            }
            for (int i = 0; i < metaRows.size(); i++) {
                drawSafeString(g, font, metaRows.get(i), textLeft, curY, TEXT_MUTED, false);
                curY += rowH;
            }
        }

        int nextEffectStartY = topY + stripH + 4;
        topRightMoneyBottomY = nextEffectStartY;
        return nextEffectStartY;
    }

    private static int resolveCollapsedAlertColor(List<TelegraphEntry> alertRows) {
        boolean hasWarning = false;
        for (int i = 0; i < alertRows.size(); i++) {
            TelegraphEntry entry = alertRows.get(i);
            if (entry.alertLevel() >= 2) {
                return STATE_DANGER;
            }
            if (!entry.positiveState()) {
                hasWarning = true;
            }
        }
        return hasWarning ? STATE_WARN : STATE_SAFE;
    }

    // ==================== 7. 区域 B2：右上角「列车长折叠电报信息卡」 ====================

    public record TelegraphEntry(String text, int alertLevel, boolean positiveState) {
    }

    /**
     * 在票币胶囊下方绘制分层排版的半透明暗皮革「列车长电报卡」（支持按 H 极简折叠态）。
     *
     * @return 电报卡底部 Y 坐标（供下方药水/状态 HUD 避让）
     */
    public static int renderConductorTelegraphCard(FakeGuiGraphics g, Font font, int startY,
                                                   @Nullable String headerText,
                                                   List<TelegraphEntry> alertRows,
                                                   List<TelegraphEntry> gameplayRows,
                                                   List<String> metaRows,
                                                   boolean expanded,
                                                   @Nullable String collapsedHintKey) {
        boolean hasHeader = headerText != null && !headerText.isBlank();
        boolean hasCollapsedAlertDot = !expanded && !alertRows.isEmpty();
        boolean hasAlerts = expanded && !alertRows.isEmpty();
        boolean hasGameplay = expanded && !gameplayRows.isEmpty();
        boolean hasMeta = expanded && !metaRows.isEmpty();

        if (!hasHeader && !hasAlerts && !hasGameplay && !hasMeta && expanded) {
            return startY;
        }

        final int padX = 6;
        final int padY = expanded ? 5 : 3;
        final int accentW = 2;
        final int rowH = font.lineHeight + 3;
        final int rightEdge = g.guiWidth() - 8;

        String foldBadge = (!expanded && collapsedHintKey != null && !collapsedHintKey.isBlank())
                ? "[" + collapsedHintKey + "]"
                : null;
        int alertDotW = hasCollapsedAlertDot ? 7 : 0;
        int foldBadgeW = (foldBadge != null ? font.width(foldBadge) + 6 : 0) + alertDotW;

        int maxContentW = 0;
        if (hasHeader) {
            maxContentW = Math.max(maxContentW, 6 + font.width(headerText) + foldBadgeW);
        } else if (foldBadge != null || hasCollapsedAlertDot) {
            maxContentW = Math.max(maxContentW, foldBadgeW);
        }
        if (hasAlerts) {
            for (int i = 0; i < alertRows.size(); i++) {
                maxContentW = Math.max(maxContentW, font.width(alertRows.get(i).text()) + 8);
            }
        }
        if (hasGameplay) {
            for (int i = 0; i < gameplayRows.size(); i++) {
                maxContentW = Math.max(maxContentW, font.width(gameplayRows.get(i).text()));
            }
        }
        if (hasMeta) {
            for (int i = 0; i < metaRows.size(); i++) {
                maxContentW = Math.max(maxContentW, font.width(metaRows.get(i)));
            }
        }

        int totalRows = (hasHeader || foldBadge != null || hasCollapsedAlertDot ? 1 : 0)
                + (hasAlerts ? alertRows.size() : 0)
                + (hasGameplay ? gameplayRows.size() : 0)
                + (hasMeta ? metaRows.size() : 0);
        if (totalRows <= 0) {
            return startY;
        }
        boolean showDivider = hasMeta && (hasHeader || hasAlerts || hasGameplay);
        int dividerExtraH = showDivider ? 5 : 0;

        int cardW = maxContentW + padX * 2 + accentW + 3;
        int cardH = padY * 2 + totalRows * rowH - 2 + dividerExtraH;
        int cardX = rightEdge - cardW;

        drawChamferPlaque(g, cardX, startY, cardW, cardH,
                SURFACE_SUB_TOP, SURFACE_SUB_BOTTOM,
                withFixedAlpha(BRASS_DIM, 0xCC), withFixedAlpha(BRASS, 0x99));

        // 左侧 2px 古董拉丝黄铜竖向装饰边条（与 UnifiedSkillHud 视觉同源）
        g.fill(cardX + 2, startY + 3, cardX + 2 + accentW, startY + cardH - 3, BRASS);

        int textLeft = cardX + 2 + accentW + padX - 1;
        int contentRight = rightEdge - padX;
        int curY = startY + padY;

        // 1) 核心对局标题行（如「谋杀模式 · 东方快车」；按 H 折叠态收拢为仅剩此单行紧凑胶囊）
        if (hasHeader || foldBadge != null || hasCollapsedAlertDot) {
            if (hasHeader) {
                drawMicroDiamond(g, textLeft + 1, curY + font.lineHeight / 2, BRASS);
                g.drawString(font, headerText, textLeft + 6, curY, TEXT_PRIMARY, true);
            }
            int rightCursor = contentRight;
            if (foldBadge != null) {
                int bw = font.width(foldBadge);
                g.drawString(font, foldBadge, rightCursor - bw, curY, TEXT_MUTED, false);
                rightCursor -= (bw + 5);
            }
            if (hasCollapsedAlertDot) {
                boolean hasDanger = false;
                for (int i = 0; i < alertRows.size(); i++) {
                    if (alertRows.get(i).alertLevel() >= 2) {
                        hasDanger = true;
                        break;
                    }
                }
                drawMicroDiamond(g, rightCursor - 1, curY + font.lineHeight / 2,
                        hasDanger ? STATE_DANGER : STATE_WARN);
            }
            curY += rowH;
        }

        // 2) 警示/技能受限行（展开态下以柔和暗绯红/琥珀底条 + 珊瑚红/琥珀字展示，醒目且不刺眼）
        for (int i = 0; hasAlerts && i < alertRows.size(); i++) {
            TelegraphEntry alert = alertRows.get(i);
            boolean danger = alert.alertLevel() >= 2;
            int pillBg = danger ? STATE_DANGER_ROW_BG : STATE_WARN_ROW_BG;
            int pillAccent = danger ? STATE_DANGER : STATE_WARN;
            int pillText = danger ? STATE_DANGER_TEXT : STATE_WARN;
            g.fill(textLeft - 1, curY - 1, contentRight + 2, curY + font.lineHeight + 1, pillBg);
            g.fill(textLeft - 1, curY - 1, textLeft + 1, curY + font.lineHeight + 1, pillAccent);
            g.drawString(font, alert.text(), textLeft + 4, curY, pillText, true);
            curY += rowH;
        }

        // 3) 局内动态操作/透视状态行（展开态可见）
        if (hasGameplay) {
            for (int i = 0; i < gameplayRows.size(); i++) {
                TelegraphEntry gp = gameplayRows.get(i);
                int col = gp.positiveState() ? STATE_SAFE : TEXT_SECONDARY;
                g.drawString(font, gp.text(), textLeft, curY, col, true);
                curY += rowH;
            }
        }

        // 4) 1px 暗铜水平分隔线 + 低干扰元信息角标（语音按键、折叠提示、作者署名）
        if (hasMeta) {
            if (showDivider) {
                int divY = curY + 1;
                g.fill(textLeft, divY, contentRight, divY + 1, withFixedAlpha(BRASS_DIM, 0x66));
                curY += dividerExtraH;
            }
            for (int i = 0; i < metaRows.size(); i++) {
                g.drawString(font, metaRows.get(i), textLeft, curY, TEXT_MUTED, false);
                curY += rowH;
            }
        }

        return startY + cardH + 2;
    }

    // ==================== 8. 区域 C：底部「Art Deco 黄铜蒸汽压力刻度尺」（StaminaDefaultRenderer） ====================

    /**
     * 在 {@code (centerX, centerY)} 绘制 124×5px 黄铜镶边蒸汽压力刻度槽及左侧状态徽记。
     */
    public static void drawBrassStaminaGauge(GuiGraphics g, int centerX, int centerY,
                                             float progress, boolean isChargingWeapon,
                                             boolean fullChargePulse, float pulsePhase01,
                                             @Nullable ResourceLocation staminaSprite) {
        final int outerW = 124;
        final int outerH = 5;
        final int innerW = 122;
        final int x = centerX - outerW / 2;
        final int y = centerY - outerH / 2;
        final float clamped = Mth.clamp(progress, 0.0f, 1.0f);

        // 计算边框色与双层填充色
        int borderCol;
        int fillBodyCol;
        int fillHiCol;

        if (isChargingWeapon) {
            if (fullChargePulse) {
                borderCol = lerpColor(BRASS_HI, STATE_DANGER, pulsePhase01);
                fillBodyCol = lerpColor(BRASS_HI, STATE_DANGER, pulsePhase01);
                fillHiCol = lerpColor(0xFFFFFFFF, STATE_DANGER_TEXT, pulsePhase01 * 0.65f);
            } else {
                borderCol = lerpColor(BRASS_DIM, BRASS_HI, clamped);
                fillBodyCol = lerpColor(BRASS, STATE_WARN, clamped * 0.6f);
                fillHiCol = BRASS_HI;
            }
        } else {
            borderCol = BRASS_DIM;
            if (clamped < 0.20f) {
                float t = Mth.clamp(clamped / 0.20f, 0.0f, 1.0f);
                fillBodyCol = lerpColor(STATE_DANGER, BRASS, t * 0.35f);
                fillHiCol = lerpColor(STATE_DANGER_TEXT, BRASS_HI, t * 0.35f);
            } else {
                fillBodyCol = BRASS;
                fillHiCol = BRASS_HI;
            }
        }

        // 满蓄力或高蓄力时的柔和外缘暖辉光
        if (isChargingWeapon && clamped > 0.35f) {
            int glowAlpha = fullChargePulse ? Math.round(55 + 45 * (1.0f - pulsePhase01)) : Math.round(32 * clamped);
            g.fill(x - 1, y - 1, x + outerW + 1, y + outerH + 1, withFixedAlpha(borderCol, glowAlpha));
        }

        // 左右两端 2×3px 阶梯黄铜封口端头/柳钉
        int capCol = isChargingWeapon ? borderCol : BRASS;
        g.fill(x - 2, y + 1, x, y + outerH - 1, capCol);
        g.fill(x - 1, y + 2, x, y + 3, BRASS_HI);
        g.fill(x + outerW, y + 1, x + outerW + 2, y + outerH - 1, capCol);
        g.fill(x + outerW, y + 2, x + outerW + 1, y + 3, BRASS_HI);

        // 1px 拉丝黄铜外框 + 0xD0080D1A 深色凹槽底
        g.fill(x, y, x + outerW, y + 1, borderCol);
        g.fill(x, y + outerH - 1, x + outerW, y + outerH, borderCol);
        g.fill(x, y + 1, x + 1, y + outerH - 1, borderCol);
        g.fill(x + outerW - 1, y + 1, x + outerW, y + outerH - 1, borderCol);
        g.fill(x + 1, y + 1, x + 1 + innerW, y + outerH - 1, GROOVE_BG);

        // 填充进度条（上沿 1px 高光条 + 主体 2px 暖金/珊瑚绯红填充，右端亮边点缀）
        int fillW = Math.round(innerW * clamped);
        if (fillW > 0) {
            int fx0 = x + 1;
            int fx1 = fx0 + fillW;
            g.fill(fx0, y + 1, fx1, y + 2, fillHiCol);
            g.fill(fx0, y + 2, fx1, y + outerH - 1, fillBodyCol);
            if (fillW >= 2 && !fullChargePulse) {
                g.fill(fx1 - 1, y + 1, fx1, y + outerH - 1, BRASS_HI);
            }
        }

        // 20% 警戒阈值暗铜竖向刻度线（外加 50% / 80% 顶边微刻痕增强精密表尺质感）
        int tick20X = x + 1 + Math.round(innerW * 0.20f);
        g.fill(tick20X, y, tick20X + 1, y + outerH, isChargingWeapon ? withFixedAlpha(BRASS_DARK, 0xAA) : BRASS_DIM);
        int tick50X = x + 1 + innerW / 2;
        int tick80X = x + 1 + Math.round(innerW * 0.80f);
        g.fill(tick50X, y + 1, tick50X + 1, y + 2, 0x554A3B22);
        g.fill(tick80X, y + 1, tick80X + 1, y + 2, 0x554A3B22);

        // 左侧徽记位：非蓄力时配暗金托盘渲染 STAMINA_ICON；蓄力时不留空缺，绘制程序化黄铜菱形蓄力准星
        int iconSize = 9;
        int iconX = x - 5 - iconSize;
        int iconY = centerY - iconSize / 2;
        int icx = iconX + iconSize / 2;
        int icy = iconY + iconSize / 2;

        if (!isChargingWeapon) {
            drawChamferPlaque(g, iconX - 1, iconY - 1, iconSize + 2, iconSize + 2,
                    SURFACE_SUB_TOP, SURFACE_SUB_BOTTOM, BRASS_DARK, 0);
            if (staminaSprite != null) {
                g.blitSprite(staminaSprite, iconX, iconY, iconSize, iconSize);
            }
        } else {
            drawChargeReticleEmblem(g, icx, icy, borderCol, fillHiCol, clamped, fullChargePulse);
        }
    }

    /** 程序化黄铜菱形剑锋/蓄力准星徽记（9×9px 范围，随蓄力点亮核心）。 */
    private static void drawChargeReticleEmblem(GuiGraphics g, int cx, int cy,
                                                int rimColor, int coreColor, float charge01, boolean fullPulse) {
        // 暗皮革底托
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, SURFACE_BOTTOM);
        // 十字准星外翼
        g.fill(cx, cy - 5, cx + 1, cy - 3, rimColor);
        g.fill(cx, cy + 4, cx + 1, cy + 6, rimColor);
        g.fill(cx - 5, cy, cx - 3, cy + 1, rimColor);
        g.fill(cx + 4, cy, cx + 6, cy + 1, rimColor);
        // 阶梯菱形黄铜外环
        g.fill(cx - 1, cy - 3, cx + 2, cy - 2, rimColor);
        g.fill(cx - 1, cy + 3, cx + 2, cy + 4, rimColor);
        g.fill(cx - 3, cy - 1, cx - 2, cy + 2, rimColor);
        g.fill(cx + 3, cy - 1, cx + 4, cy + 2, rimColor);
        g.fill(cx - 2, cy - 2, cx - 1, cy - 1, rimColor);
        g.fill(cx + 2, cy - 2, cx + 3, cy - 1, rimColor);
        g.fill(cx - 2, cy + 2, cx - 1, cy + 3, rimColor);
        g.fill(cx + 2, cy + 2, cx + 3, cy + 3, rimColor);
        // 中心锋芒晶核
        if (charge01 > 0.05f || fullPulse) {
            int core = fullPulse ? coreColor : lerpColor(BRASS, BRASS_HI, charge01);
            drawMicroDiamond(g, cx, cy, core);
        } else {
            g.fill(cx, cy, cx + 1, cy + 1, BRASS_DIM);
        }
    }

    // ==================== 9. 区域 D：底部常驻快捷栏「暗摩洛哥皮革 + 双层拉丝黄铜底座」 ====================

    /**
     * 在原版标准快捷栏坐标 {@code (x = guiWidth/2 - 91, y = guiHeight - 22, 182×22)} 绘制暗皮革双层黄铜底座。
     * 9 个 18×18 凹槽中心严格对齐原版物品坐标 {@code (x + 3 + i * 20, y + 3)} 与 {@code HotbarCooldownRenderer}。
     */
    public static void renderTrainHotbar(GuiGraphics g, Font font, int x, int y, int width, int height,
                                         @Nullable LocalPlayer player) {
        int x1 = x + width;
        int y1 = y + height;
        int selected = player != null ? player.getInventory().selected : -1;

        // 外围环境暗影托底
        g.fill(x - 1, y + 2, x1 + 1, y1, 0x38000000);

        // 182×22 切角暗摩洛哥皮革主底板
        g.fill(x + 2, y, x1 - 2, y + 1, SURFACE_TOP);
        g.fill(x + 1, y + 1, x1 - 1, y + 2, SURFACE_TOP);
        g.fillGradient(x, y + 2, x1, y1 - 2, SURFACE_TOP, SURFACE_BOTTOM);
        g.fill(x + 1, y1 - 2, x1 - 1, y1 - 1, SURFACE_BOTTOM);
        g.fill(x + 2, y1 - 1, x1 - 2, y1, SURFACE_BOTTOM);

        // 外层 BRASS_DIM 切角框（顶沿微受暖金高光）+ 内层双线微弱铜辉
        g.fill(x + 2, y, x1 - 2, y + 1, BRASS);
        g.fill(x + 2, y1 - 1, x1 - 2, y1, BRASS_DIM);
        g.fill(x, y + 2, x + 1, y1 - 2, BRASS_DIM);
        g.fill(x1 - 1, y + 2, x1, y1 - 2, BRASS_DIM);
        g.fill(x + 1, y + 1, x + 2, y + 2, BRASS);
        g.fill(x1 - 2, y + 1, x1 - 1, y + 2, BRASS);
        g.fill(x + 1, y1 - 2, x + 2, y1 - 1, BRASS_DIM);
        g.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, BRASS_DIM);
        // 内层双线暗金细压线
        g.fill(x + 2, y + 1, x1 - 2, y + 2, 0x44F4D894);
        g.fill(x + 2, y1 - 2, x1 - 2, y1 - 1, 0x554A3B22);

        // 左右两侧铸造黄铜包角耳扣与柳钉修饰
        g.fill(x - 2, y + 6, x, y1 - 6, BRASS_DIM);
        g.fill(x - 1, y + 7, x, y1 - 7, BRASS);
        g.fill(x - 1, y + height / 2 - 1, x, y + height / 2 + 1, BRASS_HI);

        g.fill(x1, y + 6, x1 + 2, y1 - 6, BRASS_DIM);
        g.fill(x1, y + 7, x1 + 1, y1 - 7, BRASS);
        g.fill(x1, y + height / 2 - 1, x1 + 1, y + height / 2 + 1, BRASS_HI);

        // 四角微型黄铜 L 型包角高光
        g.fill(x + 2, y, x + 6, y + 1, BRASS_HI);
        g.fill(x1 - 6, y, x1 - 2, y + 1, BRASS_HI);

        // 9 个 18×18 内凹物品槽（严格包裹 x + 3 + i * 20, y + 3 的 16×16 物品）
        for (int i = 0; i < 9; i++) {
            int sx = x + 2 + i * 20;
            int sy = y + 2;
            int sx1 = sx + 18;
            int sy1 = sy + 18;
            boolean sel = (i == selected);

            // 槽间 2px 皮革立柱中央的暗铜车缝竖线
            if (i > 0) {
                g.fill(sx - 1, y + 4, sx, y1 - 4, 0x554A3B22);
            }

            // 深色内凹槽底 + 顶部内凹阴影 + 1px 暗铜槽缘
            g.fillGradient(sx, sy, sx1, sy1, SLOT_WELL_TOP, SLOT_WELL_BOTTOM);
            g.fill(sx + 1, sy + 1, sx1 - 1, sy + 2, 0x6E000000);
            g.fill(sx + 1, sy + 2, sx1 - 1, sy + 3, 0x26000000);

            int slotEdgeTop = sel ? BRASS : 0xAA4A3B22;
            int slotEdgeBot = sel ? BRASS : 0x888A6A35;
            g.fill(sx, sy, sx1, sy + 1, slotEdgeTop);
            g.fill(sx, sy1 - 1, sx1, sy1, slotEdgeBot);
            g.fill(sx, sy + 1, sx + 1, sy1 - 1, slotEdgeTop);
            g.fill(sx1 - 1, sy + 1, sx1, sy1 - 1, slotEdgeBot);

            // 左上角 0.5f 缩放的 1~9 暗铜色微标（与 TicketMenuTray.renderStrip 呼应）
            if (font != null) {
                int labelCol = sel ? withFixedAlpha(BRASS_HI, 0xCC) : withFixedAlpha(BRASS_DIM, 0x8C);
                g.pose().pushPose();
                g.pose().translate(sx + 1.5f, sy + 1.5f, 0.0f);
                g.pose().scale(0.5f, 0.5f, 1.0f);
                g.drawString(font, HOTBAR_LABELS[i], 0, 0, labelCol, false);
                g.pose().popPose();
            }
        }
    }

    /**
     * 在原版选中框坐标 {@code (selX = hotbarX - 1 + selected * 20, selY = hotbarY - 1, 24×23)}
     * 绘制双层高光拉丝黄铜选中框、柔和呼吸暖金光晕与上下对称 3×2px 黄铜定位卡扣。
     */
    public static void renderTrainHotbarSelection(GuiGraphics g, int selX, int selY, int width, int height) {
        // selX + 3, selY + 3 精确对应当前选中槽的 18×18 外框左上角
        int sx = selX + 3;
        int sy = selY + 3;
        int sx1 = sx + 18;
        int sy1 = sy + 18;

        float breathe = 0.78f + 0.22f * Mth.sin((Util.getMillis() % 2400L) / 2400.0f * Mth.TWO_PI);

        // 外围柔和暖金微光晕 + 槽内暖光提亮
        int outerHalo = withFixedAlpha(BRASS_HI, Math.round(46 * breathe));
        g.fill(sx - 2, sy - 1, sx1 + 2, sy1 + 1, outerHalo);
        g.fill(sx - 1, sy - 2, sx1 + 1, sy - 1, outerHalo);
        g.fill(sx - 1, sy1 + 1, sx1 + 1, sy1 + 2, outerHalo);
        g.fillGradient(sx + 1, sy + 1, sx1 - 1, sy1 - 1,
                withFixedAlpha(BRASS_HI, Math.round(32 * breathe)),
                withFixedAlpha(BRASS, Math.round(14 * breathe)));

        // 外层 20×20 切角拉丝黄铜副框
        g.fill(sx, sy - 1, sx1, sy, BRASS);
        g.fill(sx, sy1, sx1, sy1 + 1, BRASS);
        g.fill(sx - 1, sy, sx, sy1, BRASS);
        g.fill(sx1, sy, sx1 + 1, sy1, BRASS);

        // 内层 18×18 高光亮香槟黄铜主框
        g.fill(sx, sy, sx1, sy + 1, BRASS_HI);
        g.fill(sx, sy1 - 1, sx1, sy1, BRASS_HI);
        g.fill(sx, sy + 1, sx + 1, sy1 - 1, BRASS_HI);
        g.fill(sx1 - 1, sy + 1, sx1, sy1 - 1, BRASS_HI);

        // 顶边与底边中央对称 3×2px 黄铜三角定位卡扣
        int midX = sx + 9;
        g.fill(midX - 1, sy - 2, midX + 2, sy - 1, BRASS_HI);
        g.fill(midX, sy - 1, midX + 1, sy + 1, 0xFFFFFFFF);

        g.fill(midX - 1, sy1 + 1, midX + 2, sy1 + 2, BRASS_HI);
        g.fill(midX, sy1 - 1, midX + 1, sy1 + 1, BRASS_HI);
    }
}
