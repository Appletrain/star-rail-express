// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.contract.client.BalanceDisplayMaskApi;
import io.wifi.starrailexpress.api.CoinDisplayApi;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.StaminaExhaustionRules;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.KeybindContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * 「星夜卧铺列车 · 暗皮革与古董拉丝黄铜」局外常驻 HUD 统一视觉与流式布局辅助器。
 *
 * <p>设计约束：
 * <ul>
 *   <li>与 {@code habitrain_core} 的 {@code RailArt} / {@code DecoArt} 以及 {@code UnifiedSkillHud} 严格共享色彩令牌；</li>
 *   <li>面向 {@link FakeGuiGraphics} 的全部方法仅调用受 {@code OptimizedTextRenderer} 录制且捕获
 *       {@code Matrix4f} 的 {@code fill}、{@code fillGradient}、{@code drawString}，零原生顶点与零 GL 状态篡改；</li>
 *   <li>支持局内停电（Blackout）3 幕冷氧化青铜应急态与镇流器复电 {@code 2700K} 暖金金属流光扫掠（兼容 {@code F6} 低动效）；</li>
 *   <li>零新增方块或 GUI 图集贴图，零每帧重型对象分配。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class TrainHudChrome {

    // ==================== 1. 统一设计令牌（编译期常量严格锁定） ====================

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

    // ==================== 1B. Module 6 停电应急深渊皮革、冷氧化青铜与复电流光令牌 ====================

    /** 停电应急深渊暗皮革底板（Act 1 & Act 2）。 */
    public static final int EMERGENCY_SURFACE_TOP = 0xEC090E1A;
    public static final int EMERGENCY_SURFACE_BOTTOM = 0xF4050810;
    public static final int EMERGENCY_SURFACE_SUB_TOP = 0xC4090E1A;
    public static final int EMERGENCY_SURFACE_SUB_BOTTOM = 0xD2050810;

    /** 停电态冷氧化应急青铜四阶（Cold Oxidized Emergency Bronze）。 */
    public static final int EMERGENCY_BRONZE_HI = 0xFF826A40;
    public static final int EMERGENCY_BRONZE = 0xFF5C4928;
    public static final int EMERGENCY_BRONZE_DIM = 0xFF3A2D18;
    public static final int EMERGENCY_BRONZE_DARK = 0xFF241B0E;

    /** 停电态快捷栏选中框暖古董青铜令牌（比冷青铜底框醒目可读，同时消除刺眼亮金/白光晕）。 */
    public static final int EMERGENCY_SELECTION_PIN_HI = 0xFFC89B4B;
    public static final int EMERGENCY_SELECTION_BRONZE = 0xFF9E7838;
    public static final int EMERGENCY_SELECTION_OUTER = 0xFF6B5024;

    /** 停电精密嵌入式包角铆钉语义色：乘客克制深绯红 vs 猎手/杀手冷青银。 */
    public static final int EMERGENCY_CORNER_CRIMSON = 0xFFB83A38;
    public static final int EMERGENCY_CORNER_HUNTER = 0xFF8EB8C8;
    /** 启用应急包角铆钉的停电混合阈值。 */
    public static final float EMERGENCY_CORNER_THRESHOLD = 0.25f;

    /** Act 3 镇流器复电 2700K 暖金金属流光扫掠色彩与半带宽（总宽 ~28px）。 */
    public static final int REIGNITION_SHEEN_CORE = 0xFFF8E6B4;
    public static final int REIGNITION_SHEEN_EDGE = 0xFFE8C478;
    private static final int REIGNITION_SHEEN_HALF_WIDTH = 14;
    private static final long EXTERNAL_BLACKOUT_HOLD_NANOS = 250_000_000L;

    /** 右上角多字符自适应键帽胶囊（如 左Alt / Left Alt / Shift）水平内边距（+6px）与标签间距（4px）。 */
    public static final int KEYCAP_PILL_PADDING = 6;
    public static final int KEYCAP_LABEL_GAP = 4;

    private static final String[] HOTBAR_LABELS = {"1", "2", "3", "4", "5", "6", "7", "8", "9"};
    private static final String COIN_GLYPH = "\uE781";

    // ==================== 2. 跨帧稳定的流式锚点与停电动态状态桥 ====================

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

    // Module 6 动态客户端停电应急状态（默认 0, 0, false，单元测试零侵入）
    private static volatile float emergencyBlackoutBlend = 0.0f;
    private static volatile float reignitionSheenProgress = 0.0f;
    private static volatile boolean hunterNightVisionMode = false;
    private static volatile long lastExternalBlackoutNanos = 0L;

    private TrainHudChrome() {
    }

    // ==================== 2B. Module 6 停电应急状态桥与动态色盘解析器 ====================

    /**
     * 设置客户端 HUD 停电应急冷氧化青铜混合度、Act 3 复电暖金扫掠进度及猎手夜视模式。
     */
    public static void setEmergencyBlackoutState(float blackoutBlend,
                                                 float reignitionSheenProgressVal,
                                                 boolean hunterNightVision) {
        lastExternalBlackoutNanos = System.nanoTime();
        applyEmergencyBlackoutStateInternal(blackoutBlend, reignitionSheenProgressVal, hunterNightVision);
    }

    /** L1 后备观察器入口：仅在外部 L2 编排器未接管时同步 HUD 停电状态。 */
    static void applyFallbackEmergencyBlackoutState(float blackoutBlend,
                                                    float reignitionSheenProgressVal,
                                                    boolean hunterNightVision,
                                                    long nowNanos) {
        long stamp = lastExternalBlackoutNanos;
        if (stamp != 0L && (nowNanos - stamp) >= 0L && (nowNanos - stamp) <= EXTERNAL_BLACKOUT_HOLD_NANOS) {
            return;
        }
        applyEmergencyBlackoutStateInternal(blackoutBlend, reignitionSheenProgressVal, hunterNightVision);
    }

    private static void applyEmergencyBlackoutStateInternal(float blackoutBlend,
                                                            float reignitionSheenProgressVal,
                                                            boolean hunterNightVision) {
        float clampedBlend = Float.isFinite(blackoutBlend) ? Mth.clamp(blackoutBlend, 0.0f, 1.0f) : 0.0f;
        float clampedSheen = Float.isFinite(reignitionSheenProgressVal)
                ? Mth.clamp(reignitionSheenProgressVal, 0.0f, 1.0f)
                : 0.0f;
        boolean changed = Math.abs(clampedBlend - emergencyBlackoutBlend) > 0.004f
                || Math.abs(clampedSheen - reignitionSheenProgress) > 0.004f
                || hunterNightVision != hunterNightVisionMode;
        emergencyBlackoutBlend = clampedBlend;
        reignitionSheenProgress = clampedSheen;
        hunterNightVisionMode = hunterNightVision;
        if (changed) {
            markHudTickCacheDirtySafe();
        }
    }

    /** 重置客户端 HUD 停电应急状态（断线重连、世界切换或测试清理时调用）。 */
    public static void resetEmergencyBlackoutState() {
        lastExternalBlackoutNanos = 0L;
        applyEmergencyBlackoutStateInternal(0.0f, 0.0f, false);
    }

    public static float getEmergencyBlackoutBlend() {
        return emergencyBlackoutBlend;
    }

    /** 返回当前有效复电流光进度；开启 {@code F6} 低动效时严格返回 {@code 0.0f}。 */
    public static float getReignitionSheenProgress() {
        return SleeperModalChrome.isLowMotion() ? 0.0f : reignitionSheenProgress;
    }

    public static boolean isHunterNightVisionMode() {
        return hunterNightVisionMode;
    }

    public static int activeSurfaceTop() {
        float b = emergencyBlackoutBlend;
        return b <= 0.001f ? SURFACE_TOP : lerpColor(SURFACE_TOP, EMERGENCY_SURFACE_TOP, b);
    }

    public static int activeSurfaceBottom() {
        float b = emergencyBlackoutBlend;
        return b <= 0.001f ? SURFACE_BOTTOM : lerpColor(SURFACE_BOTTOM, EMERGENCY_SURFACE_BOTTOM, b);
    }

    public static int activeSurfaceSubTop() {
        float b = emergencyBlackoutBlend;
        return b <= 0.001f ? SURFACE_SUB_TOP : lerpColor(SURFACE_SUB_TOP, EMERGENCY_SURFACE_SUB_TOP, b);
    }

    public static int activeSurfaceSubBottom() {
        float b = emergencyBlackoutBlend;
        return b <= 0.001f ? SURFACE_SUB_BOTTOM : lerpColor(SURFACE_SUB_BOTTOM, EMERGENCY_SURFACE_SUB_BOTTOM, b);
    }

    public static int activeBrassHi() {
        float b = emergencyBlackoutBlend;
        return b <= 0.001f ? BRASS_HI : lerpColor(BRASS_HI, EMERGENCY_BRONZE_HI, b);
    }

    public static int activeBrass() {
        float b = emergencyBlackoutBlend;
        return b <= 0.001f ? BRASS : lerpColor(BRASS, EMERGENCY_BRONZE, b);
    }

    public static int activeBrassDim() {
        float b = emergencyBlackoutBlend;
        return b <= 0.001f ? BRASS_DIM : lerpColor(BRASS_DIM, EMERGENCY_BRONZE_DIM, b);
    }

    public static int activeBrassDark() {
        float b = emergencyBlackoutBlend;
        return b <= 0.001f ? BRASS_DARK : lerpColor(BRASS_DARK, EMERGENCY_BRONZE_DARK, b);
    }

    /** 停电态快捷栏选中框主高亮边色（平滑氧化至暖古董青铜 {@code 0xFF9E7838} / {@code 0xFFC89B4B} 体系）。 */
    public static int activeSelectionBrassHi() {
        float b = emergencyBlackoutBlend;
        int base = b <= 0.001f ? BRASS_HI : lerpColor(BRASS_HI, EMERGENCY_SELECTION_BRONZE, b);
        if (hunterNightVisionMode && b > 0.05f) {
            base = lerpColor(base, EMERGENCY_CORNER_HUNTER, 0.28f * b);
        }
        return base;
    }

    /** 停电态快捷栏选中框外层副框色。 */
    public static int activeSelectionBrass() {
        float b = emergencyBlackoutBlend;
        int base = b <= 0.001f ? BRASS : lerpColor(BRASS, EMERGENCY_SELECTION_OUTER, b);
        if (hunterNightVisionMode && b > 0.05f) {
            base = lerpColor(base, EMERGENCY_CORNER_HUNTER, 0.18f * b);
        }
        return base;
    }

    /**
     * 当 {@code blackoutBlend >= 0.25f} 时返回按 {@code blackoutBlend} 缩放透明度的精密嵌入式包角铆钉颜色：
     * 乘客态为克制深绯红 {@code 0xFFB83A38}，猎手夜视态为冷青银 {@code 0xFF8EB8C8}；未达阈值时返回 {@code 0}。
     */
    public static int activeEmergencyCornerAccent() {
        float b = emergencyBlackoutBlend;
        if (b < EMERGENCY_CORNER_THRESHOLD) {
            return 0;
        }
        int base = hunterNightVisionMode ? EMERGENCY_CORNER_HUNTER : EMERGENCY_CORNER_CRIMSON;
        return withAlpha(base, b);
    }

    private static boolean isReignitionSheenActive() {
        if (SleeperModalChrome.isLowMotion()) {
            return false;
        }
        float s = reignitionSheenProgress;
        return s >= 0.01f && s <= 0.99f;
    }

    private static void markHudTickCacheDirtySafe() {
        try {
            OptimizedTextRenderer.INSTANCE.markTickDirty();
        } catch (Throwable ignored) {
        }
    }

    // ==================== 2C. 顶部流式布局状态 ====================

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

    /**
     * Resets all transient HUD chrome layout anchors, blackout blend overrides, and shared coin roller state
     * so leaving a server or starting a fresh singleplayer world leaves zero stale state.
     */
    public static void resetSessionState() {
        resetEmergencyBlackoutState();
        tickTopCursorY = 8;
        topCenterBottomY = -1;
        topRightMoneyBottomY = 20;
        clearStagedHudBalance();
        SHARED_COIN_BALANCE.reset();
        StoreRenderer.offsetDelta = 0.0f;
        HudStoreRenderer.offsetDelta = 0.0f;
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
            SRERole role = SREClient.gameComponent.getDisplayRole(mc.player);
            boolean canSeeTime = (role != null && role.canSeeTime())
                    || GameUtils.isPlayerSpectatingOrCreative(mc.player)
                    || SREClient.cachedCanSeeTime;
            if (canSeeTime) {
                y = 20;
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

    // ==================== 3B. 自适应宽度键帽胶囊与右侧提示行无碰撞排版（[R06-D3b]） ====================

    /** 快捷键提示行的三段结构：前置标签、键帽文字（如 {@code 左Alt} / {@code Left Alt} / {@code H}）、后置标签。 */
    public record KeyPromptParts(String prefix, String keyText, String suffix) {
    }

    /** 右对齐键帽提示行的精确像素布局（保证键帽宽 = {@code width(keyText) + 6}，与相邻标签严格保持 {@code 4px} 净距、零重叠）。 */
    public record KeyPromptLayout(
            int prefixX, int prefixW,
            int pillX, int pillW,
            int keyTextX, int keyTextW,
            int suffixX, int suffixW) {
    }

    /**
     * 计算右对齐键帽提示行的无碰撞坐标，完美适配单字符（{@code V} / {@code H}）与多字符（{@code 左Alt} / {@code Left Alt} / {@code Shift}）。
     */
    public static KeyPromptLayout computeRightAlignedKeyPromptLayout(int rightEdge,
                                                                     @Nullable String prefix,
                                                                     String keyText,
                                                                     @Nullable String suffix,
                                                                     ToIntFunction<String> widthMeasurer) {
        String cleanPrefix = prefix == null ? "" : prefix.trim();
        String cleanKey = keyText == null ? "" : keyText.trim();
        String cleanSuffix = suffix == null ? "" : suffix.trim();

        int prefixW = cleanPrefix.isEmpty() ? 0 : Math.max(0, widthMeasurer.applyAsInt(cleanPrefix));
        int keyW = cleanKey.isEmpty() ? 0 : Math.max(0, widthMeasurer.applyAsInt(cleanKey));
        int suffixW = cleanSuffix.isEmpty() ? 0 : Math.max(0, widthMeasurer.applyAsInt(cleanSuffix));
        int pillW = cleanKey.isEmpty() ? 0 : (keyW + KEYCAP_PILL_PADDING);

        int cursor = rightEdge;
        int suffixX = cursor;
        if (suffixW > 0) {
            suffixX = cursor - suffixW;
            cursor = suffixX - KEYCAP_LABEL_GAP;
        }

        int pillX = cursor - pillW;
        int keyTextX = pillX + (pillW - keyW) / 2;
        cursor = pillX;

        int prefixX = cursor;
        if (prefixW > 0) {
            prefixX = cursor - KEYCAP_LABEL_GAP - prefixW;
        }

        return new KeyPromptLayout(prefixX, prefixW, pillX, pillW, keyTextX, keyW, suffixX, suffixW);
    }

    /**
     * 从包含 {@link KeybindContents} 参数的提示 {@link Component}（如 {@code message.tip.for_killer}、
     * {@code message.tip.for_taskpoint}、{@code message.tip.voice_setting}、{@code noellesroles.hud.fold_help_display_tip}）
     * 中无损拆解 {@code (prefix, keyText, suffix)}。
     */
    @Nullable
    public static KeyPromptParts extractKeyPromptParts(@Nullable Component component) {
        if (component == null || !(component.getContents() instanceof TranslatableContents tc)) {
            return null;
        }
        Object[] args = tc.getArgs();
        if (args == null || args.length != 1 || !(args[0] instanceof Component argComp)) {
            return null;
        }
        String key = tc.getKey();
        boolean isKeybindArg = argComp.getContents() instanceof KeybindContents;
        boolean isKnownKeyPrompt = key != null && (key.startsWith("message.tip.for_")
                || "message.tip.voice_setting".equals(key)
                || key.endsWith("_help_display_tip"));
        if (!isKeybindArg && !isKnownKeyPrompt) {
            return null;
        }
        String keyText = cleanPlainText(argComp);
        if (keyText.isEmpty()) {
            return null;
        }
        if (key != null) {
            try {
                Language lang = Language.getInstance();
                if (lang != null) {
                    String rawTemplate = StringUtil.stripColor(lang.getOrDefault(key));
                    KeyPromptParts fromTemplate = splitKeyTemplate(rawTemplate, keyText);
                    if (fromTemplate != null) {
                        return fromTemplate;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        String full = cleanPlainText(component);
        int idx = full.lastIndexOf(keyText);
        if (idx >= 0) {
            String prefix = full.substring(0, idx).trim();
            String suffix = full.substring(idx + keyText.length()).trim();
            return new KeyPromptParts(prefix, keyText, suffix);
        }
        return null;
    }

    @Nullable
    static KeyPromptParts splitKeyTemplate(@Nullable String rawTemplate, String keyText) {
        if (rawTemplate == null || rawTemplate.isEmpty() || keyText == null || keyText.trim().isEmpty()) {
            return null;
        }
        String cleanKey = keyText.trim();
        int tokenIdx = rawTemplate.indexOf("%1$s");
        int tokenLen = 4;
        if (tokenIdx < 0) {
            tokenIdx = rawTemplate.indexOf("%s");
            tokenLen = 2;
        }
        if (tokenIdx < 0) {
            return null;
        }
        String prefix = rawTemplate.substring(0, tokenIdx).trim();
        String suffix = rawTemplate.substring(tokenIdx + tokenLen).trim();
        return new KeyPromptParts(prefix, cleanKey, suffix);
    }

    /** 构建保留完整文本且自动附带键帽分段元数据的 {@link TelegraphEntry}。 */
    public static TelegraphEntry createTelegraphEntry(@Nullable Component component, int alertLevel, boolean positiveState) {
        String clean = cleanPlainText(component);
        return new TelegraphEntry(clean, alertLevel, positiveState, extractKeyPromptParts(component));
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

    /** 安全绘制文字（FakeGuiGraphics FormattedCharSequence 版）：严格过滤 alpha < 8。 */
    public static void drawSafeString(FakeGuiGraphics g, Font font,
                                      @Nullable net.minecraft.util.FormattedCharSequence seq,
                                      int x, int y, int argb, boolean shadow) {
        if (seq == null || (argb >>> 24) < 8) {
            return;
        }
        g.drawString(font, seq, x, y, argb, shadow);
    }

    /** 安全绘制文字（GuiGraphics String 版）：严格过滤 alpha < 8。 */
    public static void drawSafeString(GuiGraphics g, Font font, @Nullable String text,
                                      int x, int y, int argb, boolean shadow) {
        if (text == null || text.isEmpty() || (argb >>> 24) < 8) {
            return;
        }
        g.drawString(font, text, x, y, argb, shadow);
    }

    /** 安全绘制文字（GuiGraphics Component 版）：严格过滤 alpha < 8。 */
    public static void drawSafeString(GuiGraphics g, Font font, @Nullable Component text,
                                      int x, int y, int argb, boolean shadow) {
        if (text == null || (argb >>> 24) < 8) {
            return;
        }
        g.drawString(font, text, x, y, argb, shadow);
    }

    /**
     * 在准星下方绘制 1.0f 整数像素对齐的紧凑暗摩洛哥皮革黄铜微标签（FakeGuiGraphics 20 TPS 缓存安全）。
     *
     * @return 下一行微标签的建议起始 Y 坐标（含 2px 行距）
     */
    public static int drawCenteredMicroTag(FakeGuiGraphics g, Font font, int centerX, int topY,
                                           @Nullable Component text, int textColor, int borderColor) {
        if (text == null || (textColor >>> 24) < 8) {
            return topY;
        }
        String plain = cleanPlainText(text);
        if (plain.isEmpty() && text.getString().isEmpty()) {
            return topY;
        }
        int tw = Math.max(1, font.width(text));
        int padX = 5;
        int tagH = font.lineHeight + 4;
        int tagW = tw + padX * 2;
        int tagX = centerX - tagW / 2;
        drawChamferPlaque(g, tagX, topY, tagW, tagH,
                activeSurfaceSubTop(), activeSurfaceSubBottom(),
                borderColor, activeBrass());
        drawSafeString(g, font, text, centerX - tw / 2, topY + 2, textColor, true);
        return topY + tagH + 2;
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
        // [R06-D4] 停电应急嵌入式平齐包角铆钉（紧贴上下水平边框/切角顶点，零外凸悬空红耳）
        int cornerTick = activeEmergencyCornerAccent();
        if ((cornerTick >>> 24) >= 8 && h >= 8) {
            drawFlushPlaqueCornerRivetsFake(g, x, y, x1, y1, w, cornerTick);
        }
        // Act 3 镇流器复电 2700K 暖金金属流光扫掠（仅 fill，F6 低动效下抑制）
        if (isReignitionSheenActive() && w >= 8) {
            drawBorderReignitionSheenFake(g, x + 1, x1 - 1, y, y1 - 1, x, x1 - 1, y + 1, y1 - 1);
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
        int cornerTick = activeEmergencyCornerAccent();
        if ((cornerTick >>> 24) >= 8 && h >= 8) {
            drawFlushPlaqueCornerRivetsReal(g, x, y, x1, y1, w, cornerTick);
        }
        if (isReignitionSheenActive() && w >= 8) {
            drawBorderReignitionSheenReal(g, x + 1, x1 - 1, y, y1 - 1, x, x1 - 1, y + 1, y1 - 1);
        }
    }

    private static void drawFlushPlaqueCornerRivetsFake(FakeGuiGraphics g, int x, int y, int x1, int y1, int w, int col) {
        if (w >= 20) {
            // 完整铭牌：平齐嵌于上下水平边框线上的 2x1 精密铆钉（绝不越出切角轮廓）
            g.fill(x + 2, y, x + 4, y + 1, col);
            g.fill(x1 - 4, y, x1 - 2, y + 1, col);
            g.fill(x + 2, y1 - 1, x + 4, y1, col);
            g.fill(x1 - 4, y1 - 1, x1 - 2, y1, col);
        } else if (w >= 10) {
            // 小型图标底座（如 11x11 [⚡] 托盘）：仅在四角内折斜面顶点点缀 1x1 嵌入式微铆钉
            int subtle = withAlpha(col, 0.72f);
            if ((subtle >>> 24) >= 8) {
                g.fill(x + 1, y + 1, x + 2, y + 2, subtle);
                g.fill(x1 - 2, y + 1, x1 - 1, y + 2, subtle);
                g.fill(x + 1, y1 - 2, x + 2, y1 - 1, subtle);
                g.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, subtle);
            }
        }
    }

    private static void drawFlushPlaqueCornerRivetsReal(GuiGraphics g, int x, int y, int x1, int y1, int w, int col) {
        if (w >= 20) {
            g.fill(x + 2, y, x + 4, y + 1, col);
            g.fill(x1 - 4, y, x1 - 2, y + 1, col);
            g.fill(x + 2, y1 - 1, x + 4, y1, col);
            g.fill(x1 - 4, y1 - 1, x1 - 2, y1, col);
        } else if (w >= 10) {
            int subtle = withAlpha(col, 0.72f);
            if ((subtle >>> 24) >= 8) {
                g.fill(x + 1, y + 1, x + 2, y + 2, subtle);
                g.fill(x1 - 2, y + 1, x1 - 1, y + 2, subtle);
                g.fill(x + 1, y1 - 2, x + 2, y1 - 1, subtle);
                g.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, subtle);
            }
        }
    }

    /**
     * 使用纯 {@code fill} 绘制约 {@code 28px} 宽的 {@code 2700K} 暖金金属高光带自左向右掠过边框（FakeGuiGraphics）。
     */
    private static void drawBorderReignitionSheenFake(FakeGuiGraphics g,
                                                      int borderMinX, int borderMaxX,
                                                      int topBorderY, int bottomBorderY,
                                                      int leftBorderX, int rightBorderX,
                                                      int sideMinY, int sideMaxY) {
        float sheen = getReignitionSheenProgress();
        if (sheen < 0.01f || sheen > 0.99f || borderMaxX <= borderMinX) {
            return;
        }
        float env = Mth.sin(Mth.clamp(sheen, 0.0f, 1.0f) * Mth.PI);
        int center = Math.round(Mth.lerp(sheen,
                borderMinX - REIGNITION_SHEEN_HALF_WIDTH,
                borderMaxX + REIGNITION_SHEEN_HALF_WIDTH));

        fillClippedHorizontalFake(g, borderMinX, borderMaxX,
                center - REIGNITION_SHEEN_HALF_WIDTH, center + REIGNITION_SHEEN_HALF_WIDTH,
                topBorderY, withAlpha(REIGNITION_SHEEN_EDGE, 0.36f * env));
        fillClippedHorizontalFake(g, borderMinX, borderMaxX,
                center - 8, center + 8,
                topBorderY, withAlpha(REIGNITION_SHEEN_EDGE, 0.72f * env));
        fillClippedHorizontalFake(g, borderMinX, borderMaxX,
                center - 3, center + 3,
                topBorderY, withAlpha(REIGNITION_SHEEN_CORE, 0.94f * env));

        fillClippedHorizontalFake(g, borderMinX, borderMaxX,
                center - 10, center + 10,
                bottomBorderY, withAlpha(REIGNITION_SHEEN_EDGE, 0.30f * env));
        fillClippedHorizontalFake(g, borderMinX, borderMaxX,
                center - 3, center + 3,
                bottomBorderY, withAlpha(REIGNITION_SHEEN_CORE, 0.56f * env));

        if (sideMaxY > sideMinY) {
            int sideDistL = Math.abs(leftBorderX - center);
            if (sideDistL <= 6) {
                int sideCol = withAlpha(REIGNITION_SHEEN_EDGE, (1.0f - sideDistL / 7.0f) * 0.65f * env);
                if ((sideCol >>> 24) >= 4) {
                    g.fill(leftBorderX, sideMinY, leftBorderX + 1, sideMaxY, sideCol);
                }
            }
            int sideDistR = Math.abs(rightBorderX - center);
            if (sideDistR <= 6) {
                int sideCol = withAlpha(REIGNITION_SHEEN_EDGE, (1.0f - sideDistR / 7.0f) * 0.65f * env);
                if ((sideCol >>> 24) >= 4) {
                    g.fill(rightBorderX, sideMinY, rightBorderX + 1, sideMaxY, sideCol);
                }
            }
        }
    }

    /**
     * 使用纯 {@code fill} 绘制约 {@code 28px} 宽的 {@code 2700K} 暖金金属高光带自左向右掠过边框（GuiGraphics）。
     */
    private static void drawBorderReignitionSheenReal(GuiGraphics g,
                                                      int borderMinX, int borderMaxX,
                                                      int topBorderY, int bottomBorderY,
                                                      int leftBorderX, int rightBorderX,
                                                      int sideMinY, int sideMaxY) {
        float sheen = getReignitionSheenProgress();
        if (sheen < 0.01f || sheen > 0.99f || borderMaxX <= borderMinX) {
            return;
        }
        float env = Mth.sin(Mth.clamp(sheen, 0.0f, 1.0f) * Mth.PI);
        int center = Math.round(Mth.lerp(sheen,
                borderMinX - REIGNITION_SHEEN_HALF_WIDTH,
                borderMaxX + REIGNITION_SHEEN_HALF_WIDTH));

        fillClippedHorizontalReal(g, borderMinX, borderMaxX,
                center - REIGNITION_SHEEN_HALF_WIDTH, center + REIGNITION_SHEEN_HALF_WIDTH,
                topBorderY, withAlpha(REIGNITION_SHEEN_EDGE, 0.36f * env));
        fillClippedHorizontalReal(g, borderMinX, borderMaxX,
                center - 8, center + 8,
                topBorderY, withAlpha(REIGNITION_SHEEN_EDGE, 0.72f * env));
        fillClippedHorizontalReal(g, borderMinX, borderMaxX,
                center - 3, center + 3,
                topBorderY, withAlpha(REIGNITION_SHEEN_CORE, 0.94f * env));

        fillClippedHorizontalReal(g, borderMinX, borderMaxX,
                center - 10, center + 10,
                bottomBorderY, withAlpha(REIGNITION_SHEEN_EDGE, 0.30f * env));
        fillClippedHorizontalReal(g, borderMinX, borderMaxX,
                center - 3, center + 3,
                bottomBorderY, withAlpha(REIGNITION_SHEEN_CORE, 0.56f * env));

        if (sideMaxY > sideMinY) {
            int sideDistL = Math.abs(leftBorderX - center);
            if (sideDistL <= 6) {
                int sideCol = withAlpha(REIGNITION_SHEEN_EDGE, (1.0f - sideDistL / 7.0f) * 0.65f * env);
                if ((sideCol >>> 24) >= 4) {
                    g.fill(leftBorderX, sideMinY, leftBorderX + 1, sideMaxY, sideCol);
                }
            }
            int sideDistR = Math.abs(rightBorderX - center);
            if (sideDistR <= 6) {
                int sideCol = withAlpha(REIGNITION_SHEEN_EDGE, (1.0f - sideDistR / 7.0f) * 0.65f * env);
                if ((sideCol >>> 24) >= 4) {
                    g.fill(rightBorderX, sideMinY, rightBorderX + 1, sideMaxY, sideCol);
                }
            }
        }
    }

    private static void fillClippedHorizontalFake(FakeGuiGraphics g, int clipMinX, int clipMaxX,
                                                  int segX0, int segX1, int y, int argb) {
        if ((argb >>> 24) < 4) {
            return;
        }
        int x0 = Math.max(clipMinX, segX0);
        int x1 = Math.min(clipMaxX, segX1);
        if (x1 > x0) {
            g.fill(x0, y, x1, y + 1, argb);
        }
    }

    private static void fillClippedHorizontalReal(GuiGraphics g, int clipMinX, int clipMaxX,
                                                  int segX0, int segX1, int y, int argb) {
        if ((argb >>> 24) < 4) {
            return;
        }
        int x0 = Math.max(clipMinX, segX0);
        int x1 = Math.min(clipMaxX, segX1);
        if (x1 > x0) {
            g.fill(x0, y, x1, y + 1, argb);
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
        float blend = emergencyBlackoutBlend;
        int clockTop = blend <= 0.001f ? CLOCK_TOP : lerpColor(CLOCK_TOP, EMERGENCY_SURFACE_TOP, blend);
        int clockBottom = blend <= 0.001f ? CLOCK_BOTTOM : lerpColor(CLOCK_BOTTOM, EMERGENCY_SURFACE_BOTTOM, blend);
        int topBg = frozen ? STATE_FROZEN_BG : clockTop;
        int botBg = frozen ? 0xF2071320 : clockBottom;
        int mainTrim = frozen ? STATE_FROZEN : activeBrass();
        int dimTrim = frozen ? withFixedAlpha(STATE_FROZEN, 0xAA) : activeBrassDim();
        int hiTrim = frozen ? 0xFFB8E6FA : activeBrassHi();

        // 底缘柔和车站顶棚阴影
        g.fillGradient(x + 3, bottom, x1 - 3, bottom + 4, 0x48000000, 0x00000000);

        // 切角深蓝皮革主体（底角 2px 阶梯切角）
        g.fillGradient(x, 0, x1, bottom - 2, topBg, botBg);
        g.fill(x + 1, bottom - 2, x1 - 1, bottom - 1, botBg);
        g.fill(x + 2, bottom - 1, x1 - 2, bottom, botBg);

        // 上沿柔和受光高光带
        int sheenTop = blend <= 0.001f ? CLOCK_SHEEN : withAlpha(CLOCK_SHEEN, 1.0f - 0.65f * blend);
        g.fillGradient(x + 1, 0, x1 - 1, 8, sheenTop, 0x001C2A55);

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

        if (!frozen && isReignitionSheenActive() && width >= 12) {
            drawBorderReignitionSheenFake(g, x + 2, x1 - 2, 0, bottom - 1, x, x1 - 1, 0, bottom - 2);
        }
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
                activeBrassDim(), withFixedAlpha(STATE_SAFE, 0xAA));
        // 左右翡翠细辉光衬边
        g.fill(x + 1, topY + 3, x + 2, topY + h - 3, STATE_SAFE);
        g.fill(x + w - 2, topY + 3, x + w - 1, topY + h - 3, withFixedAlpha(STATE_SAFE, 0x88));

        // 左侧小盾牌/菱形标记 + 翡翠色标签与香槟白秒数混排
        int textY = topY + (h - font.lineHeight) / 2 + 1;
        int cursorX = x + padX;
        drawMicroDiamond(g, cursorX + 1, topY + h / 2, STATE_SAFE);
        cursorX += dotSpace;
        drawSafeString(g, font, prefix, cursorX, textY, STATE_SAFE, true);
        if (!suffix.isEmpty()) {
            drawSafeString(g, font, suffix, cursorX + prefixW, textY, TEXT_PRIMARY, true);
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

        int brassHi = activeBrassHi();
        int brass = activeBrass();
        int brassDim = activeBrassDim();

        int signalColor = signalProgressColor(clamped);
        int topBg = withAlpha(activeSurfaceTop(), alpha);
        int botBg = withAlpha(activeSurfaceBottom(), alpha);
        int border = withAlpha(brassDim, alpha);
        int cornerHi = withAlpha(brass, alpha * 0.85f);

        drawChamferPlaque(g, x, y, barW, barH, topBg, botBg, border, cornerHi);

        // 左右两端微型黄铜封口耳扣
        int capCol = withAlpha(brass, alpha);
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
            int barSpec = withAlpha(lerpColor(signalColor | 0xFF000000, brassHi, 0.45f), alpha);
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
        g.drawString(font, pctText, x + barW - 6 - pctW, textY, withAlpha(brassHi, alpha), true);
    }

    // ==================== 6. 区域 B：右上角「黄铜票币胶囊铭牌」（HudStoreRenderer & StoreRenderer 共用） ====================

    /** 局外常驻 HUD 与背包商店共用的票币滚动状态，避免打开背包时重复从 0 滚动。 */
    public static final RollingBalanceModel SHARED_COIN_BALANCE = new RollingBalanceModel();

    /** All wallet surfaces share this model. Never animate a newly hidden balance down from the real value. */
    public static int walletBalance(LocalPlayer player) {
        var balance = CoinDisplayApi.getDisplayedBalance(player);
        if (balance.isEmpty()) SHARED_COIN_BALANCE.hideDigits();
        return balance.orElse(0);
    }

    public static final class RollingBalanceModel {
        private final java.util.ArrayList<DigitRoller> digits = new java.util.ArrayList<>(6);
        private double target;
        private int lastClientPlayerTick = Integer.MIN_VALUE;

        public RollingBalanceModel() {
            this.digits.add(new DigitRoller(true));
        }

        public void reset() {
            this.target = 0.0;
            this.lastClientPlayerTick = Integer.MIN_VALUE;
            this.digits.clear();
            this.digits.add(new DigitRoller(true));
        }

        void hideDigits() {
            // A previous debit can still be rolling even when its target is already zero.
            target = 0;
            snapAllDigitsNow();
        }

        public void snapAllDigitsNow() {
            long intVal = Math.max(0L, (long) Math.floor(this.target + 1.0e-6));
            int requiredLen = Math.max(1, Long.toString(intVal).length());
            while (this.digits.size() < requiredLen) {
                this.digits.add(new DigitRoller(this.digits.isEmpty()));
            }
            while (this.digits.size() > requiredLen) {
                this.digits.remove(this.digits.size() - 1);
            }
            long divisor = 1L;
            for (int i = 0; i < this.digits.size(); i++) {
                double digitTarget = (i == 0) ? (double) intVal : (double) (intVal / divisor);
                this.digits.get(i).setTargetExact(digitTarget);
                this.digits.get(i).snapToTarget();
                divisor *= 10L;
            }
        }

        public void tickOncePerClientTick() {
            if (SleeperModalChrome.isLowMotion()) {
                snapAllDigitsNow();
                return;
            }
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
            setTargetExact(target);
        }

        public void setTargetExact(double nextTarget) {
            this.target = Double.isFinite(nextTarget) ? nextTarget : 0;
            if (target < 0) {
                snapAllDigitsNow();
                return;
            }
            if (SleeperModalChrome.isLowMotion()) {
                snapAllDigitsNow();
                return;
            }
            long intVal = Math.max(0L, (long) Math.floor(this.target + 1.0e-6));
            int requiredLen = Math.max(1, Long.toString(intVal).length());
            while (this.digits.size() < requiredLen) {
                this.digits.add(new DigitRoller(this.digits.isEmpty()));
            }
            long divisor = 1L;
            for (int i = 0; i < this.digits.size(); i++) {
                if (i == 0) {
                    this.digits.get(i).setTargetExact(this.target);
                } else {
                    this.digits.get(i).setTargetExact((double) (intVal / divisor));
                }
                divisor *= 10L;
            }
        }

        public void update() {
            if (SleeperModalChrome.isLowMotion()) {
                snapAllDigitsNow();
                return;
            }
            for (int i = 0; i < this.digits.size(); i++) {
                this.digits.get(i).update();
            }
            long intVal = Math.max(0L, (long) Math.floor(this.target + 1.0e-6));
            int requiredLen = Math.max(1, Long.toString(intVal).length());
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
            return (float) this.target;
        }

        public long getTargetLong() {
            return (long) Math.floor(this.target + 1.0e-6);
        }

        public int activeDigitCount() {
            if (SleeperModalChrome.isLowMotion()) {
                snapAllDigitsNow();
            }
            long intVal = Math.max(0L, (long) Math.floor(this.target + 1.0e-6));
            int requiredLen = Math.max(1, Long.toString(intVal).length());
            return Math.max(requiredLen, this.digits.size());
        }

        public static int computePixelWidth(int coinGlyphWidth, int digitCount) {
            return Math.max(0, coinGlyphWidth) + 2 + Math.max(1, digitCount) * 7;
        }

        public int getWidth(Font font) {
            if (target < 0) return font.width(BalanceDisplayMaskApi.formatDebt(getTargetLong()));
            return computePixelWidth(font.width(COIN_GLYPH), activeDigitCount());
        }

        public float digitInterpolatedValue(int placeIndex, float delta) {
            if (SleeperModalChrome.isLowMotion()) {
                snapAllDigitsNow();
            }
            if (placeIndex < 0 || placeIndex >= this.digits.size()) {
                return 0.0f;
            }
            return this.digits.get(placeIndex).currentInterpolatedValue(delta);
        }

        public void renderFake(Font font, FakeGuiGraphics g, int rightIconX, int y, int digitColor, int iconColor, float delta) {
            if (target < 0) {
                var text = BalanceDisplayMaskApi.formatDebt(getTargetLong());
                g.drawString(font, text, rightIconX - font.width(text), y, 0xFFFF5555, true);
                return;
            }
            if (SleeperModalChrome.isLowMotion()) {
                snapAllDigitsNow();
            }
            int iconW = font.width(COIN_GLYPH);
            drawSafeString(g, font, COIN_GLYPH, rightIconX - iconW, y, iconColor, true);
            int cursorX = rightIconX - iconW - 2 - 6;
            int count = activeDigitCount();
            for (int i = 0; i < count && i < this.digits.size(); i++) {
                this.digits.get(i).renderFake(font, g, cursorX, y, digitColor, delta);
                cursorX -= 7;
            }
        }

        public void renderReal(Font font, GuiGraphics g, int rightIconX, int y, int digitColor, int iconColor, float delta) {
            if (target < 0) {
                var text = BalanceDisplayMaskApi.formatDebt(getTargetLong());
                g.drawString(font, text, rightIconX - font.width(text), y, 0xFFFF5555, true);
                return;
            }
            if (SleeperModalChrome.isLowMotion()) {
                snapAllDigitsNow();
            }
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

    private static final class NumberSanitizer {
        static double sanitizeDouble(double v) {
            return Double.isFinite(v) ? Math.max(0.0, v) : 0.0;
        }
    }

    public static final class DigitRoller {
        private static final String[] DIGITS = {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9"};
        private static final double MAX_PHASE_CONTINUOUS_TRAVEL = 40.0;
        private final boolean forceVisible;
        private double target;
        private double value;
        private double lastValue;

        public DigitRoller(boolean forceVisible) {
            this.forceVisible = forceVisible;
        }

        public void snapToTarget() {
            this.value = this.target;
            this.lastValue = this.target;
        }

        public float currentInterpolatedValue(float delta) {
            return (float) currentInterpolatedDouble(delta);
        }

        public double currentInterpolatedDouble(float delta) {
            if (SleeperModalChrome.isLowMotion()) {
                snapToTarget();
                return Math.floor(this.target + 1.0e-6);
            }
            double t = Mth.clamp(delta, 0.0f, 1.0f);
            return this.lastValue + (this.value - this.lastValue) * t;
        }

        public void setTarget(float target) {
            setTargetExact(target);
        }

        public void setTargetExact(double nextTarget) {
            this.target = NumberSanitizer.sanitizeDouble(nextTarget);
            if (SleeperModalChrome.isLowMotion()) {
                snapToTarget();
                return;
            }
            // Modulo-10 phase-preserving jump prevents multi-second blurred spinning and float ULP drift on 6+ digits (188,888)
            double diff = this.target - this.value;
            if (Math.abs(diff) > MAX_PHASE_CONTINUOUS_TRAVEL) {
                double jumpSteps = Math.floor((Math.abs(diff) - 20.0) / 10.0) * 10.0;
                if (jumpSteps > 0.0) {
                    double shift = Math.copySign(jumpSteps, diff);
                    this.value = Math.max(0.0, this.value + shift);
                    this.lastValue = Math.max(0.0, this.lastValue + shift);
                }
            }
        }

        public void update() {
            if (SleeperModalChrome.isLowMotion()) {
                snapToTarget();
                return;
            }
            this.lastValue = this.value;
            this.value = this.value + (this.target - this.value) * 0.26;
            if (Math.abs(this.value - this.target) < 0.03) {
                this.value = this.target;
            }
        }

        public boolean isSettledAtZero() {
            if (SleeperModalChrome.isLowMotion()) {
                return !this.forceVisible && this.target < 0.5;
            }
            return !this.forceVisible && this.target < 0.5 && this.value < 0.02 && this.lastValue < 0.02;
        }

        public int currentSettledDigit() {
            long exact = Math.max(0L, (long) Math.floor(currentInterpolatedDouble(1.0f) + 1.0e-6));
            return (int) Math.floorMod(exact, 10L);
        }

        public void renderFake(Font font, FakeGuiGraphics g, int x, int y, int rgb, float delta) {
            if (SleeperModalChrome.isLowMotion()) {
                snapToTarget();
                long exactInt = Math.max(0L, (long) Math.floor(this.target + 1.0e-6));
                if (exactInt <= 0L && !this.forceVisible) {
                    return;
                }
                int d0 = (int) Math.floorMod(exactInt, 10L);
                int alpha = (rgb >>> 24) == 0 ? 255 : ((rgb >>> 24) & 0xFF);
                if (alpha >= 8) {
                    int c0 = (rgb & 0x00FFFFFF) | (alpha << 24);
                    g.drawString(font, DIGITS[d0], x, y, c0, true);
                }
                return;
            }
            double v = Math.max(0.0, currentInterpolatedDouble(delta));
            long floorV = (long) Math.floor(v);
            int d0 = (int) Math.floorMod(floorV, 10L);
            int d1 = (int) Math.floorMod(floorV + 1L, 10L);
            float frac = (float) (v - floorV);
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
            if (SleeperModalChrome.isLowMotion()) {
                snapToTarget();
                long exactInt = Math.max(0L, (long) Math.floor(this.target + 1.0e-6));
                if (exactInt <= 0L && !this.forceVisible) {
                    return;
                }
                int d0 = (int) Math.floorMod(exactInt, 10L);
                int alpha = (rgb >>> 24) == 0 ? 255 : ((rgb >>> 24) & 0xFF);
                if (alpha >= 8) {
                    int c0 = (rgb & 0x00FFFFFF) | (alpha << 24);
                    g.drawString(font, DIGITS[d0], x, y, c0, true);
                }
                return;
            }
            double v = Math.max(0.0, currentInterpolatedDouble(delta));
            long floorV = (long) Math.floor(v);
            int d0 = (int) Math.floorMod(floorV, 10L);
            int d1 = (int) Math.floorMod(floorV + 1L, 10L);
            float frac = (float) (v - floorV);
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

        int brassHi = activeBrassHi();
        int brass = activeBrass();
        int brassDim = activeBrassDim();

        drawChamferPlaque(g, leftX, topY, capsuleW, capsuleH,
                activeSurfaceTop(), activeSurfaceBottom(), brassDim, brass);
        // 右侧 2px 拉丝黄铜竖向压边（与下方电报铭牌视觉垂直对齐）
        g.fill(rightEdge - 2, topY + 2, rightEdge, topY + capsuleH - 2, brass);

        int textY = topY + (capsuleH - font.lineHeight) / 2 + 1;
        int contentRight = rightEdge - padX - 1;

        if (showCoin) {
            g.enableScissor(leftX + 2, topY + 2, rightEdge - 2, topY + capsuleH - 2);
            model.renderFake(font, g, contentRight, textY, brassHi, brass, delta);
            g.disableScissor();
            contentRight -= coinW;
        }
        if (showCoin && showTokens) {
            int sepX = contentRight - 4;
            g.fill(sepX, topY + 3, sepX + 1, topY + capsuleH - 3, brassDim);
            contentRight -= dividerBlockW;
        }
        if (showTokens && tokenComp != null) {
            drawSafeString(g, font, tokenComp, contentRight - tokenW, textY, brass, true);
        }
        topRightMoneyBottomY = topY + capsuleH + 4;
    }

    @Nullable
    public static String formatMatchHeader(@Nullable String modeText, @Nullable String mapText) {
        String cleanMode = modeText == null ? "" : modeText.trim();
        String cleanMap = mapText == null ? "" : mapText.trim();
        if (!cleanMode.isEmpty() && !cleanMap.isEmpty()) {
            return cleanMode + " · " + cleanMap;
        }
        if (!cleanMode.isEmpty()) {
            return cleanMode;
        }
        if (!cleanMap.isEmpty()) {
            return cleanMap;
        }
        return null;
    }

    /**
     * 提取当前运行对局的「模式 · 地图」简标（仅在打开背包界面时展示，局内游玩 HUD 不再显示模式）。
     */
    @Nullable
    public static String resolveActiveMatchHeader(@Nullable SREGameWorldComponent gameWorldComponent) {
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()) {
            return null;
        }
        String modeText = gameWorldComponent.gameMode != null
                ? cleanPlainText(gameWorldComponent.gameMode.getName())
                : null;
        String mapText = (SREClient.areaComponent != null
                && SREClient.areaComponent.mapDisplayName != null
                && !SREClient.areaComponent.mapDisplayName.isBlank())
                ? cleanPlainText(Component.translatable(SREClient.areaComponent.mapDisplayName))
                : null;
        return formatMatchHeader(modeText, mapText);
    }

    public record TopRightPlaqueLayout(
            int leftX,
            int topY,
            int plaqueW,
            int plaqueH,
            int rightEdge,
            String fittedHeader,
            boolean showHeader
    ) {
    }

    /**
     * Pure bounding solver for {@link #renderInventoryTopRightPlaque} guaranteeing zero collision with top-center
     * {@link TimeRenderer} ({@code leftX >= guiWidth / 2 + 32}) and zero right-edge overflow ({@code rightEdge == guiWidth - 8})
     * even under 6-digit coin balances ({@code 188,888}) + game tokens + long route headers at {@code 480x270}.
     */
    public static TopRightPlaqueLayout computeInventoryTopRightPlaqueLayout(
            int guiWidth,
            @Nullable String headerText,
            int coinW,
            int tokenW,
            java.util.function.ToIntFunction<String> widthFn,
            java.util.function.BiFunction<String, Integer, String> substrFn
    ) {
        int safeCoinW = Math.max(0, coinW);
        int safeTokenW = Math.max(0, tokenW);
        boolean hasBalance = safeCoinW > 0 || safeTokenW > 0;
        int padX = 6;
        int divTokenCoinW = (safeCoinW > 0 && safeTokenW > 0) ? 7 : 0;
        int balanceBlockW = safeTokenW + divTokenCoinW + safeCoinW;

        int rightEdge = Math.max(64, guiWidth - 8);
        int minLeftX = Math.max(8, guiWidth / 2 + 32);
        int maxPlaqueW = Math.max(padX * 2 + balanceBlockW, rightEdge - minLeftX);

        String cleanHeader = headerText == null ? "" : headerText.trim();
        boolean showHeader = false;
        String fittedHeader = "";
        int headerW = 0;
        if (!cleanHeader.isEmpty()) {
            int divHeaderW = hasBalance ? 9 : 0;
            int availHeaderW = maxPlaqueW - (padX * 2 + balanceBlockW + divHeaderW);
            if (availHeaderW >= 18) {
                fittedHeader = NocturnalUiMotion.ellipsizeThreeDots(cleanHeader, availHeaderW, widthFn, substrFn);
                headerW = widthFn.applyAsInt(fittedHeader);
                showHeader = !fittedHeader.isEmpty();
            }
        }

        int divHeaderBalanceW = (showHeader && hasBalance) ? 9 : 0;
        int plaqueW = padX * 2 + headerW + divHeaderBalanceW + balanceBlockW;
        int leftX = Math.max(8, rightEdge - plaqueW);
        return new TopRightPlaqueLayout(leftX, 6, plaqueW, 15, rightEdge, fittedHeader, showHeader);
    }

    /**
     * 在右上角 {@code (guiWidth - 8, 6)} 绘制精简低对比度「票币徽章」（GuiGraphics 版兼容入口）。
     */
    public static void renderTicketCoinBadge(Font font, LocalPlayer player, GuiGraphics g,
                                             RollingBalanceModel model, boolean showCoin, int balance, float delta) {
        renderInventoryTopRightPlaque(font, player, g, null, model, showCoin, balance, delta);
    }

    /**
     * 打开背包（{@code LimitedInventoryScreen}）时在右上角 {@code (guiWidth - 8, 6)} 绘制带装饰切角底框的
     * 「模式 · 地图 | 代币 + 滚动金币」铭牌。
     */
    public static void renderInventoryTopRightPlaque(Font font, @Nullable LocalPlayer player, GuiGraphics g,
                                                     @Nullable String headerText,
                                                     @Nullable RollingBalanceModel model,
                                                     boolean showCoin, int balance, float delta) {
        boolean canRenderCoin = showCoin && model != null;
        if (canRenderCoin && model.getTarget() != balance) {
            model.setTarget(balance);
        }
        SREPlayerMinigameTaskComponent minigameTask = player != null
                ? SREPlayerMinigameTaskComponent.KEY.getNullable(player)
                : null;
        int tokens = minigameTask != null ? minigameTask.getTokens() : 0;
        boolean showTokens = tokens > 0;
        boolean hasHeader = headerText != null && !headerText.isBlank();
        boolean hasBalance = canRenderCoin || showTokens;
        if (!hasHeader && !hasBalance) {
            return;
        }

        Component tokenComp = showTokens ? Component.translatable("hud.sre.game_token", tokens) : null;
        int tokenW = tokenComp != null ? font.width(tokenComp) : 0;
        int coinW = canRenderCoin ? model.getWidth(font) : 0;
        TopRightPlaqueLayout plaqueLayout = computeInventoryTopRightPlaqueLayout(
                g.guiWidth(), headerText, coinW, tokenW, font::width, font::plainSubstrByWidth
        );
        hasHeader = plaqueLayout.showHeader();
        headerText = plaqueLayout.fittedHeader();
        int padX = 6;
        int divTokenCoinW = (canRenderCoin && showTokens) ? 7 : 0;
        int plaqueH = plaqueLayout.plaqueH();
        int plaqueW = plaqueLayout.plaqueW();
        int rightEdge = plaqueLayout.rightEdge();
        int topY = plaqueLayout.topY();
        int leftX = plaqueLayout.leftX();

        float blend = emergencyBlackoutBlend;
        int invTop = blend <= 0.001f ? 0xB4121D31 : lerpColor(0xB4121D31, EMERGENCY_SURFACE_TOP, blend);
        int invBot = blend <= 0.001f ? 0xC8090F1C : lerpColor(0xC8090F1C, EMERGENCY_SURFACE_BOTTOM, blend);
        int invBorder = withFixedAlpha(activeBrassDim(), 0x96);
        int invCorner = withFixedAlpha(activeBrass(), 0x55);
        int invDivider = withFixedAlpha(activeBrassDim(), 0x48);
        int coinDigitCol = blend <= 0.001f
                ? STATUS_STRIP_COIN_DIGIT
                : lerpColor(STATUS_STRIP_COIN_DIGIT, EMERGENCY_BRONZE_HI, 0.55f * blend);

        drawChamferPlaque(g, leftX, topY, plaqueW, plaqueH,
                invTop, invBot, invBorder, invCorner);

        int textY = topY + (plaqueH - font.lineHeight) / 2;
        if (hasHeader) {
            g.drawString(font, headerText, leftX + padX, textY, STATUS_STRIP_MODE_TEXT, true);
        }

        int rightCursor = rightEdge - padX;
        if (canRenderCoin) {
            g.enableScissor(leftX + 2, topY + 1, rightEdge - 2, topY + plaqueH - 1);
            model.renderReal(font, g, rightCursor, textY, coinDigitCol, 0xFFFFFFFF, delta);
            g.disableScissor();
            rightCursor -= coinW;
        }
        if (canRenderCoin && showTokens) {
            int sepX = rightCursor - 4;
            g.fill(sepX, topY + 3, sepX + 1, topY + plaqueH - 3, invDivider);
            rightCursor -= divTokenCoinW;
        }
        if (showTokens && tokenComp != null) {
            g.drawString(font, tokenComp, rightCursor - tokenW, textY, coinDigitCol, true);
            rightCursor -= tokenW;
        }
        if (hasHeader && hasBalance) {
            int sepX = rightCursor - 5;
            g.fill(sepX, topY + 3, sepX + 1, topY + plaqueH - 3, invDivider);
        }
    }

    /**
     * 对局游玩过程中（{@code client.screen == null}）在右上角 {@code (guiWidth - 8, 6)} 绘制无装饰底框的纯净金币与按键提示 HUD：
     * <ul>
     *   <li>仅显示金币（及大于 0 的小游戏代币），不显示对局模式/地图名称，也不绘制任何切角装饰底框；</li>
     *   <li>高优警示与默认展开的快捷键提示均以无整体底框的右对齐阴影文字 + 动态自适应宽度键帽微章排布于金币下方。</li>
     * </ul>
     *
     * @return 区域底部 {@code Y + 4}（供 {@code StatusEffectRenderer} 紧随其下渲染；若无内容返回 {@code 0}）
     */
    public static int renderUnifiedTopRightStatusStrip(FakeGuiGraphics g, Font font, int topY,
                                                       @Nullable String headerText,
                                                       List<TelegraphEntry> alertRows,
                                                       List<TelegraphEntry> gameplayRows,
                                                       List<String> metaRows,
                                                       boolean expanded,
                                                       @Nullable String foldKeyHint) {
        List<TelegraphEntry> metaEntries;
        if (metaRows == null || metaRows.isEmpty()) {
            metaEntries = List.of();
        } else {
            metaEntries = new ArrayList<>(metaRows.size());
            for (int i = 0; i < metaRows.size(); i++) {
                String m = metaRows.get(i);
                if (m != null && !m.isBlank()) {
                    metaEntries.add(new TelegraphEntry(m, 0, false, null));
                }
            }
        }
        TelegraphEntry collapsedEntry = (foldKeyHint != null && !foldKeyHint.isBlank())
                ? new TelegraphEntry(foldKeyHint, 0, false, null)
                : null;
        return renderUnifiedTopRightStatusStripEntries(
                g, font, topY, headerText, alertRows, gameplayRows, metaEntries, expanded, collapsedEntry);
    }

    /**
     * 支持结构化多字符自适应键帽微章（{@link KeyPromptParts}）的右上角游玩态 HUD 入口（严格不调用 {@code drawChamferPlaque}）。
     */
    public static int renderUnifiedTopRightStatusStripEntries(FakeGuiGraphics g, Font font, int topY,
                                                              @Nullable String headerText,
                                                              List<TelegraphEntry> alertRows,
                                                              List<TelegraphEntry> gameplayRows,
                                                              List<TelegraphEntry> metaRows,
                                                              boolean expanded,
                                                              @Nullable TelegraphEntry collapsedHintEntry) {
        boolean showCoin = stagedHudBalanceActive && stagedShowCoin && stagedHudModel != null;
        boolean showTokens = stagedHudBalanceActive && stagedGameTokens > 0;
        boolean hasAlerts = alertRows != null && !alertRows.isEmpty();
        boolean hasGameplay = expanded && gameplayRows != null && !gameplayRows.isEmpty();
        boolean hasMeta = expanded && metaRows != null && !metaRows.isEmpty();
        boolean hasCollapsedHint = !expanded && collapsedHintEntry != null && !collapsedHintEntry.text().isBlank();

        boolean hasTopRow = showCoin || showTokens;
        int subRowCount = (hasAlerts ? alertRows.size() : 0)
                + (hasGameplay ? gameplayRows.size() : 0)
                + (hasMeta ? metaRows.size() : 0)
                + (hasCollapsedHint ? 1 : 0);

        if (!hasTopRow && subRowCount == 0) {
            topRightMoneyBottomY = topY;
            return 0;
        }

        final int topBarH = 15;
        final int rowH = font.lineHeight + 4;
        final int rightEdge = g.guiWidth() - 8;
        int curY = topY;
        int coinDigitTint = emergencyBlackoutBlend <= 0.001f
                ? BRASS_HI
                : lerpColor(BRASS_HI, EMERGENCY_BRONZE_HI, 0.55f * emergencyBlackoutBlend);

        // 1) 游玩态顶行：无装饰底框、无模式文字、无 [H] 微标，仅纯净展示金币（及小游戏代币）
        if (hasTopRow) {
            int topTextY = topY + (topBarH - font.lineHeight) / 2;
            int rightCursor = rightEdge;

            if (showCoin && stagedHudModel != null) {
                int coinW = stagedHudModel.getWidth(font);
                g.enableScissor(Math.max(0, rightCursor - coinW - 4), topY + 1, rightEdge + 2, topY + topBarH - 1);
                stagedHudModel.renderFake(font, g, rightCursor, topTextY,
                        coinDigitTint, 0xFFFFFFFF, stagedCoinDelta);
                g.disableScissor();
                rightCursor -= coinW;
            }
            if (showCoin && showTokens) {
                rightCursor -= 6;
            }
            if (showTokens) {
                Component tokenComp = Component.translatable("hud.sre.game_token", stagedGameTokens);
                int tokenW = font.width(tokenComp);
                drawSafeString(g, font, tokenComp, rightCursor - tokenW, topTextY, coinDigitTint, true);
            }
            curY += topBarH;
        }

        if (hasTopRow && subRowCount > 0) {
            curY += 2;
        }

        // 2) 高优警示与激活态微签（无装饰底框，右对齐带阴影文字）
        if (hasAlerts) {
            for (int i = 0; i < alertRows.size(); i++) {
                TelegraphEntry alert = alertRows.get(i);
                int pillText;
                if (alert.alertLevel() >= 2) {
                    pillText = STATE_DANGER_TEXT;
                } else if (alert.positiveState()) {
                    pillText = STATE_SAFE;
                } else {
                    pillText = STATE_WARN;
                }
                drawRightAlignedPromptRow(g, font, rightEdge, curY, alert, pillText, false);
                curY += rowH;
            }
        }

        // 3) H 展开态：快捷键操作提示行（自适应宽度键帽胶囊 width(keyText) + 6，左侧 4px 净距零重叠）
        if (hasGameplay) {
            for (int i = 0; i < gameplayRows.size(); i++) {
                TelegraphEntry gp = gameplayRows.get(i);
                int col = gp.positiveState() ? STATE_SAFE : TEXT_SECONDARY;
                drawRightAlignedPromptRow(g, font, rightEdge, curY, gp, col, false);
                curY += rowH;
            }
        }

        // 4) H 展开态：精简元信息（语音键、按 [H] 收起提示；自适应键帽宽度）
        if (hasMeta) {
            for (int i = 0; i < metaRows.size(); i++) {
                TelegraphEntry meta = metaRows.get(i);
                drawRightAlignedPromptRow(g, font, rightEdge, curY, meta, TEXT_MUTED, true);
                curY += rowH;
            }
        }

        // 5) H 折叠态：展开提示行（如「按下 [H] 展开帮助信息」）
        if (hasCollapsedHint && collapsedHintEntry != null) {
            drawRightAlignedPromptRow(g, font, rightEdge, curY, collapsedHintEntry, TEXT_MUTED, true);
            curY += rowH;
        }

        int nextEffectStartY = curY + 4;
        topRightMoneyBottomY = nextEffectStartY;
        return nextEffectStartY;
    }

    private static void drawRightAlignedPromptRow(FakeGuiGraphics g, Font font, int rightEdge, int textY,
                                                  TelegraphEntry entry, int labelColor, boolean muted) {
        int minLeftX = Math.max(8, g.guiWidth() / 2 - 2);
        int maxRowW = Math.max(72, rightEdge - minLeftX);
        KeyPromptParts parts = entry.keyPrompt();
        if (parts == null || parts.keyText().isEmpty()) {
            String fit = NocturnalUiMotion.ellipsizeThreeDots(entry.text(), maxRowW, font::width, font::plainSubstrByWidth);
            int w = font.width(fit);
            drawSafeString(g, font, fit, rightEdge - w, textY, labelColor, true);
            return;
        }
        int pillW = font.width(parts.keyText()) + KEYCAP_PILL_PADDING;
        int suffixBlockW = parts.suffix().isEmpty() ? 0 : (KEYCAP_LABEL_GAP + font.width(parts.suffix()));
        int maxPrefixW = Math.max(24, maxRowW - pillW - suffixBlockW - KEYCAP_LABEL_GAP);
        String fitPrefix = parts.prefix().isEmpty()
                ? ""
                : NocturnalUiMotion.ellipsizeThreeDots(parts.prefix(), maxPrefixW, font::width, font::plainSubstrByWidth);
        KeyPromptLayout layout = computeRightAlignedKeyPromptLayout(
                rightEdge, fitPrefix, parts.keyText(), parts.suffix(), font::width);
        if (!fitPrefix.isEmpty()) {
            drawSafeString(g, font, fitPrefix, layout.prefixX(), textY, labelColor, true);
        }
        drawInlineKeycapBadge(g, font, layout.pillX(), textY - 1, layout.pillW(), font.lineHeight + 2,
                parts.keyText(), layout.keyTextX(), textY, muted);
        if (!parts.suffix().isEmpty()) {
            drawSafeString(g, font, parts.suffix(), layout.suffixX(), textY, labelColor, true);
        }
    }

    /**
     * 使用纯 {@code fill} + {@code drawSafeString} 绘制自适应宽度 1px 切角键帽微章（宽 = {@code font.width(keyText) + 6}）。
     */
    private static void drawInlineKeycapBadge(FakeGuiGraphics g, Font font,
                                              int pillX, int pillY, int pillW, int pillH,
                                              String keyText, int keyTextX, int keyTextY, boolean muted) {
        if (pillW <= 4 || pillH <= 4) {
            return;
        }
        int x1 = pillX + pillW;
        int y1 = pillY + pillH;
        int bgCol = muted ? 0x72070B15 : 0x9409101E;
        int rimTop = withFixedAlpha(activeBrass(), muted ? 0x5E : 0x9A);
        int rimBot = withFixedAlpha(activeBrassDim(), muted ? 0x52 : 0x86);
        int keyCol = muted
                ? STATUS_STRIP_MODE_TEXT
                : lerpColor(TEXT_PRIMARY, activeBrassHi(), 0.45f);

        // 1px 切角键帽内凹底衬
        g.fill(pillX + 1, pillY + 1, x1 - 1, y1 - 1, bgCol);
        // 1px 切角古铜外缘
        g.fill(pillX + 1, pillY, x1 - 1, pillY + 1, rimTop);
        g.fill(pillX + 1, y1 - 1, x1 - 1, y1, rimBot);
        g.fill(pillX, pillY + 1, pillX + 1, y1 - 1, rimBot);
        g.fill(x1 - 1, pillY + 1, x1, y1 - 1, rimBot);

        drawSafeString(g, font, keyText, keyTextX, keyTextY, keyCol, true);
    }

    // ==================== 7. 区域 B2：右上角「列车长折叠电报信息卡」 ====================

    public record TelegraphEntry(
            String text,
            int alertLevel,
            boolean positiveState,
            @Nullable KeyPromptParts keyPrompt) {
        public TelegraphEntry(String text, int alertLevel, boolean positiveState) {
            this(text, alertLevel, positiveState, null);
        }
    }

    private static int measureTelegraphEntryWidth(Font font, TelegraphEntry entry) {
        KeyPromptParts parts = entry.keyPrompt();
        if (parts == null || parts.keyText().isEmpty()) {
            return font.width(entry.text());
        }
        KeyPromptLayout layout = computeRightAlignedKeyPromptLayout(
                0, parts.prefix(), parts.keyText(), parts.suffix(), font::width);
        int leftMost = layout.prefixW() > 0 ? layout.prefixX() : layout.pillX();
        return Math.max(font.width(entry.text()), -leftMost);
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
        final int rowH = font.lineHeight + 4;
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
                maxContentW = Math.max(maxContentW, measureTelegraphEntryWidth(font, gameplayRows.get(i)));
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

        int brass = activeBrass();
        int brassDim = activeBrassDim();

        drawChamferPlaque(g, cardX, startY, cardW, cardH,
                activeSurfaceSubTop(), activeSurfaceSubBottom(),
                withFixedAlpha(brassDim, 0xCC), withFixedAlpha(brass, 0x99));

        // 左侧 2px 古董拉丝黄铜竖向装饰边条（与 UnifiedSkillHud 视觉同源）
        g.fill(cardX + 2, startY + 3, cardX + 2 + accentW, startY + cardH - 3, brass);

        int textLeft = cardX + 2 + accentW + padX - 1;
        int contentRight = rightEdge - padX;
        int curY = startY + padY;

        // 1) 核心对局标题行（如「谋杀模式 · 东方快车」；按 H 折叠态收拢为仅剩此单行紧凑胶囊）
        if (hasHeader || foldBadge != null || hasCollapsedAlertDot) {
            if (hasHeader) {
                drawMicroDiamond(g, textLeft + 1, curY + font.lineHeight / 2, brass);
                drawSafeString(g, font, headerText, textLeft + 6, curY, TEXT_PRIMARY, true);
            }
            int rightCursor = contentRight;
            if (foldBadge != null) {
                int bw = font.width(foldBadge);
                drawSafeString(g, font, foldBadge, rightCursor - bw, curY, TEXT_MUTED, false);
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
            drawSafeString(g, font, alert.text(), textLeft + 4, curY, pillText, true);
            curY += rowH;
        }

        // 3) 局内动态操作/透视状态行（展开态可见，支持多字符自适应键帽胶囊）
        if (hasGameplay) {
            for (int i = 0; i < gameplayRows.size(); i++) {
                TelegraphEntry gp = gameplayRows.get(i);
                int col = gp.positiveState() ? STATE_SAFE : TEXT_SECONDARY;
                KeyPromptParts parts = gp.keyPrompt();
                if (parts != null && !parts.keyText().isEmpty() && parts.suffix().isEmpty()) {
                    if (!parts.prefix().isEmpty()) {
                        drawSafeString(g, font, parts.prefix(), textLeft, curY, col, true);
                    }
                    int keyW = font.width(parts.keyText());
                    int pillW = keyW + KEYCAP_PILL_PADDING;
                    int pillX = contentRight - pillW;
                    drawInlineKeycapBadge(g, font, pillX, curY - 1, pillW, font.lineHeight + 2,
                            parts.keyText(), pillX + (pillW - keyW) / 2, curY, false);
                } else {
                    drawSafeString(g, font, gp.text(), textLeft, curY, col, true);
                }
                curY += rowH;
            }
        }

        // 4) 1px 暗铜水平分隔线 + 低干扰元信息角标（语音按键、折叠提示、作者署名）
        if (hasMeta) {
            if (showDivider) {
                int divY = curY + 1;
                g.fill(textLeft, divY, contentRight, divY + 1, withFixedAlpha(brassDim, 0x66));
                curY += dividerExtraH;
            }
            for (int i = 0; i < metaRows.size(); i++) {
                drawSafeString(g, font, metaRows.get(i), textLeft, curY, TEXT_MUTED, false);
                curY += rowH;
            }
        }

        return startY + cardH + 2;
    }

    // ==================== 8. 区域 C：底部「Art Deco 黄铜蒸汽压力刻度尺」（StaminaDefaultRenderer） ====================

    /**
     * 在 {@code (centerX, centerY)} 绘制 124×5px 黄铜镶边蒸汽压力刻度槽及左侧状态徽记（非力竭默认重载）。
     */
    public static void drawBrassStaminaGauge(GuiGraphics g, int centerX, int centerY,
                                             float progress, boolean isChargingWeapon,
                                             boolean fullChargePulse, float pulsePhase01,
                                             @Nullable ResourceLocation staminaSprite) {
        drawBrassStaminaGauge(g, centerX, centerY, progress, isChargingWeapon,
                fullChargePulse, pulsePhase01, staminaSprite, false);
    }

    /**
     * 在 {@code (centerX, centerY)} 绘制 124×5px 黄铜镶边蒸汽压力刻度槽及左侧状态徽记。
     *
     * <p>视觉与 20% 力竭滞回机制严格对齐：
     * <ul>
     *   <li>武器蓄力态：完全不绘制体力刻度与区间底纹；</li>
     *   <li>正常体力态：绝不用实心竖线贯穿填充条，仅在空槽底景与外框边缘点缀克制刻痕，低体力平滑过渡至琥珀预警色；</li>
     *   <li>力竭锁定态（{@code staminaExhausted == true}）：最左侧 0–20% 解锁区间铺暗绯红底槽并点亮前方 20% 解锁门槛线，
     *       提示需恢复跨过第一格才可重新起跑，恢复越线后立即解除。</li>
     * </ul>
     */
    public static void drawBrassStaminaGauge(GuiGraphics g, int centerX, int centerY,
                                             float progress, boolean isChargingWeapon,
                                             boolean fullChargePulse, float pulsePhase01,
                                             @Nullable ResourceLocation staminaSprite,
                                             boolean staminaExhausted) {
        final int outerW = 124;
        final int outerH = 5;
        final int innerW = 122;
        final int x = centerX - outerW / 2;
        final int y = centerY - outerH / 2;
        final int x1 = x + outerW;
        final int y1 = y + outerH;
        final float clamped = Mth.clamp(progress, 0.0f, 1.0f);
        final boolean exhausted = !isChargingWeapon && staminaExhausted;
        final float thresholdRatio = StaminaExhaustionRules.EXHAUSTION_RECOVERY_RATIO;
        final int tick20Offset = Math.round(innerW * thresholdRatio);
        final int tick20X = x + 1 + tick20Offset;

        int brassHi = activeBrassHi();
        int brass = activeBrass();
        int brassDim = activeBrassDim();
        int brassDark = activeBrassDark();

        float exhaustPulse = 0.0f;
        if (exhausted) {
            exhaustPulse = SleeperModalChrome.isLowMotion()
                    ? 0.55f
                    : (0.45f + 0.55f * (0.5f - 0.5f * Mth.cos(((Util.getMillis() % 960L) / 960.0f) * Mth.TWO_PI)));
        }

        // 计算边框色与双层填充色
        int borderCol;
        int fillBodyCol;
        int fillHiCol;

        if (isChargingWeapon) {
            if (fullChargePulse) {
                borderCol = lerpColor(brassHi, STATE_DANGER, pulsePhase01);
                fillBodyCol = lerpColor(brassHi, STATE_DANGER, pulsePhase01);
                fillHiCol = lerpColor(0xFFFFFFFF, STATE_DANGER_TEXT, pulsePhase01 * 0.65f);
            } else {
                borderCol = lerpColor(brassDim, brassHi, clamped);
                fillBodyCol = lerpColor(brass, STATE_WARN, clamped * 0.6f);
                fillHiCol = brassHi;
            }
        } else if (exhausted) {
            borderCol = lerpColor(brassDim, STATE_DANGER, 0.45f + 0.35f * exhaustPulse);
            float recoveryProgress = Mth.clamp(clamped / thresholdRatio, 0.0f, 1.0f);
            fillBodyCol = lerpColor(STATE_DANGER, STATE_WARN, recoveryProgress * 0.25f);
            fillHiCol = lerpColor(STATE_DANGER_TEXT, brassHi, recoveryProgress * 0.25f);
        } else {
            borderCol = brassDim;
            if (clamped < thresholdRatio) {
                float t = Mth.clamp(clamped / thresholdRatio, 0.0f, 1.0f);
                fillBodyCol = lerpColor(STATE_WARN, brass, t);
                fillHiCol = lerpColor(STATE_DANGER_TEXT, brassHi, t);
            } else {
                fillBodyCol = brass;
                fillHiCol = brassHi;
            }
        }

        // 满蓄力或高蓄力时的柔和外缘暖辉光
        if (isChargingWeapon && clamped > 0.35f) {
            int glowAlpha = fullChargePulse ? Math.round(55 + 45 * (1.0f - pulsePhase01)) : Math.round(32 * clamped);
            g.fill(x - 1, y - 1, x1 + 1, y1 + 1, withFixedAlpha(borderCol, glowAlpha));
        }

        int cornerTick = activeEmergencyCornerAccent();
        boolean hasEmergencyRivet = (cornerTick >>> 24) >= 8;

        // 左右两端 2×3px 阶梯黄铜封口端头 + 中心 1x1 嵌入式精密铆钉（停电态转为应急绯红/猎手青银，力竭态同步警示）
        int capCol = (isChargingWeapon || exhausted) ? borderCol : brass;
        int endCapRivetCol = hasEmergencyRivet ? cornerTick : (exhausted ? STATE_DANGER_TEXT : brassHi);
        g.fill(x - 2, y + 1, x, y1 - 1, capCol);
        g.fill(x - 1, y + 2, x, y + 3, endCapRivetCol);
        g.fill(x1, y + 1, x1 + 2, y1 - 1, capCol);
        g.fill(x1, y + 2, x1 + 1, y + 3, endCapRivetCol);

        // 1px 拉丝黄铜外框 + 0xD0080D1A 深色凹槽底
        g.fill(x, y, x1, y + 1, borderCol);
        g.fill(x, y1 - 1, x1, y1, borderCol);
        g.fill(x, y + 1, x + 1, y1 - 1, borderCol);
        g.fill(x1 - 1, y + 1, x1, y1 - 1, borderCol);
        g.fill(x + 1, y + 1, x + 1 + innerW, y1 - 1, GROOVE_BG);

        // 非蓄力态空槽背景层：绘制在填充条之前，绝不贯穿或切断已填充的亮金体力条
        if (!isChargingWeapon) {
            if (exhausted) {
                int zoneBg = withFixedAlpha(STATE_DANGER_BG, Math.round(115 + 75 * exhaustPulse));
                g.fill(x + 1, y + 1, tick20X, y1 - 1, zoneBg);
                g.fill(x + 1, y + 1, tick20X, y + 2, withFixedAlpha(STATE_DANGER, Math.round(55 + 45 * exhaustPulse)));
            } else {
                g.fill(x + 1, y + 1, tick20X, y1 - 1, withFixedAlpha(STATE_DANGER_BG, 0x38));
                g.fill(tick20X, y + 1, tick20X + 1, y1 - 1, withFixedAlpha(brassDim, 0x55));
            }
            int tick50X = x + 1 + innerW / 2;
            int tick80X = x + 1 + Math.round(innerW * 0.80f);
            int subTickCol = withFixedAlpha(brassDark, 0x55);
            g.fill(tick50X, y + 1, tick50X + 1, y + 2, subTickCol);
            g.fill(tick80X, y + 1, tick80X + 1, y + 2, subTickCol);
        }

        // 填充进度条（上沿 1px 高光条 + 主体 2px 暖金/珊瑚绯红填充，右端亮边点缀）
        int fillW = Math.round(innerW * clamped);
        if (fillW > 0) {
            int fx0 = x + 1;
            int fx1 = fx0 + fillW;
            g.fill(fx0, y + 1, fx1, y + 2, fillHiCol);
            g.fill(fx0, y + 2, fx1, y1 - 1, fillBodyCol);
            if (fillW >= 2 && !fullChargePulse) {
                g.fill(fx1 - 1, y + 1, fx1, y1 - 1, exhausted ? STATE_DANGER_TEXT : brassHi);
            }
        }

        // 20% 力竭解锁门槛标记：常态仅在外框上下 1px 留克制刻痕不贯穿内槽；力竭锁定态高亮解锁线（且仅绘于未填充前沿）
        if (!isChargingWeapon) {
            if (exhausted) {
                int gateBorderCol = lerpColor(STATE_DANGER, STATE_DANGER_TEXT, exhaustPulse);
                g.fill(tick20X, y, tick20X + 1, y + 1, gateBorderCol);
                g.fill(tick20X, y1 - 1, tick20X + 1, y1, gateBorderCol);
                if (fillW < tick20Offset) {
                    int gateInnerCol = lerpColor(STATE_DANGER, 0xFFFFFFFF, 0.30f + 0.45f * exhaustPulse);
                    g.fill(tick20X, y + 1, tick20X + 1, y1 - 1, gateInnerCol);
                }
            } else {
                int bezelNotchCol = withFixedAlpha(brassDark, 0xAA);
                g.fill(tick20X, y, tick20X + 1, y + 1, bezelNotchCol);
                g.fill(tick20X, y1 - 1, tick20X + 1, y1, bezelNotchCol);
            }
        }

        // [R06-D4] 停电应急嵌入式平齐轨道铆钉（2x1 内收平齐贴合上下水平轨，绝不凸出端头外侧）
        if (hasEmergencyRivet) {
            int railRivet = withAlpha(cornerTick, 0.88f);
            g.fill(x + 2, y, x + 4, y + 1, railRivet);
            g.fill(x1 - 4, y, x1 - 2, y + 1, railRivet);
            g.fill(x + 2, y1 - 1, x + 4, y1, railRivet);
            g.fill(x1 - 4, y1 - 1, x1 - 2, y1, railRivet);
        }

        // Act 3 镇流器复电 2700K 暖金金属流光扫掠
        if (isReignitionSheenActive()) {
            drawBorderReignitionSheenReal(g, x, x1, y, y1 - 1, x, x1 - 1, y + 1, y1 - 1);
        }

        // 左侧徽记位：非蓄力时配暗金托盘渲染 STAMINA_ICON（力竭态边框切绯红警示）；蓄力时绘制程序化黄铜菱形蓄力准星
        int iconSize = 9;
        int iconX = x - 5 - iconSize;
        int iconY = centerY - iconSize / 2;
        int icx = iconX + iconSize / 2;
        int icy = iconY + iconSize / 2;

        if (!isChargingWeapon) {
            int plaqueBorder = exhausted
                    ? lerpColor(brassDark, STATE_DANGER, 0.70f + 0.30f * exhaustPulse)
                    : brassDark;
            drawChamferPlaque(g, iconX - 1, iconY - 1, iconSize + 2, iconSize + 2,
                    activeSurfaceSubTop(), activeSurfaceSubBottom(), plaqueBorder, 0);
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
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, activeSurfaceBottom());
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
            int core = fullPulse ? coreColor : lerpColor(activeBrass(), activeBrassHi(), charge01);
            drawMicroDiamond(g, cx, cy, core);
        } else {
            g.fill(cx, cy, cx + 1, cy + 1, activeBrassDim());
        }
    }

    // ==================== 9. 区域 D：底部常驻快捷栏「暗摩洛哥皮革 + 双层拉丝黄铜底座」 ====================

    /**
     * 在原版标准快捷栏坐标 {@code (x = guiWidth/2 - 91, y = guiHeight - 22, 182×22)} 绘制暗皮革双层黄铜底座。
     * 9 个 18×18 凹槽中心严格对齐原版物品坐标 {@code (x + 3 + i * 20, y + 3)} 与 {@code HotbarCooldownRenderer}。
     */
    @SuppressWarnings("deprecation")
    public static void renderTrainHotbar(GuiGraphics g, Font font, int x, int y, int width, int height,
                                         @Nullable LocalPlayer player) {
        // Keep vanilla's GUI buffer and draw order, but don't flush each rectangle separately.
        g.drawManaged(() -> drawHotbar(g, font, x, y, width, height, player));
    }

    private static void drawHotbar(GuiGraphics g, Font font, int x, int y, int width, int height,
                                   @Nullable LocalPlayer player) {
        int x1 = x + width;
        int y1 = y + height;
        int selected = player != null ? player.getInventory().selected : -1;

        int surfTop = activeSurfaceTop();
        int surfBot = activeSurfaceBottom();
        int brassHi = activeBrassHi();
        int brass = activeBrass();
        int brassDim = activeBrassDim();
        int brassDark = activeBrassDark();

        // 外围环境暗影托底
        g.fill(x - 1, y + 2, x1 + 1, y1, 0x38000000);

        // 182×22 切角暗摩洛哥皮革主底板
        g.fill(x + 2, y, x1 - 2, y + 1, surfTop);
        g.fill(x + 1, y + 1, x1 - 1, y + 2, surfTop);
        g.fillGradient(x, y + 2, x1, y1 - 2, surfTop, surfBot);
        g.fill(x + 1, y1 - 2, x1 - 1, y1 - 1, surfBot);
        g.fill(x + 2, y1 - 1, x1 - 2, y1, surfBot);

        // 外层 BRASS_DIM 切角框（顶沿微受暖金高光）+ 内层双线微弱铜辉
        g.fill(x + 2, y, x1 - 2, y + 1, brass);
        g.fill(x + 2, y1 - 1, x1 - 2, y1, brassDim);
        g.fill(x, y + 2, x + 1, y1 - 2, brassDim);
        g.fill(x1 - 1, y + 2, x1, y1 - 2, brassDim);
        g.fill(x + 1, y + 1, x + 2, y + 2, brass);
        g.fill(x1 - 2, y + 1, x1 - 1, y + 2, brass);
        g.fill(x + 1, y1 - 2, x + 2, y1 - 1, brassDim);
        g.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, brassDim);
        // 内层双线暗金细压线
        g.fill(x + 2, y + 1, x1 - 2, y + 2, withFixedAlpha(brassHi, 0x44));
        g.fill(x + 2, y1 - 2, x1 - 2, y1 - 1, withFixedAlpha(brassDark, 0x55));

        int cornerTick = activeEmergencyCornerAccent();
        boolean hasEmergencyRivet = (cornerTick >>> 24) >= 8;
        int earRivetCol = hasEmergencyRivet ? cornerTick : brassHi;

        // 左右两侧铸造黄铜包角耳扣与中心嵌入式铆钉修饰
        g.fill(x - 2, y + 6, x, y1 - 6, brassDim);
        g.fill(x - 1, y + 7, x, y1 - 7, brass);
        g.fill(x - 1, y + height / 2 - 1, x, y + height / 2 + 1, earRivetCol);

        g.fill(x1, y + 6, x1 + 2, y1 - 6, brassDim);
        g.fill(x1, y + 7, x1 + 1, y1 - 7, brass);
        g.fill(x1, y + height / 2 - 1, x1 + 1, y + height / 2 + 1, earRivetCol);

        // [R06-D4] 四角平齐嵌入式铆钉（紧贴上下水平轨与斜面顶点，零外凸悬空）
        if (hasEmergencyRivet) {
            g.fill(x + 2, y, x + 4, y + 1, cornerTick);
            g.fill(x + 1, y + 1, x + 2, y + 2, cornerTick);

            g.fill(x1 - 4, y, x1 - 2, y + 1, cornerTick);
            g.fill(x1 - 2, y + 1, x1 - 1, y + 2, cornerTick);

            g.fill(x + 2, y1 - 1, x + 4, y1, cornerTick);
            g.fill(x + 1, y1 - 2, x + 2, y1 - 1, cornerTick);

            g.fill(x1 - 4, y1 - 1, x1 - 2, y1, cornerTick);
            g.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, cornerTick);
        } else {
            g.fill(x + 2, y, x + 6, y + 1, brassHi);
            g.fill(x1 - 6, y, x1 - 2, y + 1, brassHi);
        }

        // Act 3 镇流器复电 2700K 暖金金属流光扫掠
        if (isReignitionSheenActive() && width >= 12) {
            drawBorderReignitionSheenReal(g, x + 2, x1 - 2, y, y1 - 1, x, x1 - 1, y + 2, y1 - 2);
        }

        int stitchCol = withFixedAlpha(brassDark, 0x55);
        int idleEdgeTop = withFixedAlpha(brassDark, 0xAA);
        int idleEdgeBot = withFixedAlpha(brassDim, 0x88);

        // 9 个 18×18 内凹物品槽（严格包裹 x + 3 + i * 20, y + 3 的 16×16 物品）
        for (int i = 0; i < 9; i++) {
            int sx = x + 2 + i * 20;
            int sy = y + 2;
            int sx1 = sx + 18;
            int sy1 = sy + 18;
            boolean sel = (i == selected);

            // 槽间 2px 皮革立柱中央的暗铜车缝竖线
            if (i > 0) {
                g.fill(sx - 1, y + 4, sx, y1 - 4, stitchCol);
            }

            // 深色内凹槽底 + 顶部内凹阴影 + 1px 暗铜槽缘
            g.fillGradient(sx, sy, sx1, sy1, SLOT_WELL_TOP, SLOT_WELL_BOTTOM);
            g.fill(sx + 1, sy + 1, sx1 - 1, sy + 2, 0x6E000000);
            g.fill(sx + 1, sy + 2, sx1 - 1, sy + 3, 0x26000000);

            int slotEdgeTop = sel ? brass : idleEdgeTop;
            int slotEdgeBot = sel ? brass : idleEdgeBot;
            g.fill(sx, sy, sx1, sy + 1, slotEdgeTop);
            g.fill(sx, sy1 - 1, sx1, sy1, slotEdgeBot);
            g.fill(sx, sy + 1, sx + 1, sy1 - 1, slotEdgeTop);
            g.fill(sx1 - 1, sy + 1, sx1, sy1 - 1, slotEdgeBot);
        }

        // Keep the nine labels together. Switching from GUI quads to the font atlas
        // between slots can end the shared buffer even inside drawManaged.
        if (font != null) {
            int selectedInk = withFixedAlpha(brassHi, 0xCC);
            int idleInk = withFixedAlpha(brassDim, 0x8C);
            g.pose().pushPose();
            try {
                g.pose().translate(x + 3.5f, y + 3.5f, 0.0f);
                g.pose().scale(0.5f, 0.5f, 1.0f);
                for (int i = 0; i < 9; i++) {
                    g.drawString(font, HOTBAR_LABELS[i], i * 40, 0, i == selected ? selectedInk : idleInk, false);
                }
            } finally {
                g.pose().popPose();
            }
        }
    }

    /**
     * 在原版选中框坐标 {@code (selX = hotbarX - 1 + selected * 20, selY = hotbarY - 1, 24×23)}
     * 绘制双层高光拉丝黄铜选中框、柔和呼吸暖金光晕与上下对称 3×2px 黄铜定位卡扣。
     */
    @SuppressWarnings("deprecation")
    public static void renderTrainHotbarSelection(GuiGraphics g, int selX, int selY, int width, int height) {
        // The selection has its own vanilla draw point, after the hotbar and before the items.
        g.drawManaged(() -> drawHotbarSelection(g, selX, selY));
    }

    private static void drawHotbarSelection(GuiGraphics g, int selX, int selY) {
        // selX + 3, selY + 3 精确对应当前选中槽的 18×18 外框左上角
        int sx = selX + 3;
        int sy = selY + 3;
        int sx1 = sx + 18;
        int sy1 = sy + 18;

        float breathe = SleeperModalChrome.isLowMotion()
                ? 1.0f
                : (0.78f + 0.22f * Mth.sin((Util.getMillis() % 2400L) / 2400.0f * Mth.TWO_PI));

        float blend = emergencyBlackoutBlend;
        int selHi = activeSelectionBrassHi();
        int selMid = activeSelectionBrass();
        float haloAttenuation = 1.0f - 0.62f * blend;

        // 外围柔和暖金微光晕 + 槽内暖光提亮（停电态显著收敛光晕，杜绝如小灯泡般泛白）
        int outerHalo = withFixedAlpha(selHi, Math.round(46 * breathe * haloAttenuation));
        if ((outerHalo >>> 24) >= 2) {
            g.fill(sx - 2, sy - 1, sx1 + 2, sy1 + 1, outerHalo);
            g.fill(sx - 1, sy - 2, sx1 + 1, sy - 1, outerHalo);
            g.fill(sx - 1, sy1 + 1, sx1 + 1, sy1 + 2, outerHalo);
        }
        int innerTopGlow = withFixedAlpha(selHi, Math.round(32 * breathe * haloAttenuation));
        int innerBotGlow = withFixedAlpha(selMid, Math.round(14 * breathe * haloAttenuation));
        if ((innerTopGlow >>> 24) >= 2) {
            g.fillGradient(sx + 1, sy + 1, sx1 - 1, sy1 - 1, innerTopGlow, innerBotGlow);
        }

        // 外层 20×20 切角拉丝黄铜副框
        g.fill(sx, sy - 1, sx1, sy, selMid);
        g.fill(sx, sy1, sx1, sy1 + 1, selMid);
        g.fill(sx - 1, sy, sx, sy1, selMid);
        g.fill(sx1, sy, sx1 + 1, sy1, selMid);

        // 内层 18×18 暖古董青铜/亮香槟黄铜主框
        g.fill(sx, sy, sx1, sy + 1, selHi);
        g.fill(sx, sy1 - 1, sx1, sy1, selHi);
        g.fill(sx, sy + 1, sx + 1, sy1 - 1, selHi);
        g.fill(sx1 - 1, sy + 1, sx1, sy1 - 1, selHi);

        // 顶边与底边中央对称 3×2px 黄铜三角定位卡扣（停电态由亮白转为暖古董青铜 0xFFC89B4B）
        int midX = sx + 9;
        int pinCoreTarget = hunterNightVisionMode
                ? lerpColor(EMERGENCY_SELECTION_PIN_HI, EMERGENCY_CORNER_HUNTER, 0.35f)
                : EMERGENCY_SELECTION_PIN_HI;
        int pinCore = blend <= 0.01f ? 0xFFFFFFFF : lerpColor(0xFFFFFFFF, pinCoreTarget, blend);
        g.fill(midX - 1, sy - 2, midX + 2, sy - 1, selHi);
        g.fill(midX, sy - 1, midX + 1, sy + 1, pinCore);

        g.fill(midX - 1, sy1 + 1, midX + 2, sy1 + 2, selHi);
        g.fill(midX, sy1 - 1, midX + 1, sy1 + 1, selHi);
    }
}
