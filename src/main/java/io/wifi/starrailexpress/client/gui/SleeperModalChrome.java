// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

/**
 * 「星夜快车 · 乘务调度卷宗」独立弹窗统一视觉与无翻页交互底座（零图集像素占用，纯程序化 2D 几何绘制）。
 *
 * <p>服务于所有独立弹出的「选择玩家窗口」与「选择角色页面」（{@code ConspiratorScreen}、{@code GuessRoleScreen}、
 * {@code RecorderScreen}、{@code CourierPlayerSelectScreen}、{@code MercenaryContractScreen}、
 * {@code GodfatherRecruitScreen} 以及 {@code habitrain-core} 的 {@code RoleScreen}），与
 * {@link NocturnalUiMotion}、{@link TrainHudChrome}、{@code RailArt}、{@code TicketArt} 严格共享材质与动效架构。</p>
 */
@Environment(EnvType.CLIENT)
public final class SleeperModalChrome {

    // ==================== 1. 视觉色彩与尺寸令牌 ====================

    /** 35% 纯黑中性压暗底幕（alpha = 89/255 ≈ 34.9%）。 */
    public static final int BACKDROP_DIM = 0x59000000;

    /** 午夜摩洛哥深蓝皮革主匣体渐变（上 -> 下）。 */
    public static final int LEATHER_TOP = 0xF4121C32;
    public static final int LEATHER_BOTTOM = 0xF8090F1D;
    public static final int LEATHER_SHEEN = 0x20273D6B;

    /** 顶部 26px 深色黄铜铭牌标题栏。 */
    public static final int HEADER_BG = 0xFF070B16;
    public static final int HEADER_HEIGHT = 26;
    public static final int MAIN_CHAMFER = 6;

    /** 拉丝黄铜双层边框与花饰令牌。 */
    public static final int BRASS_HI = 0xFFF4D894;
    public static final int BRASS = 0xFFD0A658;
    public static final int BRASS_INNER = 0x668A6A35;
    public static final int BRASS_DIM = 0xFF8A6A35;
    public static final int BRASS_DARK = 0xFF47371F;

    /** 文字层级：香槟金主字、暖灰蓝副字、暗古铜提示字。 */
    public static final int TEXT_CHAMPAGNE = 0xFFF4EAD2;
    public static final int TEXT_SECONDARY = 0xFFAAB9DA;
    public static final int TEXT_MUTED = 0xFF878072;
    public static final int TEXT_DANGER_SOFT = 0xFFE69D9D;

    /** 内凹式暗色拼音搜索输入槽令牌。 */
    public static final int SEARCH_WELL_BG = 0xB0050811;
    public static final int SEARCH_BORDER_IDLE = 0x888A6A35;
    public static final int SEARCH_BORDER_FOCUS = 0xFFD0A658;
    public static final int SEARCH_BORDER_EMPTY = 0xFFD96B6B;
    public static final int SEARCH_HEIGHT = 18;
    /** Left X inset from searchWell.x() to borderless EditBox text (>= 9.5px gap after magnifier handle). */
    public static final int SEARCH_TEXT_LEFT_INSET = 23;

    /** 内凹绒布内容托盘与底部状态栏。 */
    public static final int TRAY_BG_TOP = 0x88050811;
    public static final int TRAY_BG_BOTTOM = 0x98070C18;
    public static final int TRAY_BORDER = 0x448A6A35;
    public static final int STATUS_BAR_BG = 0xB8060A14;

    /** 乘员档案卡（PlayerCard：44×54，24×24 头像）。 */
    public static final int PLAYER_CARD_W = 44;
    public static final int PLAYER_CARD_H = 54;
    public static final int PLAYER_FACE_SIZE = 24;
    public static final int PLAYER_GAP_X = 6;
    public static final int PLAYER_GAP_Y = 6;

    /** 带称号的乘员卷宗卡（TitledPlayerCard：72×62，紧凑屏 72×60，20×20 头像）。 */
    public static final int TITLED_PLAYER_CARD_W = 72;
    public static final int TITLED_PLAYER_CARD_H = 62;
    public static final int TITLED_PLAYER_CARD_COMPACT_H = 60;
    public static final int TITLED_PLAYER_FACE_SIZE = 20;

    /** 职业车票存根卡（RoleStubCard：96×28，右侧半圆缺口 + 左侧 3.5px 角色色带）。 */
    public static final int ROLE_STUB_W = 96;
    public static final int ROLE_STUB_H = 28;
    public static final int ROLE_GAP_X = 6;
    public static final int ROLE_GAP_Y = 5;
    public static final int ROLE_PAPER_TOP = 0xFF1A2849;
    public static final int ROLE_PAPER_BOTTOM = 0xFF101930;
    public static final int ROLE_HOVER_TOP = 0xFF273B68;
    public static final int ROLE_HOVER_BOTTOM = 0xFF172545;

    /** 四大阵营胶囊代表色（降饱和复古火漆色系）。 */
    public static final int FACTION_ALL_COLOR = 0xFFD0A658;
    public static final int FACTION_PASSENGER_COLOR = 0xFF47B384;
    public static final int FACTION_KILLER_COLOR = 0xFFD45560;
    public static final int FACTION_NEUTRAL_COLOR = 0xFFE0A445;

    /** 弹窗入场卡片/行阶梯延迟步长（28ms）与单卡展开时长（150ms）。 */
    public static final float CARD_STAGGER_MS = 28.0f;
    public static final float CARD_STAGGER_DURATION_MS = 150.0f;
    /** 高密度列表（40+ 项）黄铜滚轮滑块最小高度下限（>= 14px 可拖拽防退化保护）。 */
    public static final int MIN_SCROLL_THUMB_PX = 16;

    // ==================== 2. F6 低动效偏好桥接 & 弹窗过渡/审计钩子 ====================

    private static volatile BooleanSupplier lowMotionSupplier = () -> false;
    private static volatile @Nullable Runnable lowMotionToggleHandler = null;

    private static volatile @Nullable ModalTransition activeModalTransition = null;
    private static volatile boolean pendingAuditSeek = false;
    private static volatile float pendingAuditPhase = 0.0f;
    private static volatile boolean pendingAuditExiting = false;
    private static int currentModalSlideY = 0;
    private static final Map<EditBox, String> SEARCH_BOX_HINTS = Collections.synchronizedMap(new WeakHashMap<>());

    private SleeperModalChrome() {
    }

    public static void setLowMotionSupplier(@Nullable BooleanSupplier supplier) {
        lowMotionSupplier = supplier != null ? supplier : () -> false;
    }

    public static void setLowMotionToggleHandler(@Nullable Runnable handler) {
        lowMotionToggleHandler = handler;
    }

    public static boolean isLowMotion() {
        try {
            if (lowMotionSupplier.getAsBoolean()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return isMotionDisabled();
    }

    /** Zero vanilla screen effects takes priority over the lightweight F6 animation budget. */
    public static boolean isMotionDisabled() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.options != null && mc.options.screenEffectScale().get() <= 0.01) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean useLightTransitions() {
        return isLowMotion() && !isMotionDisabled();
    }

    public static boolean handleGlobalHotkeys(int keyCode) {
        if (keyCode == GLFW.GLFW_KEY_F6 && lowMotionToggleHandler != null) {
            if (!ClientKeyEdgeGuard.isRepeatEvent()) {
                lowMotionToggleHandler.run();
            }
            return true;
        }
        return false;
    }

    /**
     * 创建并初始化绑定当前 {@link #isLowMotion()} 状态的弹窗入场/退场弹簧控制器。
     */
    public static ModalTransition newModalTransition() {
        ModalTransition transition = new ModalTransition();
        transition.open(isLowMotion());
        activeModalTransition = transition;
        if (pendingAuditSeek) {
            transition.seekForAudit(pendingAuditPhase, pendingAuditExiting);
        }
        return transition;
    }

    public static void registerActiveTransition(@Nullable ModalTransition transition) {
        activeModalTransition = transition;
        if (transition != null && pendingAuditSeek) {
            transition.seekForAudit(pendingAuditPhase, pendingAuditExiting);
        }
    }

    public static @Nullable ModalTransition activeModalTransition() {
        return activeModalTransition;
    }

    /**
     * 供自动化截图/视觉审计工具确定性跳转并冻结当前弹窗的入场（{@code exiting=false}）或退场（{@code exiting=true}）关键帧。
     */
    public static void seekActiveModalForAudit(float normalizedPhase, boolean exiting) {
        pendingAuditSeek = true;
        pendingAuditPhase = Mth.clamp(normalizedPhase, 0.0f, 1.0f);
        pendingAuditExiting = exiting;
        ModalTransition active = activeModalTransition;
        if (active != null) {
            active.seekForAudit(pendingAuditPhase, pendingAuditExiting);
        }
    }

    public static void clearAuditSeek() {
        pendingAuditSeek = false;
        ModalTransition active = activeModalTransition;
        if (active != null) {
            active.clearAuditFreeze();
        }
    }

    /**
     * Resets transient modal spring references and audit seek state on world disconnect or session reset.
     */
    public static void resetSessionState() {
        clearAuditSeek();
        activeModalTransition = null;
        currentModalSlideY = 0;
    }

    /**
     * 开启弹窗主体的整数像素纵向位移与透明度作用域（保持 1.0f 整数像素字体缩放，绝不产生亚像素模糊）。
     */
    public static void beginModalContent(GuiGraphics g, ModalTransition transition) {
        registerActiveTransition(transition);
        int slideY = isLowMotion() ? 0 : transition.yOffsetPx();
        currentModalSlideY = slideY;
        g.pose().pushPose();
        if (slideY != 0) {
            g.pose().translate(0.0f, (float) slideY, 0.0f);
        }
        NocturnalUiMotion.pushUiAlpha(transition.alpha());
    }

    public static void endModalContent(GuiGraphics g) {
        g.flush();
        NocturnalUiMotion.popUiAlpha();
        currentModalSlideY = 0;
        g.pose().popPose();
    }

    public static int currentModalSlideY() {
        return currentModalSlideY;
    }

    /**
     * 与 {@link #beginModalContent} 配套的屏幕剪裁视口：自动补偿弹窗入场/退场时的纵向整数像素位移。
     */
    public static void enableModalScissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0 + currentModalSlideY, x1, y1 + currentModalSlideY);
    }

    public static int computeCardStaggerOffsetY(@Nullable ModalTransition transition, int visibleOrder) {
        if (transition == null || isLowMotion() || transition.isClosing()) {
            return 0;
        }
        float s = transition.stagger(visibleOrder, CARD_STAGGER_MS, CARD_STAGGER_DURATION_MS);
        return Math.round((1.0f - s) * 6.0f);
    }

    public static float computeCardStaggerAlpha(@Nullable ModalTransition transition, int visibleOrder) {
        if (transition == null || isLowMotion() || transition.isClosing()) {
            return 1.0f;
        }
        float s = transition.stagger(visibleOrder, CARD_STAGGER_MS, CARD_STAGGER_DURATION_MS);
        return 0.18f + 0.82f * s;
    }

    /**
     * 以 28ms 阶梯入场编排包裹单张乘员卡/角色存根卡渲染，不篡改控件真实布局坐标与鼠标命中框。
     */
    public static void renderStaggeredCard(
            GuiGraphics g, @Nullable ModalTransition transition, int visibleOrder, Runnable drawCall) {
        int dy = computeCardStaggerOffsetY(transition, visibleOrder);
        float ca = computeCardStaggerAlpha(transition, visibleOrder);
        if (dy == 0 && ca >= 0.999f) {
            drawCall.run();
            return;
        }
        g.pose().pushPose();
        if (dy != 0) {
            g.pose().translate(0.0f, (float) dy, 0.0f);
        }
        NocturnalUiMotion.pushUiAlpha(ca);
        try {
            drawCall.run();
        } finally {
            g.flush();
            NocturnalUiMotion.popUiAlpha();
            g.pose().popPose();
        }
    }

    // ==================== 3. 阵营筛选分类与一句话摘要 ====================

    public enum RoleFactionFilter {
        ALL("screen.noellesroles.modal.faction.all", FACTION_ALL_COLOR),
        PASSENGER("screen.noellesroles.modal.faction.passenger", FACTION_PASSENGER_COLOR),
        KILLER("screen.noellesroles.modal.faction.killer", FACTION_KILLER_COLOR),
        NEUTRAL("screen.noellesroles.modal.faction.neutral", FACTION_NEUTRAL_COLOR);

        public final String translationKey;
        public final int accentColor;

        RoleFactionFilter(String translationKey, int accentColor) {
            this.translationKey = translationKey;
            this.accentColor = accentColor;
        }

        public RoleFactionFilter next() {
            RoleFactionFilter[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    /**
     * 将任意非空 {@link SRERole} 无遗漏地划归至 {@code PASSENGER} / {@code KILLER} / {@code NEUTRAL} 之一；
     * {@code null}（如猜测笔记的「清除注记 / 未知」）仅归属 {@code ALL}。
     */
    public static RoleFactionFilter classifyRole(@Nullable SRERole role) {
        if (role == null) {
            return RoleFactionFilter.ALL;
        }
        int rt = PlayerRoleWeightManager.getRoleType(role);
        if (rt == 4 || role.isKiller()) {
            return RoleFactionFilter.KILLER;
        }
        if (rt == 0 || rt == 1 || rt == 5 || role.isInnocent() || role.isVigilanteTeam()) {
            return RoleFactionFilter.PASSENGER;
        }
        return RoleFactionFilter.NEUTRAL;
    }

    public static boolean matchesFaction(@Nullable SRERole role, RoleFactionFilter filter) {
        if (filter == null || filter == RoleFactionFilter.ALL) {
            return true;
        }
        if (role == null) {
            return false;
        }
        return classifyRole(role) == filter;
    }

    /**
     * 提取角色底部状态栏的一句话阵营定位预览（纯单行净化文本）。
     */
    public static String summarizeRoleOneLine(@Nullable SRERole role) {
        if (role == null) {
            return Component.translatable("screen.noellesroles.modal.role_clear_desc").getString();
        }
        String team = TrainHudChrome.cleanPlainText(RoleUtils.getTeamNameWithoutColor(role));
        String summary = extractCleanFirstClause(RoleUtils.getRoleSimpleDescription(role));
        if (summary.isEmpty()) {
            summary = extractCleanFirstClause(RoleUtils.getRoleGoal(role));
        }
        if (summary.isEmpty()) {
            summary = extractCleanFirstClause(RoleUtils.getRoleDescription(role));
        }
        if (summary.isEmpty()) {
            return team;
        }
        return team.isEmpty() ? summary : (team + " · " + summary);
    }

    private static String extractCleanFirstClause(@Nullable Component comp) {
        if (comp == null) {
            return "";
        }
        String raw = StringUtil.stripColor(comp.getString());
        if (raw == null || raw.isBlank()) {
            return "";
        }
        if (raw.startsWith("info.screen.") || raw.startsWith("announcement.star.")) {
            if (!Language.getInstance().has(raw)) {
                return "";
            }
        }
        String[] lines = raw.split("\\r?\\n");
        for (String line : lines) {
            String s = line.trim();
            if (s.isEmpty()) {
                continue;
            }
            while (s.startsWith("【") && s.indexOf('】') > 0 && s.indexOf('】') < 18) {
                s = s.substring(s.indexOf('】') + 1).trim();
            }
            while (s.startsWith("[") && s.indexOf(']') > 0 && s.indexOf(']') < 24) {
                s = s.substring(s.indexOf(']') + 1).trim();
            }
            if (s.startsWith("｜") || s.startsWith("|") || s.startsWith("·") || s.startsWith("-")) {
                s = s.substring(1).trim();
            }
            if (!s.isEmpty()) {
                return s;
            }
        }
        return "";
    }

    // ==================== 4. 纯函数自适应布局求解器 ====================

    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /**
     * 独立「选择玩家」弹窗几何布局（{@code <= 8} 人居中陈列；{@code > 8} 人启用 N + 0.5 半露剪裁横向滚轮视口 + 2px 黄铜进度轨）。
     */
    public record PlayerModalLayout(
            Rect modal,
            Rect header,
            Rect closeBtn,
            @Nullable Rect breadcrumb,
            @Nullable Rect stepOneHit,
            @Nullable Rect subtitle,
            Rect searchWell,
            Rect searchEditBox,
            Rect searchClearHit,
            Rect tray,
            Rect viewport,
            Rect progressRail,
            Rect footer,
            int rows,
            int visibleWholeCols,
            boolean horizontalScroll,
            int contentWidth,
            int contentStartX,
            int contentStartY
    ) {
        public int cardX(int index, float scrollX) {
            int col = horizontalScroll ? (index / rows) : (index % Math.max(1, visibleWholeCols));
            return Math.round(contentStartX + col * (PLAYER_CARD_W + PLAYER_GAP_X) - (horizontalScroll ? scrollX : 0.0f));
        }

        public int cardY(int index) {
            int row = horizontalScroll ? (index % rows) : (index / Math.max(1, visibleWholeCols));
            return contentStartY + row * (PLAYER_CARD_H + PLAYER_GAP_Y);
        }

        public int maxScrollX() {
            return horizontalScroll ? Math.max(0, contentWidth - viewport.w()) : 0;
        }
    }

    /**
     * Resolves vertical modal placement so viewports {@code <= 290px} high (such as {@code 480x270})
     * maintain {@code modalY >= 18} top clearance and {@code modalY + modalH <= screenH - 28}
     * ({@code >= 6px} breathing room above the 22px bottom brass hotbar).
     */
    private static int resolveModalY(int screenH, int modalH) {
        int safeTop = 18;
        int safeBottom = Math.max(safeTop + 40, screenH - 28);
        if (modalH <= safeBottom - safeTop) {
            return safeTop + (safeBottom - safeTop - modalH) / 2;
        }
        return Math.max(6, Math.min(safeTop, safeBottom - modalH));
    }

    public static PlayerModalLayout solvePlayerModalLayout(
            int screenW,
            int screenH,
            int candidateCount,
            boolean hasBreadcrumb,
            boolean hasSubtitle,
            boolean hasActionButtons
    ) {
        int safeCount = Math.max(0, candidateCount);
        boolean compactH = screenH <= 290;
        boolean horizontalScroll = safeCount > 8;

        int rows;
        int visibleWholeCols;
        int viewportW;
        int gridH;

        int maxInnerW = Math.max(188, screenW - 44);
        int pitchX = PLAYER_CARD_W + PLAYER_GAP_X;

        if (!horizontalScroll) {
            int fitSingleRowCols = Math.max(1, (maxInnerW + PLAYER_GAP_X) / pitchX);
            if (safeCount <= 1) {
                rows = 1;
                visibleWholeCols = 1;
            } else if (safeCount <= Math.min(8, fitSingleRowCols) && (!compactH || safeCount <= 6)) {
                if (safeCount <= 6 || maxInnerW >= safeCount * pitchX - PLAYER_GAP_X) {
                    rows = 1;
                    visibleWholeCols = safeCount;
                } else {
                    rows = 2;
                    visibleWholeCols = (safeCount + 1) / 2;
                }
            } else {
                rows = 2;
                visibleWholeCols = (safeCount + 1) / 2;
            }
            gridH = rows * PLAYER_CARD_H + (rows - 1) * PLAYER_GAP_Y;
            int minColsForModal = Math.min(Math.max(visibleWholeCols, 5), fitSingleRowCols);
            viewportW = Math.max(228, minColsForModal * pitchX - PLAYER_GAP_X + 12);
        } else {
            rows = (compactH && screenH < 245) ? 1 : 2;
            int maxHalfFitCols = Math.max(3, (int) Math.floor((maxInnerW - PLAYER_CARD_W * 0.5f) / pitchX));
            visibleWholeCols = Mth.clamp(maxHalfFitCols, 3, 7);
            int totalCols = (safeCount + rows - 1) / rows;
            if (totalCols <= visibleWholeCols) {
                if (visibleWholeCols > 4 && safeCount > 8) {
                    visibleWholeCols = Math.max(4, totalCols - 1);
                } else {
                    horizontalScroll = false;
                }
            }
            gridH = rows * PLAYER_CARD_H + (rows - 1) * PLAYER_GAP_Y;
            viewportW = horizontalScroll
                    ? Math.round(visibleWholeCols * pitchX + PLAYER_CARD_W * 0.5f)
                    : Math.max(228, totalCols * pitchX - PLAYER_GAP_X + 12);
        }

        int padX = 14;
        int modalW = Math.min(screenW - 16, viewportW + padX * 2 + 8);
        viewportW = modalW - padX * 2 - 8;

        boolean ultraDense = compactH && hasBreadcrumb && hasSubtitle && hasActionButtons;
        int headerGap = ultraDense ? 2 : (compactH ? 3 : 6);
        int cursorY = HEADER_HEIGHT + headerGap;
        int breadcrumbH = hasBreadcrumb ? (ultraDense ? 13 : (compactH ? 14 : 16)) : 0;
        int breadcrumbGap = ultraDense ? 2 : (compactH ? 3 : 4);
        if (hasBreadcrumb) {
            cursorY += breadcrumbH + breadcrumbGap;
        }
        int subtitleH = hasSubtitle ? (ultraDense ? 10 : (compactH ? 11 : 12)) : 0;
        int subtitleGap = compactH ? 2 : 3;
        if (hasSubtitle) {
            cursorY += subtitleH + subtitleGap;
        }
        int searchYRel = cursorY;
        cursorY += SEARCH_HEIGHT + (ultraDense ? 2 : (compactH ? 3 : 6));

        int trayPadTop = ultraDense ? 3 : (compactH ? 4 : 6);
        int trayPadBottom = horizontalScroll
                ? (ultraDense ? 7 : (compactH ? 8 : 10))
                : (ultraDense ? 3 : (compactH ? 4 : 6));
        int trayH = trayPadTop + gridH + trayPadBottom;
        int trayYRel = cursorY;
        cursorY += trayH + (ultraDense ? 2 : (compactH ? 3 : 5));

        int footerH = hasActionButtons
                ? (compactH ? 18 : 22)
                : (compactH ? 13 : 14);
        int footerYRel = cursorY;
        int bottomPad = ultraDense ? 3 : (compactH ? 4 : 6);
        int modalH = cursorY + footerH + bottomPad;

        int modalX = (screenW - modalW) / 2;
        int modalY = resolveModalY(screenH, modalH);

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, HEADER_HEIGHT);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);

        int yTrack = modalY + HEADER_HEIGHT + headerGap;
        Rect breadcrumb = null;
        Rect stepOneHit = null;
        if (hasBreadcrumb) {
            breadcrumb = new Rect(modalX + padX, yTrack, modalW - padX * 2, breadcrumbH);
            stepOneHit = new Rect(breadcrumb.x(), yTrack, breadcrumb.w() / 2, breadcrumbH);
            yTrack += breadcrumbH + breadcrumbGap;
        }
        Rect subtitle = null;
        if (hasSubtitle) {
            subtitle = new Rect(modalX + padX, yTrack, modalW - padX * 2, subtitleH);
        }

        Rect searchWell = new Rect(modalX + padX, modalY + searchYRel, modalW - padX * 2, SEARCH_HEIGHT);
        Rect searchEdit = new Rect(searchWell.x() + SEARCH_TEXT_LEFT_INSET, searchWell.y() + 5, Math.max(40, searchWell.w() - (SEARCH_TEXT_LEFT_INSET + 18)), 10);
        Rect searchClear = new Rect(searchWell.right() - 16, searchWell.y() + 2, 14, 14);

        Rect tray = new Rect(modalX + padX, modalY + trayYRel, modalW - padX * 2, trayH);
        Rect viewport = new Rect(tray.x() + 4, tray.y() + trayPadTop, tray.w() - 8, gridH);
        Rect progressRail = new Rect(viewport.x() + 6, tray.bottom() - 4, Math.max(24, viewport.w() - 12), 2);
        Rect footer = new Rect(modalX + padX, modalY + footerYRel, modalW - padX * 2, footerH);

        int contentW;
        int contentStartX;
        if (!horizontalScroll) {
            int actualCols = safeCount <= 0 ? 1 : Math.min(visibleWholeCols, safeCount);
            contentW = actualCols * pitchX - PLAYER_GAP_X;
            contentStartX = viewport.x() + Math.max(0, (viewport.w() - contentW) / 2);
        } else {
            int totalCols = (safeCount + rows - 1) / rows;
            contentW = totalCols * pitchX - PLAYER_GAP_X + 6;
            contentStartX = viewport.x() + 2;
        }
        int contentStartY = viewport.y();

        return new PlayerModalLayout(
                modal, header, closeBtn, breadcrumb, stepOneHit, subtitle,
                searchWell, searchEdit, searchClear, tray, viewport, progressRail, footer,
                rows, visibleWholeCols, horizontalScroll, contentW, contentStartX, contentStartY
        );
    }

    /**
     * 带称号行的乘员卷宗弹窗几何布局（供 {@code GuessRoleScreen} 使用；与 {@link PlayerModalLayout} 视觉体系完全一致）。
     */
    public record TitledPlayerModalLayout(
            Rect modal,
            Rect header,
            Rect closeBtn,
            @Nullable Rect breadcrumb,
            @Nullable Rect stepOneHit,
            @Nullable Rect subtitle,
            Rect searchWell,
            Rect searchEditBox,
            Rect searchClearHit,
            Rect tray,
            Rect viewport,
            Rect progressRail,
            Rect footer,
            int cardW,
            int cardH,
            int cardGapY,
            int rows,
            int visibleWholeCols,
            boolean horizontalScroll,
            int contentWidth,
            int contentStartX,
            int contentStartY
    ) {
        public int cardX(int index, float scrollX) {
            int col = horizontalScroll ? (index / rows) : (index % Math.max(1, visibleWholeCols));
            return Math.round(contentStartX + col * (cardW + PLAYER_GAP_X) - (horizontalScroll ? scrollX : 0.0f));
        }

        public int cardY(int index) {
            int row = horizontalScroll ? (index % rows) : (index / Math.max(1, visibleWholeCols));
            return contentStartY + row * (cardH + cardGapY);
        }

        public int maxScrollX() {
            return horizontalScroll ? Math.max(0, contentWidth - viewport.w()) : 0;
        }

        public TitledPlayerModalLayout withCenteredSubset(TitledPlayerModalLayout sub) {
            int centeredX = viewport.x() + Math.max(0, (viewport.w() - sub.contentWidth()) / 2);
            int subGridH = sub.rows() * sub.cardH() + Math.max(0, sub.rows() - 1) * sub.cardGapY();
            int centeredY = viewport.y() + Math.max(0, (viewport.h() - subGridH) / 2);
            return new TitledPlayerModalLayout(
                    modal, header, closeBtn, breadcrumb, stepOneHit, subtitle,
                    searchWell, searchEditBox, searchClearHit, tray, viewport, progressRail, footer,
                    sub.cardW(), sub.cardH(), sub.cardGapY(),
                    sub.rows(), sub.visibleWholeCols(), false, sub.contentWidth(), centeredX, centeredY
            );
        }
    }

    public static TitledPlayerModalLayout solveTitledPlayerModalLayout(
            int screenW,
            int screenH,
            int candidateCount,
            boolean hasBreadcrumb,
            boolean hasSubtitle,
            boolean hasActionButtons
    ) {
        int safeCount = Math.max(0, candidateCount);
        boolean compactH = screenH <= 290;
        boolean ultraShortH = screenH < 245;

        int cardW = TITLED_PLAYER_CARD_W;
        int cardH = compactH ? TITLED_PLAYER_CARD_COMPACT_H : TITLED_PLAYER_CARD_H;
        int gapY = compactH ? 5 : PLAYER_GAP_Y;
        int pitchX = cardW + PLAYER_GAP_X;
        int maxInnerW = Math.max(188, screenW - 44);
        int fitSingleRowCols = Math.max(1, (maxInnerW + PLAYER_GAP_X) / pitchX);

        int rows;
        int visibleWholeCols;
        boolean horizontalScroll;
        int viewportW;

        if (ultraShortH) {
            rows = 1;
            horizontalScroll = safeCount > fitSingleRowCols;
            if (!horizontalScroll) {
                visibleWholeCols = Math.max(1, safeCount);
                int minColsForModal = Math.min(Math.max(visibleWholeCols, 4), fitSingleRowCols);
                viewportW = Math.max(228, minColsForModal * pitchX - PLAYER_GAP_X + 12);
            } else {
                int maxHalfFitCols = Math.max(2, (int) Math.floor((maxInnerW - cardW * 0.5f) / pitchX));
                visibleWholeCols = Mth.clamp(maxHalfFitCols, 2, 5);
                if (safeCount <= visibleWholeCols) {
                    visibleWholeCols = Math.max(2, safeCount - 1);
                }
                viewportW = Math.round(visibleWholeCols * pitchX + cardW * 0.5f);
            }
        } else {
            horizontalScroll = safeCount > 8;
            if (!horizontalScroll) {
                if (safeCount <= 1) {
                    rows = 1;
                    visibleWholeCols = 1;
                } else if (safeCount <= Math.min(4, fitSingleRowCols)) {
                    rows = 1;
                    visibleWholeCols = safeCount;
                } else {
                    rows = 2;
                    visibleWholeCols = (safeCount + 1) / 2;
                }
                int minColsForModal = Math.min(Math.max(visibleWholeCols, 4), fitSingleRowCols);
                viewportW = Math.max(228, minColsForModal * pitchX - PLAYER_GAP_X + 12);
            } else {
                rows = 2;
                int maxHalfFitCols = Math.max(2, (int) Math.floor((maxInnerW - cardW * 0.5f) / pitchX));
                visibleWholeCols = Mth.clamp(maxHalfFitCols, 2, 5);
                int totalCols = (safeCount + rows - 1) / rows;
                if (totalCols <= visibleWholeCols) {
                    if (visibleWholeCols > 3 && safeCount > 8) {
                        visibleWholeCols = Math.max(3, totalCols - 1);
                    } else {
                        horizontalScroll = false;
                    }
                }
                viewportW = horizontalScroll
                        ? Math.round(visibleWholeCols * pitchX + cardW * 0.5f)
                        : Math.max(228, totalCols * pitchX - PLAYER_GAP_X + 12);
            }
        }

        int gridH = rows * cardH + Math.max(0, rows - 1) * gapY;
        int padX = 14;
        int modalW = Math.min(screenW - 16, viewportW + padX * 2 + 8);
        viewportW = modalW - padX * 2 - 8;

        boolean ultraDense = compactH && hasBreadcrumb && hasSubtitle && hasActionButtons;
        int headerGap = ultraDense ? 2 : (compactH ? 3 : 6);
        int cursorY = HEADER_HEIGHT + headerGap;
        int breadcrumbH = hasBreadcrumb ? (ultraDense ? 13 : (compactH ? 14 : 16)) : 0;
        int breadcrumbGap = ultraDense ? 2 : (compactH ? 3 : 4);
        if (hasBreadcrumb) {
            cursorY += breadcrumbH + breadcrumbGap;
        }
        int subtitleH = hasSubtitle ? (ultraDense ? 10 : (compactH ? 11 : 12)) : 0;
        int subtitleGap = compactH ? 2 : 3;
        if (hasSubtitle) {
            cursorY += subtitleH + subtitleGap;
        }
        int searchYRel = cursorY;
        cursorY += SEARCH_HEIGHT + (ultraDense ? 2 : (compactH ? 3 : 6));

        int trayPadTop = ultraDense ? 3 : (compactH ? 4 : 6);
        int trayPadBottom = horizontalScroll
                ? (ultraDense ? 7 : (compactH ? 8 : 10))
                : (ultraDense ? 3 : (compactH ? 4 : 6));
        int trayH = trayPadTop + gridH + trayPadBottom;
        int trayYRel = cursorY;
        cursorY += trayH + (ultraDense ? 2 : (compactH ? 3 : 5));

        int footerH = hasActionButtons
                ? (compactH ? 18 : 22)
                : (compactH ? 13 : 14);
        int footerYRel = cursorY;
        int bottomPad = ultraDense ? 3 : (compactH ? 4 : 6);
        int modalH = cursorY + footerH + bottomPad;

        int modalX = (screenW - modalW) / 2;
        int modalY = resolveModalY(screenH, modalH);

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, HEADER_HEIGHT);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);

        int yTrack = modalY + HEADER_HEIGHT + headerGap;
        Rect breadcrumb = null;
        Rect stepOneHit = null;
        if (hasBreadcrumb) {
            breadcrumb = new Rect(modalX + padX, yTrack, modalW - padX * 2, breadcrumbH);
            stepOneHit = new Rect(breadcrumb.x(), yTrack, breadcrumb.w() / 2, breadcrumbH);
            yTrack += breadcrumbH + breadcrumbGap;
        }
        Rect subtitle = null;
        if (hasSubtitle) {
            subtitle = new Rect(modalX + padX, yTrack, modalW - padX * 2, subtitleH);
        }

        Rect searchWell = new Rect(modalX + padX, modalY + searchYRel, modalW - padX * 2, SEARCH_HEIGHT);
        Rect searchEdit = new Rect(searchWell.x() + SEARCH_TEXT_LEFT_INSET, searchWell.y() + 5,
                Math.max(40, searchWell.w() - (SEARCH_TEXT_LEFT_INSET + 18)), 10);
        Rect searchClear = new Rect(searchWell.right() - 16, searchWell.y() + 2, 14, 14);

        Rect tray = new Rect(modalX + padX, modalY + trayYRel, modalW - padX * 2, trayH);
        Rect viewport = new Rect(tray.x() + 4, tray.y() + trayPadTop, tray.w() - 8, gridH);
        Rect progressRail = new Rect(viewport.x() + 6, tray.bottom() - 4, Math.max(24, viewport.w() - 12), 2);
        Rect footer = new Rect(modalX + padX, modalY + footerYRel, modalW - padX * 2, footerH);

        int contentW;
        int contentStartX;
        if (!horizontalScroll) {
            int actualCols = safeCount <= 0 ? 1 : Math.min(visibleWholeCols, safeCount);
            contentW = actualCols * pitchX - PLAYER_GAP_X;
            contentStartX = viewport.x() + Math.max(0, (viewport.w() - contentW) / 2);
        } else {
            int totalCols = (safeCount + rows - 1) / rows;
            contentW = totalCols * pitchX - PLAYER_GAP_X + 6;
            contentStartX = viewport.x() + 2;
        }
        int contentStartY = viewport.y();

        return new TitledPlayerModalLayout(
                modal, header, closeBtn, breadcrumb, stepOneHit, subtitle,
                searchWell, searchEdit, searchClear, tray, viewport, progressRail, footer,
                cardW, cardH, gapY, rows, visibleWholeCols, horizontalScroll, contentW, contentStartX, contentStartY
        );
    }

    /**
     * 独立「选择角色」弹窗几何布局（3~4 列 {@code 96×28} 车票存根矩阵 + 顶部阵营胶囊筛选 + 连续纵向滚轮视口 + 底部一句话定位预览栏）。
     */
    public record RoleModalLayout(
            Rect modal,
            Rect header,
            Rect closeBtn,
            @Nullable Rect breadcrumb,
            @Nullable Rect stepOneHit,
            @Nullable Rect searchWell,
            @Nullable Rect searchEditBox,
            @Nullable Rect searchClearHit,
            List<Rect> factionCapsules,
            Rect tray,
            Rect viewport,
            Rect scrollbarRail,
            Rect footer,
            int columns,
            int contentHeight,
            int gridStartX,
            int gridStartY
    ) {
        public int stubX(int index) {
            int col = index % columns;
            return gridStartX + col * (ROLE_STUB_W + ROLE_GAP_X);
        }

        public int stubY(int index, float scrollY) {
            int row = index / columns;
            return Math.round(gridStartY + row * (ROLE_STUB_H + ROLE_GAP_Y) - scrollY);
        }

        public int maxScrollY() {
            return Math.max(0, contentHeight - viewport.h());
        }
    }

    public static RoleModalLayout solveRoleModalLayout(
            int screenW,
            int screenH,
            int filteredRoleCount,
            boolean hasBreadcrumb,
            boolean hasFactionFilter,
            boolean hasCancelFooterButton,
            int preferredMaxCols
    ) {
        boolean compactH = screenH <= 290;
        int padX = 12;
        int pitchX = ROLE_STUB_W + ROLE_GAP_X;
        int pitchY = ROLE_STUB_H + ROLE_GAP_Y;

        int maxColsByWidth = Math.max(2, (screenW - 44 + ROLE_GAP_X) / pitchX);
        int capCols = preferredMaxCols > 0 ? Math.min(preferredMaxCols, maxColsByWidth) : Math.min(4, maxColsByWidth);
        int columns = Mth.clamp(capCols, 2, 4);

        int gridW = columns * pitchX - ROLE_GAP_X;
        int trayW = gridW + 14;
        int modalW = Math.min(screenW - 14, Math.max(248, trayW + padX * 2));
        trayW = modalW - padX * 2;

        int headerGap = compactH ? 3 : 6;
        int breadcrumbH = compactH ? 14 : 16;
        int breadcrumbGap = compactH ? 3 : 4;
        int searchGap = compactH ? 3 : 4;
        int factionH = compactH ? 14 : 15;
        int factionStep = compactH ? 17 : 20;
        int trayPadV = compactH ? 8 : 10;
        int trayGap = compactH ? 3 : 5;
        int footerH = hasCancelFooterButton ? (compactH ? 34 : 36) : (compactH ? 15 : 18);
        int bottomPad = compactH ? 4 : 6;

        int chromeOverhead = HEADER_HEIGHT + headerGap
                + (hasBreadcrumb ? (breadcrumbH + breadcrumbGap) : 0)
                + SEARCH_HEIGHT + searchGap
                + (hasFactionFilter ? factionStep : 0)
                + trayPadV + trayGap
                + footerH + bottomPad;

        int availForViewport = Math.max(pitchY * 2 - ROLE_GAP_Y, screenH - 46 - chromeOverhead);
        int maxVisibleRows = Mth.clamp((availForViewport + ROLE_GAP_Y) / pitchY, 2, 5);
        int totalRows = Math.max(1, (Math.max(1, filteredRoleCount) + columns - 1) / columns);
        int visibleRows = preferredMaxCols == 2
                ? Mth.clamp(Math.max(2, totalRows), 2, maxVisibleRows)
                : Mth.clamp(4, 2, maxVisibleRows);

        int viewportH = visibleRows * pitchY - ROLE_GAP_Y;
        int trayH = viewportH + trayPadV;

        int cursorY = HEADER_HEIGHT + headerGap;
        int breadcrumbYRel = cursorY;
        if (hasBreadcrumb) {
            cursorY += breadcrumbH + breadcrumbGap;
        }
        int searchYRel = cursorY;
        cursorY += SEARCH_HEIGHT + searchGap;

        int factionYRel = cursorY;
        if (hasFactionFilter) {
            cursorY += factionStep;
        }
        int trayYRel = cursorY;
        cursorY += trayH + trayGap;

        int footerYRel = cursorY;
        int modalH = cursorY + footerH + bottomPad;

        int modalX = (screenW - modalW) / 2;
        int modalY = resolveModalY(screenH, modalH);

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, HEADER_HEIGHT);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);

        Rect breadcrumb = null;
        Rect stepOneHit = null;
        if (hasBreadcrumb) {
            breadcrumb = new Rect(modalX + padX, modalY + breadcrumbYRel, modalW - padX * 2, breadcrumbH);
            stepOneHit = new Rect(breadcrumb.x(), breadcrumb.y(), breadcrumb.w() / 2, breadcrumbH);
        }

        Rect searchWell = new Rect(modalX + padX, modalY + searchYRel, modalW - padX * 2, SEARCH_HEIGHT);
        Rect searchEdit = new Rect(searchWell.x() + SEARCH_TEXT_LEFT_INSET, searchWell.y() + 5, Math.max(40, searchWell.w() - (SEARCH_TEXT_LEFT_INSET + 18)), 10);
        Rect searchClear = new Rect(searchWell.right() - 16, searchWell.y() + 2, 14, 14);

        List<Rect> capsules = new ArrayList<>(4);
        if (hasFactionFilter) {
            int capGap = 4;
            int totalCapW = modalW - padX * 2;
            int eachW = (totalCapW - capGap * 3) / 4;
            for (int i = 0; i < 4; i++) {
                int cx = modalX + padX + i * (eachW + capGap);
                int cw = (i == 3) ? (modalX + modalW - padX - cx) : eachW;
                capsules.add(new Rect(cx, modalY + factionYRel, cw, factionH));
            }
        }

        int trayTopInset = trayPadV / 2;
        Rect tray = new Rect(modalX + padX, modalY + trayYRel, trayW, trayH);
        int innerGridLeft = tray.x() + Math.max(4, (tray.w() - 6 - gridW) / 2);
        Rect viewport = new Rect(tray.x() + 3, tray.y() + trayTopInset, tray.w() - 9, viewportH);
        Rect scrollbarRail = new Rect(tray.right() - 5, viewport.y() + 1, 3, Math.max(16, viewport.h() - 2));
        Rect footer = new Rect(modalX + padX, modalY + footerYRel, modalW - padX * 2, footerH);

        int actualRows = Math.max(1, (Math.max(0, filteredRoleCount) + columns - 1) / columns);
        int contentH = filteredRoleCount <= 0 ? 0 : (actualRows * pitchY - ROLE_GAP_Y);

        return new RoleModalLayout(
                modal, header, closeBtn, breadcrumb, stepOneHit,
                searchWell, searchEdit, searchClear, capsules,
                tray, viewport, scrollbarRail, footer,
                columns, contentH, innerGridLeft, viewport.y()
        );
    }

    public static final int LIST_ROW_H = 22;
    public static final int LIST_ROW_GAP = 4;

    public record ListModalLayout(
            Rect modal,
            Rect header,
            Rect closeBtn,
            @Nullable Rect searchWell,
            @Nullable Rect searchEditBox,
            @Nullable Rect searchClearHit,
            Rect tray,
            Rect viewport,
            Rect scrollbarRail,
            Rect confirmBtn,
            Rect cancelBtn,
            int contentHeight
    ) {
        public int rowY(int index, float scrollY) {
            return Math.round(viewport.y() + index * (LIST_ROW_H + LIST_ROW_GAP) - scrollY);
        }

        public int maxScrollY() {
            return Math.max(0, contentHeight - viewport.h());
        }
    }

    public static ListModalLayout solveListModalLayout(int screenW, int screenH, int totalOptions, int filteredCount) {
        boolean compactH = screenH <= 290;
        int padX = 14;
        int modalW = Math.min(screenW - 20, 308);
        boolean hasSearch = totalOptions > 5;

        int headerGap = compactH ? 4 : 6;
        int searchGap = compactH ? 4 : 5;
        int trayPadV = compactH ? 8 : 10;
        int trayGap = compactH ? 4 : 6;
        int btnH = compactH ? 17 : 18;
        int bottomPad = compactH ? 5 : 8;

        int overhead = HEADER_HEIGHT + headerGap
                + (hasSearch ? (SEARCH_HEIGHT + searchGap) : 0)
                + trayPadV + trayGap + btnH + bottomPad;
        int pitchY = LIST_ROW_H + LIST_ROW_GAP;
        int maxVisRows = Mth.clamp((Math.max(pitchY * 2, screenH - 46 - overhead) + LIST_ROW_GAP) / pitchY, 2, 6);
        int visRows = Mth.clamp(Math.max(3, totalOptions), 2, maxVisRows);

        int viewportH = visRows * pitchY - LIST_ROW_GAP;
        int trayH = viewportH + trayPadV;

        int cursorY = HEADER_HEIGHT + headerGap;
        int searchYRel = cursorY;
        if (hasSearch) {
            cursorY += SEARCH_HEIGHT + searchGap;
        }
        int trayYRel = cursorY;
        cursorY += trayH + trayGap;
        int actionYRel = cursorY;
        int modalH = cursorY + btnH + bottomPad;

        int modalX = (screenW - modalW) / 2;
        int modalY = resolveModalY(screenH, modalH);

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, HEADER_HEIGHT);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);

        Rect searchWell = null;
        Rect searchEdit = null;
        Rect searchClear = null;
        if (hasSearch) {
            searchWell = new Rect(modalX + padX, modalY + searchYRel, modalW - padX * 2, SEARCH_HEIGHT);
            searchEdit = new Rect(searchWell.x() + SEARCH_TEXT_LEFT_INSET, searchWell.y() + 5, Math.max(40, searchWell.w() - (SEARCH_TEXT_LEFT_INSET + 18)), 10);
            searchClear = new Rect(searchWell.right() - 16, searchWell.y() + 2, 14, 14);
        }

        int trayTopInset = trayPadV / 2;
        Rect tray = new Rect(modalX + padX, modalY + trayYRel, modalW - padX * 2, trayH);
        Rect viewport = new Rect(tray.x() + 4, tray.y() + trayTopInset, tray.w() - 11, viewportH);
        Rect scrollbarRail = new Rect(tray.right() - 5, viewport.y() + 1, 3, Math.max(14, viewport.h() - 2));

        int btnW = (modalW - padX * 2 - 8) / 2;
        Rect confirmBtn = new Rect(modalX + padX, modalY + actionYRel, btnW, btnH);
        Rect cancelBtn = new Rect(modalX + modalW - padX - btnW, modalY + actionYRel, btnW, btnH);

        int contentH = filteredCount <= 0 ? 0 : (filteredCount * pitchY - LIST_ROW_GAP);
        return new ListModalLayout(modal, header, closeBtn, searchWell, searchEdit, searchClear,
                tray, viewport, scrollbarRail, confirmBtn, cancelBtn, contentH);
    }

    public record ConfirmModalLayout(
            Rect modal,
            Rect header,
            Rect closeBtn,
            Rect bodyArea,
            Rect confirmBtn,
            Rect cancelBtn
    ) {
    }

    public static ConfirmModalLayout solveConfirmModalLayout(int screenW, int screenH) {
        int padX = 16;
        int modalW = Math.min(screenW - 24, 268);
        int modalH = 114;
        int modalX = (screenW - modalW) / 2;
        int modalY = resolveModalY(screenH, modalH);

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, HEADER_HEIGHT);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);
        Rect bodyArea = new Rect(modalX + padX, modalY + HEADER_HEIGHT + 8, modalW - padX * 2, 46);
        int btnW = (modalW - padX * 2 - 8) / 2;
        int btnY = modalY + modalH - 26;
        Rect confirmBtn = new Rect(modalX + padX, btnY, btnW, 18);
        Rect cancelBtn = new Rect(modalX + modalW - padX - btnW, btnY, btnW, 18);
        return new ConfirmModalLayout(modal, header, closeBtn, bodyArea, confirmBtn, cancelBtn);
    }

    /**
     * 绘制宽幅调度条目车票横签（供 Role v2 {@code LIST} 列表选择使用）：
     * 采用精确 {@link NocturnalUiMotion#CHAMFER_INSET_K} 斜切外框与右侧半圆检票缺口。
     */
    public static void drawListOptionStub(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            Component label,
            @Nullable String rightBadge,
            boolean selected,
            boolean hovered,
            float hoverT
    ) {
        float t = Mth.clamp(hoverT, 0.0f, 1.0f);
        int topPaper = selected ? 0xFF2B406F : TrainHudChrome.lerpColor(ROLE_PAPER_TOP, ROLE_HOVER_TOP, t);
        int botPaper = selected ? 0xFF19284A : TrainHudChrome.lerpColor(ROLE_PAPER_BOTTOM, ROLE_HOVER_BOTTOM, t);
        int border = selected ? BRASS_HI : TrainHudChrome.lerpColor(0x788A6A35, BRASS_HI, t);
        int spine = selected ? BRASS_HI : (hovered ? BRASS : BRASS_DIM);
        float c = 2.5f;
        float bdrT = (selected || hovered) ? 1.0f : 0.85f;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(x, y, w, h, c, topPaper, botPaper);
        geo.leftSpine(x + bdrT, y + bdrT, 3.2f, h - bdrT * 2.0f,
                NocturnalUiMotion.innerChamfer(c, bdrT), spine, BRASS_DARK);
        geo.halfDiscLeft(x + w, y + h * 0.5f, 3.0f, TRAY_BG_BOTTOM);
        geo.halfRingLeft(x + w, y + h * 0.5f, 2.15f, 3.0f, 8, border);
        geo.stubOutlineWithRightNotch(x, y, w, h, c, 2.85f, bdrT, border);
        geo.end();

        int badgeW = 0;
        if (rightBadge != null && !rightBadge.isEmpty()) {
            badgeW = font.width(rightBadge) + 10;
            NocturnalUiMotion.drawSafeString(g, font, rightBadge,
                    x + w - 10 - font.width(rightBadge), y + (h - 8) / 2,
                    selected ? BRASS_HI : TEXT_SECONDARY, false);
        }
        String text = truncatePlain(font, TrainHudChrome.cleanPlainText(label), Math.max(30, w - 18 - badgeW));
        NocturnalUiMotion.drawSafeString(g, font, text, x + 9, y + (h - 8) / 2,
                (selected || hovered) ? BRASS_HI : TEXT_CHAMPAGNE, true);
    }

    // ==================== 5. 帧率无关指数阻尼滚轮与滑轨状态机 ====================

    public static final class ScrollController {
        private float offset;
        private float target;
        private long lastUpdateMs = -1L;
        private long lastWheelMs = -1L;
        private boolean dragging;
        private float dragGrabRatio;

        public float offset() {
            return offset;
        }

        public float target() {
            return target;
        }

        public void reset() {
            offset = 0.0f;
            target = 0.0f;
            lastWheelMs = -1L;
            dragging = false;
        }

        public void clampToMax(float maxOffset) {
            float safeMax = Math.max(0.0f, maxOffset);
            target = Mth.clamp(target, 0.0f, safeMax);
            offset = Mth.clamp(offset, 0.0f, safeMax);
        }

        public boolean scrollBy(double wheelSteps, float pixelsPerStep, float maxOffset, long nowMs) {
            float safeMax = Math.max(0.0f, maxOffset);
            if (safeMax <= 0.0f || Math.abs(wheelSteps) < 1.0e-4) {
                return false;
            }
            float prev = target;
            target = Mth.clamp(target - (float) wheelSteps * pixelsPerStep, 0.0f, safeMax);
            lastWheelMs = nowMs;
            return Math.abs(target - prev) > 0.01f;
        }

        public void setTarget(float nextTarget, float maxOffset) {
            target = Mth.clamp(nextTarget, 0.0f, Math.max(0.0f, maxOffset));
        }

        public void snapTo(float exactOffset, float maxOffset) {
            float safeMax = Math.max(0.0f, maxOffset);
            float clamped = Mth.clamp(exactOffset, 0.0f, safeMax);
            this.target = clamped;
            this.offset = clamped;
            this.lastWheelMs = -1L;
            this.dragging = false;
        }

        public void ensureVisible(float itemStart, float itemEnd, float viewportSpan, float maxOffset) {
            float safeMax = Math.max(0.0f, maxOffset);
            if (itemStart < target) {
                target = Mth.clamp(itemStart, 0.0f, safeMax);
            } else if (itemEnd > target + viewportSpan) {
                target = Mth.clamp(itemEnd - viewportSpan, 0.0f, safeMax);
            }
        }

        public void update(long nowMs, float maxOffset, boolean lowMotion, float proximitySnapPitch) {
            float safeMax = Math.max(0.0f, maxOffset);
            target = Mth.clamp(target, 0.0f, safeMax);
            if (lastUpdateMs < 0L) {
                lastUpdateMs = nowMs;
            }
            float dt = Mth.clamp((nowMs - lastUpdateMs) / 1000.0f, 0.0f, 0.1f);
            lastUpdateMs = nowMs;

            if (lowMotion) {
                if (proximitySnapPitch > 1.0f && target > 1.0f && target < safeMax - 1.0f && !dragging) {
                    target = Mth.clamp(Math.round(target / proximitySnapPitch) * proximitySnapPitch, 0.0f, safeMax);
                }
                offset = target;
                return;
            }

            if (proximitySnapPitch > 1.0f && !dragging && lastWheelMs > 0L
                    && (nowMs - lastWheelMs) >= 120L
                    && target > 1.0f && target < safeMax - 1.0f) {
                float snapped = Mth.clamp(Math.round(target / proximitySnapPitch) * proximitySnapPitch, 0.0f, safeMax);
                target = Mth.lerp(1.0f - (float) Math.exp(-14.0f * dt), target, snapped);
            }

            float alpha = 1.0f - (float) Math.exp(-18.0f * dt);
            offset += (target - offset) * alpha;
            if (Math.abs(target - offset) < 0.15f) {
                offset = target;
            }
            offset = Mth.clamp(offset, 0.0f, safeMax);
        }

        public boolean mouseClickedTrack(double mx, double my, Rect rail, boolean horizontal,
                                         float viewportSpan, float contentSpan) {
            float maxOffset = Math.max(0.0f, contentSpan - viewportSpan);
            if (maxOffset <= 0.0f) {
                return false;
            }
            Rect hitArea = horizontal
                    ? new Rect(rail.x() - 2, rail.y() - 4, rail.w() + 4, rail.h() + 8)
                    : new Rect(rail.x() - 4, rail.y() - 2, rail.w() + 8, rail.h() + 4);
            if (!hitArea.contains(mx, my)) {
                return false;
            }
            dragging = true;
            float trackLen = horizontal ? rail.w() : rail.h();
            float thumbLen = Math.min(trackLen, Math.max((float) MIN_SCROLL_THUMB_PX, trackLen * (viewportSpan / Math.max(1.0f, contentSpan))));
            float travel = Math.max(1.0f, trackLen - thumbLen);
            float thumbPos = (horizontal ? rail.x() : rail.y()) + (offset / maxOffset) * travel;
            float mouseCoord = (float) (horizontal ? mx : my);
            if (mouseCoord >= thumbPos && mouseCoord <= thumbPos + thumbLen) {
                dragGrabRatio = (mouseCoord - thumbPos) / thumbLen;
            } else {
                dragGrabRatio = 0.5f;
                applyDrag(mouseCoord, rail, horizontal, viewportSpan, contentSpan);
            }
            return true;
        }

        public boolean mouseDraggedTrack(double mx, double my, Rect rail, boolean horizontal,
                                         float viewportSpan, float contentSpan) {
            if (!dragging) {
                return false;
            }
            applyDrag((float) (horizontal ? mx : my), rail, horizontal, viewportSpan, contentSpan);
            return true;
        }

        public void mouseReleased() {
            dragging = false;
        }

        private void applyDrag(float mouseCoord, Rect rail, boolean horizontal, float viewportSpan, float contentSpan) {
            float maxOffset = Math.max(0.0f, contentSpan - viewportSpan);
            if (maxOffset <= 0.0f) {
                return;
            }
            float trackStart = horizontal ? rail.x() : rail.y();
            float trackLen = horizontal ? rail.w() : rail.h();
            float thumbLen = Math.min(trackLen, Math.max((float) MIN_SCROLL_THUMB_PX, trackLen * (viewportSpan / Math.max(1.0f, contentSpan))));
            float travel = Math.max(1.0f, trackLen - thumbLen);
            float pos = (mouseCoord - trackStart - thumbLen * dragGrabRatio) / travel;
            target = Mth.clamp(pos * maxOffset, 0.0f, maxOffset);
            if (isLowMotion()) {
                offset = target;
            }
        }
    }

    // ==================== 6. 键盘方向键无障碍二维网格焦点导航 ====================

    /**
     * 计算二维网格在方向键（↑/↓/←/→/Home/End）下的下一个焦点索引；若键码无关返回 {@code Integer.MIN_VALUE}。
     */
    public static int moveGridFocus(int currentIndex, int itemCount, int majorSpan, int keyCode, boolean columnMajor) {
        if (itemCount <= 0) {
            return -1;
        }
        int span = Math.max(1, majorSpan);
        if (currentIndex < 0 || currentIndex >= itemCount) {
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP
                    || keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT
                    || keyCode == GLFW.GLFW_KEY_HOME || keyCode == GLFW.GLFW_KEY_END) {
                return 0;
            }
            return Integer.MIN_VALUE;
        }
        return switch (keyCode) {
            case GLFW.GLFW_KEY_HOME -> 0;
            case GLFW.GLFW_KEY_END -> itemCount - 1;
            case GLFW.GLFW_KEY_RIGHT -> columnMajor
                    ? Math.min(itemCount - 1, currentIndex + span)
                    : Math.min(itemCount - 1, currentIndex + 1);
            case GLFW.GLFW_KEY_LEFT -> columnMajor
                    ? Math.max(0, currentIndex - span)
                    : Math.max(0, currentIndex - 1);
            case GLFW.GLFW_KEY_DOWN -> columnMajor
                    ? Math.min(itemCount - 1, currentIndex + 1)
                    : Math.min(itemCount - 1, currentIndex + span);
            case GLFW.GLFW_KEY_UP -> columnMajor
                    ? Math.max(0, currentIndex - 1)
                    : Math.max(0, currentIndex - span);
            default -> Integer.MIN_VALUE;
        };
    }

    // ==================== 7. 程序化 2D 矢量几何绘制引擎 ====================

    public static void drawBackdrop(GuiGraphics g, int screenW, int screenH, long openedAtMs) {
        float fade = 1.0f;
        if (!isMotionDisabled() && openedAtMs > 0L) {
            float t = Mth.clamp((Util.getMillis() - openedAtMs) / 115.0f, 0.0f, 1.0f);
            float inv = 1.0f - t;
            fade = 1.0f - inv * inv * inv;
        }
        drawBackdrop(g, screenW, screenH, fade);
    }

    public static void drawBackdrop(GuiGraphics g, int screenW, int screenH, ModalTransition transition) {
        registerActiveTransition(transition);
        drawBackdrop(g, screenW, screenH, transition != null ? transition.alpha() : 1.0f);
    }

    public static void drawBackdrop(GuiGraphics g, int screenW, int screenH, float modalAlpha) {
        float fade = Mth.clamp(modalAlpha, 0.0f, 1.0f);
        if (fade <= 0.002f) {
            return;
        }
        float baseAlpha = (((BACKDROP_DIM >>> 24) & 0xFF) / 255.0f) * fade;
        float vignetteExtra = (0x2A / 255.0f) * fade;
        NocturnalUiMotion.drawDitheredBackdrop(g, screenW, screenH, baseAlpha, vignetteExtra);
    }

    /**
     * 绘制午夜摩洛哥皮革 + 6px 精确 {@link NocturnalUiMotion#CHAMFER_INSET_K} 双层拉丝黄铜主匣体 +
     * 26px 顶部深色黄铜铭牌标题栏 + 四角内凹铆钉花饰 + 右上关闭/返回微钮。
     */
    public static void drawModalFrame(
            GuiGraphics g,
            Font font,
            Rect modal,
            Rect closeBtn,
            Component title,
            boolean closeIsReturn,
            int mouseX,
            int mouseY
    ) {
        float x = modal.x();
        float y = modal.y();
        float w = modal.w();
        float h = modal.h();
        float c = MAIN_CHAMFER;

        VectorBatch geo = VectorBatch.begin(g);
        // 1) 多层柔和底缘环境投影
        int shadowSteps = isLowMotion() ? 1 : 4;
        for (int i = shadowSteps; i >= 1; i--) {
            float sp = i * 2.0f;
            int sa = Math.round(34.0f * (shadowSteps + 1 - i) / (float) shadowSteps);
            geo.fillChamferOctagon(
                    x - sp * 0.45f, y + sp * 0.65f + 1.0f, w + sp * 0.9f, h + sp * 0.6f,
                    NocturnalUiMotion.outerChamfer(c, sp * 0.45f), sa << 24);
        }

        // 2) 主匣体摩洛哥深蓝皮革渐变底（Level 0）
        geo.fillChamferGradientOctagon(x, y, w, h, c, LEATHER_TOP, LEATHER_BOTTOM);

        // 3) 顶部 26px 深色黄铜铭牌标题横梁（精确内缩切角）
        float crownC = NocturnalUiMotion.innerChamfer(c, 1.0f);
        geo.topCrownOctagonV(x + 1.0f, y + 1.0f, w - 2.0f, HEADER_HEIGHT - 1.0f, crownC,
                HEADER_BG, 0xFF0A1020);
        // 皮革顶缘微弱冷蓝光泽过渡
        geo.rectV(x + 2.0f, y + HEADER_HEIGHT, x + w - 2.0f, y + HEADER_HEIGHT + 14.0f, LEATHER_SHEEN, 0x00121C32);

        // 4) 标题横梁底缘双线黄铜分割与中心小菱形锁扣
        float hy = y + HEADER_HEIGHT;
        geo.rect(x + 3.0f, hy - 0.5f, x + w - 3.0f, hy + 0.5f, 0xBBD0A658);
        geo.rect(x + 6.0f, hy + 1.5f, x + w - 6.0f, hy + 2.1f, 0x558A6A35);
        geo.rect(x + 3.0f, hy + 0.5f, x + w - 3.0f, hy + 1.5f, 0x66000000);
        float cx = x + w * 0.5f;
        geo.diamond(cx, hy + 0.5f, 2.8f, 2.8f, BRASS_HI);

        // 5) 6px 精确 CHAMFER_INSET_K 双层拉丝黄铜外框 + 内缩 2.5px 暗铜内衬框
        geo.strokeChamferOctagonRing(x, y, w, h, c, 1.15f, BRASS_HI, BRASS, BRASS_DARK);
        float innerInset = 2.5f;
        geo.strokeChamferOctagonRing(
                x + innerInset, y + innerInset, w - innerInset * 2.0f, h - innerInset * 2.0f,
                NocturnalUiMotion.innerChamfer(c, innerInset), 0.72f,
                BRASS_INNER, BRASS_INNER, 0x4C47371F);

        // 6) 四角内凹黄铜花饰（Art Deco 阶梯角花 + 底座菱形微铆钉）
        drawCornerFlourish(geo, x + 5.5f, y + 5.5f, 1.0f, 1.0f);
        drawCornerFlourish(geo, x + w - 5.5f, y + 5.5f, -1.0f, 1.0f);
        drawCornerFlourish(geo, x + 5.5f, y + h - 5.5f, 1.0f, -1.0f);
        drawCornerFlourish(geo, x + w - 5.5f, y + h - 5.5f, -1.0f, -1.0f);

        // 7) 标题两侧 Art Deco 阶梯饰翼
        String cleanTitle = TrainHudChrome.cleanPlainText(title);
        int titleW = font.width(cleanTitle);
        float wingGap = titleW * 0.5f + 10.0f;
        float wingLen = Math.min(38.0f, Math.max(0.0f, (w * 0.5f - 32.0f) - wingGap));
        if (wingLen >= 8.0f) {
            drawHeaderWings(geo, cx, y + HEADER_HEIGHT * 0.5f, wingGap, wingLen);
        }

        // 8) 右上关闭/返回黄铜微钮
        boolean closeHover = closeBtn.contains(mouseX, mouseY);
        int cbBg = closeHover ? 0xCC293B62 : 0x880B1222;
        int cbTopBdr = closeHover ? BRASS_HI : 0x998A6A35;
        int cbMidBdr = closeHover ? BRASS : 0x888A6A35;
        int cbBotBdr = closeHover ? BRASS_DIM : 0x6647371F;
        geo.fillChamferOctagon(closeBtn.x(), closeBtn.y(), closeBtn.w(), closeBtn.h(), 2.5f, cbBg);
        geo.strokeChamferOctagonRing(closeBtn.x(), closeBtn.y(), closeBtn.w(), closeBtn.h(),
                2.5f, 0.85f, cbTopBdr, cbMidBdr, cbBotBdr);
        drawCloseOrReturnVectorGlyph(geo, closeBtn, closeIsReturn, closeHover);
        geo.end();

        // 居中香槟金标题（1.0f 整数像素 + alpha >= 8 守卫）
        NocturnalUiMotion.drawSafeString(g, font, cleanTitle,
                Math.round(cx - titleW * 0.5f), modal.y() + (HEADER_HEIGHT - 8) / 2, TEXT_CHAMPAGNE, true);
    }

    private static void drawCloseOrReturnVectorGlyph(
            VectorBatch geo, Rect closeBtn, boolean closeIsReturn, boolean hovered) {
        float bcx = closeBtn.x() + closeBtn.w() * 0.5f;
        float bcy = closeBtn.y() + closeBtn.h() * 0.5f;
        int col = hovered ? BRASS_HI : TEXT_CHAMPAGNE;
        int shd = 0x66000000;

        if (closeIsReturn) {
            // Crisp 7x6px left-pointing return chevron + horizontal tail + subtle return hook (1.15f thick)
            float tipX = bcx - 3.3f;
            float armX = bcx - 0.5f;
            float tailX = bcx + 3.4f;
            // Drop shadow pass (+0.55f Y)
            geo.line(tipX, bcy + 0.55f, armX, bcy - 2.8f + 0.55f, 1.15f, shd);
            geo.line(tipX, bcy + 0.55f, armX, bcy + 2.8f + 0.55f, 1.15f, shd);
            geo.line(tipX + 0.6f, bcy + 0.55f, tailX, bcy + 0.55f, 1.15f, shd);
            geo.line(tailX, bcy + 0.55f, tailX, bcy - 1.7f + 0.55f, 1.10f, shd);
            // Foreground antique-brass / champagne pass
            geo.line(tipX, bcy, armX, bcy - 2.8f, 1.15f, col);
            geo.line(tipX, bcy, armX, bcy + 2.8f, 1.15f, col);
            geo.line(tipX + 0.6f, bcy, tailX, bcy, 1.15f, col);
            geo.line(tailX, bcy, tailX, bcy - 1.7f, 1.10f, col);
        } else {
            // Crisp 6x6px diagonal 'x' cross centered inside closeBtn (1.15f thick)
            float r = 2.85f;
            geo.line(bcx - r, bcy - r + 0.55f, bcx + r, bcy + r + 0.55f, 1.15f, shd);
            geo.line(bcx + r, bcy - r + 0.55f, bcx - r, bcy + r + 0.55f, 1.15f, shd);
            geo.line(bcx - r, bcy - r, bcx + r, bcy + r, 1.15f, col);
            geo.line(bcx + r, bcy - r, bcx - r, bcy + r, 1.15f, col);
        }
    }

    private static void drawCornerFlourish(VectorBatch geo, float ox, float oy, float dx, float dy) {
        int hi = dy > 0.0f ? BRASS_HI : BRASS;
        int mid = 0x88A88344;
        geo.line(ox, oy + dy * 3.0f, ox, oy + dy * 10.5f, 0.8f, mid);
        geo.line(ox + dx * 3.0f, oy, ox + dx * 10.5f, oy, 0.8f, mid);
        geo.line(ox + dx * 2.2f, oy + dy * 4.5f, ox + dx * 2.2f, oy + dy * 8.0f, 0.65f, BRASS_INNER);
        geo.line(ox + dx * 4.5f, oy + dy * 2.2f, ox + dx * 8.0f, oy + dy * 2.2f, 0.65f, BRASS_INNER);
        geo.diamond(ox + dx * 2.3f, oy + dy * 2.3f + 0.35f, 2.0f, 2.0f, BRASS_DARK);
        geo.diamond(ox + dx * 2.3f, oy + dy * 2.3f, 1.45f, 1.45f, hi);
    }

    private static void drawHeaderWings(VectorBatch geo, float cx, float cy, float gap, float len) {
        for (int side = -1; side <= 1; side += 2) {
            float s = cx + side * gap;
            float e = s + side * len;
            geo.quad(s, cy - 0.45f, 0xBBD0A658, e, cy - 0.45f, 0x00D0A658,
                    e, cy + 0.45f, 0x00D0A658, s, cy + 0.45f, 0xBBD0A658);
            for (int k = 0; k < 3; k++) {
                float sx = s + side * (3.0f + k * 3.5f);
                float hh = 2.8f - k * 0.7f;
                int a = Math.round(180 * (1.0f - k * 0.25f));
                geo.line(sx, cy - hh, sx, cy + hh, 0.8f, (a << 24) | 0xD0A658);
            }
            geo.diamond(s, cy, 1.8f, 1.8f, BRASS_HI);
        }
    }

    /**
     * 双阶段界面步骤面包屑胶囊（{@code ① 锁定乘员 ▸ ② 指认身份}，在 Phase 1 点击步骤 ① 可退回重选）。
     */
    public static void drawPhaseBreadcrumb(
            GuiGraphics g,
            Font font,
            Rect bar,
            int phase,
            Component stepOneLabel,
            Component stepTwoLabel,
            int mouseX,
            int mouseY
    ) {
        int midX = bar.x() + bar.w() / 2;
        int pillW = (bar.w() - 16) / 2;
        Rect pill1 = new Rect(bar.x(), bar.y(), pillW, bar.h());
        Rect pill2 = new Rect(bar.right() - pillW, bar.y(), pillW, bar.h());

        boolean step1Hover = phase == 1 && pill1.contains(mouseX, mouseY);

        VectorBatch geo = VectorBatch.begin(g);
        int p1Top = phase == 0 ? 0xD81E2E52 : (step1Hover ? 0xCC243760 : 0x99111B31);
        int p1Bot = phase == 0 ? 0xE6131F3A : (step1Hover ? 0xD8172542 : 0xAA0A1120);
        int p1BdrTop = phase == 0 ? BRASS_HI : (step1Hover ? BRASS_HI : 0x778A6A35);
        int p1BdrBot = phase == 0 ? BRASS_DIM : (step1Hover ? BRASS : 0x558A6A35);
        geo.fillChamferGradientOctagon(pill1.x(), pill1.y(), pill1.w(), pill1.h(), 2.5f, p1Top, p1Bot);
        geo.strokeChamferOctagonRing(pill1.x(), pill1.y(), pill1.w(), pill1.h(), 2.5f, 0.85f,
                p1BdrTop, phase == 0 ? BRASS : p1BdrTop, p1BdrBot);

        int p2Top = phase == 1 ? 0xD81E2E52 : 0x770C1324;
        int p2Bot = phase == 1 ? 0xE6131F3A : 0x88080D19;
        int p2BdrTop = phase == 1 ? BRASS_HI : 0x448A6A35;
        int p2BdrBot = phase == 1 ? BRASS_DIM : 0x3847371F;
        geo.fillChamferGradientOctagon(pill2.x(), pill2.y(), pill2.w(), pill2.h(), 2.5f, p2Top, p2Bot);
        geo.strokeChamferOctagonRing(pill2.x(), pill2.y(), pill2.w(), pill2.h(), 2.5f, 0.85f,
                p2BdrTop, phase == 1 ? BRASS : p2BdrTop, p2BdrBot);
        geo.end();

        String s1 = truncatePlain(font, TrainHudChrome.cleanPlainText(stepOneLabel), pill1.w() - 10);
        String s2 = truncatePlain(font, TrainHudChrome.cleanPlainText(stepTwoLabel), pill2.w() - 10);
        int c1 = phase == 0 ? BRASS_HI : (step1Hover ? TEXT_CHAMPAGNE : TEXT_SECONDARY);
        int c2 = phase == 1 ? BRASS_HI : TEXT_MUTED;

        NocturnalUiMotion.drawSafeString(g, font, s1,
                pill1.x() + (pill1.w() - font.width(s1)) / 2, pill1.y() + (pill1.h() - 8) / 2, c1, false);
        NocturnalUiMotion.drawSafeString(g, font, "\u25B8",
                midX - font.width("\u25B8") / 2, bar.y() + (bar.h() - 8) / 2,
                phase == 1 ? BRASS : BRASS_DIM, false);
        NocturnalUiMotion.drawSafeString(g, font, s2,
                pill2.x() + (pill2.w() - font.width(s2)) / 2, pill2.y() + (pill2.h() - 8) / 2, c2, false);
    }

    /**
     * 配置无边框 {@link EditBox} 以嵌入内凹式暗色搜索槽。
     */
    public static EditBox createSearchEditBox(Font font, Rect editBounds, Component placeholder) {
        EditBox box = new EditBox(font, editBounds.x(), editBounds.y(), editBounds.w(), editBounds.h(), Component.empty());
        box.setBordered(false);
        box.setMaxLength(48);
        SEARCH_BOX_HINTS.put(box, TrainHudChrome.cleanPlainText(placeholder));
        box.setTextColor(TEXT_CHAMPAGNE);
        box.setTextColorUneditable(TEXT_MUTED);
        return box;
    }

    /**
     * 绘制内凹式暗色拼音搜索槽（左侧几何放大镜微标 + 聚焦亮铜边框 / 无匹配柔和暗绯红描边 + 右侧清空按钮）。
     */
    public static void drawSearchWell(
            GuiGraphics g,
            Font font,
            Rect well,
            Rect clearHit,
            @Nullable EditBox box,
            boolean noMatch,
            int mouseX,
            int mouseY
    ) {
        boolean focused = box != null && box.isFocused();
        boolean hasText = box != null && !box.getValue().isEmpty();
        if (box != null) {
            int baseTxt = noMatch ? TEXT_DANGER_SOFT : TEXT_CHAMPAGNE;
            int safeTxt = NocturnalUiMotion.withSafeTextAlpha(baseTxt, NocturnalUiMotion.currentUiAlpha());
            if (NocturnalUiMotion.isRenderableTextAlpha(safeTxt)) {
                box.setTextColor(safeTxt);
            }
        }

        int border = noMatch ? SEARCH_BORDER_EMPTY : (focused ? SEARCH_BORDER_FOCUS : SEARCH_BORDER_IDLE);
        int bgTop = noMatch ? 0xC01A0B10 : SEARCH_WELL_BG;
        int bgBot = noMatch ? 0xB412080C : 0xA4080D1B;
        float c = 2.5f;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(well.x(), well.y(), well.w(), well.h(), c, bgTop, bgBot);
        float ic = NocturnalUiMotion.innerChamfer(c, 0.85f);
        geo.rectV(well.x() + 0.85f + ic, well.y() + 0.85f, well.right() - 0.85f - ic, well.y() + 2.5f,
                0x58000000, 0x00000000);
        geo.strokeChamferOctagonRing(well.x(), well.y(), well.w(), well.h(), c, focused ? 1.0f : 0.85f,
                border, border, border);

        // 左侧几何放大镜微图标（零贴图）
        float gx = well.x() + 8.5f;
        float gy = well.y() + well.h() * 0.5f - 0.6f;
        int iconColor = noMatch ? SEARCH_BORDER_EMPTY : (focused ? BRASS_HI : BRASS_DIM);
        geo.ring(gx, gy, 2.3f, 3.25f, 10, iconColor);
        geo.line(gx + 2.1f, gy + 2.1f, gx + 4.4f, gy + 4.4f, 1.05f, iconColor);
        geo.end();

        if (box != null && !hasText && !focused) {
            String hintText = SEARCH_BOX_HINTS.get(box);
            if (hintText != null && !hintText.isEmpty()) {
                String fitHint = truncatePlain(font, hintText, Math.max(20, box.getWidth() - 2));
                NocturnalUiMotion.drawSafeString(g, font, fitHint, box.getX(), box.getY(), 0xFF6C7488, true);
            }
        }

        if (hasText) {
            boolean clearHover = clearHit.contains(mouseX, mouseY);
            String xGlyph = "\u00D7";
            NocturnalUiMotion.drawSafeString(g, font, xGlyph,
                    clearHit.x() + (clearHit.w() - font.width(xGlyph)) / 2,
                    clearHit.y() + (clearHit.h() - 8) / 2, clearHover ? BRASS_HI : TEXT_MUTED, false);
        }
    }

    /**
     * 绘制顶部四大阵营快捷筛选胶囊条（{@code 全部} / {@code 乘客} / {@code 杀手} / {@code 中立} + 对应阵营代表色菱形指示点）。
     */
    public static void drawFactionCapsules(
            GuiGraphics g,
            Font font,
            List<Rect> capsuleRects,
            RoleFactionFilter activeFilter,
            int[] counts,
            int mouseX,
            int mouseY
    ) {
        RoleFactionFilter[] filters = RoleFactionFilter.values();
        int n = Math.min(filters.length, capsuleRects.size());
        VectorBatch geo = VectorBatch.begin(g);
        for (int i = 0; i < n; i++) {
            Rect r = capsuleRects.get(i);
            RoleFactionFilter f = filters[i];
            boolean active = f == activeFilter;
            boolean hover = r.contains(mouseX, mouseY);
            int top = active ? 0xE01F3056 : (hover ? 0xC4162442 : 0x8C0A1120);
            int bot = active ? 0xEC131F3A : (hover ? 0xD00E182E : 0x99060B15);
            int bdr = active ? f.accentColor : (hover ? BRASS : 0x558A6A35);
            geo.fillChamferGradientOctagon(r.x(), r.y(), r.w(), r.h(), 2.0f, top, bot);
            geo.strokeChamferOctagonRing(r.x(), r.y(), r.w(), r.h(), 2.0f, active ? 1.0f : 0.78f, bdr, bdr, bdr);
        }
        geo.end();

        for (int i = 0; i < n; i++) {
            Rect r = capsuleRects.get(i);
            RoleFactionFilter f = filters[i];
            boolean active = f == activeFilter;
            boolean hover = r.contains(mouseX, mouseY);
            String label = Component.translatable(f.translationKey).getString();
            int count = (counts != null && i < counts.length) ? counts[i] : -1;
            String full = count >= 0 ? (label + " " + count) : label;
            if (font.width(full) > r.w() - 13) {
                full = label;
            }
            int tw = font.width(full);
            int contentW = 6 + tw;
            int startX = r.x() + (r.w() - contentW) / 2;
            int diamondCx = startX + 2;
            int diamondCy = r.y() + r.h() / 2;
            TrainHudChrome.drawMicroDiamond(g, diamondCx, diamondCy, NocturnalUiMotion.modulateArgb(f.accentColor));
            int textColor = active ? TEXT_CHAMPAGNE : (hover ? 0xFFDAD2BE : TEXT_SECONDARY);
            NocturnalUiMotion.drawSafeString(g, font, full, startX + 6, r.y() + (r.h() - 8) / 2, textColor, false);
        }
    }

    /**
     * 绘制 Level -1 内凹绒布内容托盘底框（含正弦波防伪吉洛施暗纹、顶部内凹暗影与精确 {@link NocturnalUiMotion#CHAMFER_INSET_K} 沉槽细边）。
     */
    public static void drawRecessedTray(GuiGraphics g, Rect tray) {
        NocturnalUiMotion.drawRecessedVelvetWell(
                g, tray.x(), tray.y(), tray.w(), tray.h(), 3.0f, TRAY_BG_TOP, TRAY_BG_BOTTOM, TRAY_BORDER);
    }

    /**
     * 绘制 44×54 切角深蓝黄铜乘员肖像牌（PlayerCard）：
     * 精确 {@link NocturnalUiMotion#CHAMFER_INSET_K} 斜切外框 + 24×24 高清头像黄铜内凹相框 +
     * HSL 保色相徽签提亮 + 整数像素玩家名与底部注记签。
     */
    public static void drawPlayerCard(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            @Nullable ResourceLocation skinTexture,
            String playerName,
            @Nullable String badgeText,
            int badgeAccentColor,
            boolean hovered,
            boolean selected,
            boolean dimmed,
            float liftPx
    ) {
        float fy = y - liftPx;
        int topBg = selected ? 0xF4253B6B : (hovered ? 0xF21E3159 : 0xEA14203B);
        int botBg = selected ? 0xF8162547 : (hovered ? 0xF6121E38 : 0xF00B1223);
        int bdrTop = selected ? BRASS_HI : (hovered ? BRASS_HI : 0xAA8A6A35);
        int bdrMid = selected ? BRASS_HI : (hovered ? BRASS : 0x998A6A35);
        int bdrBot = selected ? BRASS : (hovered ? BRASS_DIM : 0x7747371F);
        float c = 3.0f;
        float bdrT = (hovered || selected) ? 1.05f : 0.85f;

        int resolvedBadgeAccent = badgeAccentColor != 0
                ? NocturnalUiMotion.liftColorHsl(badgeAccentColor, 0.54f, 0.22f, 0.88f)
                : 0;

        VectorBatch geo = VectorBatch.begin(g);
        if (hovered || selected) {
            geo.fillChamferGradientOctagon(x - 1.0f, fy + 1.5f, w + 2.0f, h + 1.5f,
                    NocturnalUiMotion.outerChamfer(c, 1.0f), 0x38000000, 0x18000000);
        }
        geo.fillChamferGradientOctagon(x, fy, w, h, c, topBg, botBg);

        // 顶部 1.3px 状态装饰细楣（贴合内切角）
        int crownColor = selected ? BRASS_HI : (resolvedBadgeAccent != 0 ? resolvedBadgeAccent : 0x66D0A658);
        float crownXPad = bdrT + NocturnalUiMotion.innerChamfer(c, bdrT);
        geo.rect(x + crownXPad, fy + bdrT, x + w - crownXPad, fy + bdrT + 1.3f, crownColor);
        geo.strokeChamferOctagonRing(x, fy, w, h, c, bdrT, bdrTop, bdrMid, bdrBot);

        // 24×24 头像内凹黄铜相框
        int faceSize = PLAYER_FACE_SIZE;
        int faceX = x + (w - faceSize) / 2;
        int faceY = Math.round(fy) + 5;
        geo.fillChamferOctagon(faceX - 1.5f, faceY - 1.5f, faceSize + 3.0f, faceSize + 3.0f, 1.2f, 0xCC060A14);
        int frameTop = (hovered || selected) ? BRASS_HI : 0x888A6A35;
        int frameBot = (hovered || selected) ? BRASS_DIM : 0x6647371F;
        geo.strokeChamferOctagonRing(faceX - 1.5f, faceY - 1.5f, faceSize + 3.0f, faceSize + 3.0f, 1.2f, 0.78f,
                frameTop, (hovered || selected) ? BRASS : frameTop, frameBot);

        // 底部徽签暗色条带
        if (badgeText != null && !badgeText.isEmpty()) {
            int pillBg = resolvedBadgeAccent != 0
                    ? TrainHudChrome.withFixedAlpha(resolvedBadgeAccent, 0x2C)
                    : 0x44080D19;
            float ic = NocturnalUiMotion.innerChamfer(c, 1.5f);
            geo.bottomCrownOctagonV(x + 1.5f, fy + h - 11.5f, w - 3.0f, 10.0f, ic, pillBg, pillBg);
            geo.rect(x + 4.0f, fy + h - 12.0f, x + w - 4.0f, fy + h - 11.3f, 0x388A6A35);
        }
        geo.end();

        float uiAlpha = NocturnalUiMotion.currentUiAlpha();
        if (skinTexture != null && (!dimmed || hovered || selected)) {
            if (uiAlpha > 0.01f) {
                g.flush();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, uiAlpha);
                try {
                    PlayerFaceRenderer.draw(g, skinTexture, faceX, faceY, PLAYER_FACE_SIZE);
                    g.flush();
                } finally {
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                    RenderSystem.disableBlend();
                }
            }
        } else if (uiAlpha > 0.01f) {
            g.fill(faceX, faceY, faceX + PLAYER_FACE_SIZE, faceY + PLAYER_FACE_SIZE,
                    NocturnalUiMotion.modulateArgb(0xFF2B3347));
        }

        // 玩家名（1.0f 整数像素对齐，alpha >= 8 守卫）
        String cleanName = playerName == null ? "" : StringUtil.stripColor(playerName);
        String shortName = truncatePlain(font, cleanName, w - 4);
        int nameY = Math.round(fy) + 32;
        int nameColor = (hovered || selected) ? BRASS_HI : TEXT_CHAMPAGNE;
        NocturnalUiMotion.drawSafeString(g, font, shortName,
                x + (w - font.width(shortName)) / 2, nameY, nameColor, false);

        // 底部状态/猜测小签
        if (badgeText != null && !badgeText.isEmpty()) {
            String shortBadge = truncatePlain(font, badgeText, w - 6);
            int badgeY = Math.round(fy) + h - 10;
            int bColor = resolvedBadgeAccent != 0 ? resolvedBadgeAccent : TEXT_MUTED;
            NocturnalUiMotion.drawSafeString(g, font, shortBadge,
                    x + (w - font.width(shortBadge)) / 2, badgeY, bColor, false);
        }
    }

    /**
     * 绘制带称号行的 72×62（紧凑 72×60）切角深蓝黄铜乘员卷宗卡（TitledPlayerCard）：
     * 与 {@link #drawPlayerCard} 共享午夜摩洛哥深蓝皮革、拉丝黄铜外框、凹槽头像框与底部注记条，
     * 在头像与玩家名之间居中呈现彩色称号（无称号时玩家名自动居中对齐）。
     */
    public static void drawTitledPlayerCard(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            @Nullable ResourceLocation skinTexture,
            @Nullable Component titleComponent,
            String playerName,
            @Nullable String badgeText,
            int badgeAccentColor,
            boolean hovered,
            boolean selected,
            boolean dimmed,
            float liftPx
    ) {
        float fy = y - liftPx;
        int topBg = selected ? 0xF4253B6B : (hovered ? 0xF21E3159 : 0xEA14203B);
        int botBg = selected ? 0xF8162547 : (hovered ? 0xF6121E38 : 0xF00B1223);
        int bdrTop = selected ? BRASS_HI : (hovered ? BRASS_HI : 0xAA8A6A35);
        int bdrMid = selected ? BRASS_HI : (hovered ? BRASS : 0x998A6A35);
        int bdrBot = selected ? BRASS : (hovered ? BRASS_DIM : 0x7747371F);
        float c = 3.0f;
        float bdrT = (hovered || selected) ? 1.05f : 0.85f;

        int resolvedBadgeAccent = badgeAccentColor != 0
                ? NocturnalUiMotion.liftColorHsl(badgeAccentColor, 0.54f, 0.22f, 0.88f)
                : 0;

        int faceSize = TITLED_PLAYER_FACE_SIZE;
        int faceX = x + (w - faceSize) / 2;
        int faceY = Math.round(fy) + (h >= TITLED_PLAYER_CARD_H ? 6 : 5);

        VectorBatch geo = VectorBatch.begin(g);
        if (hovered || selected) {
            geo.fillChamferGradientOctagon(x - 1.0f, fy + 1.5f, w + 2.0f, h + 1.5f,
                    NocturnalUiMotion.outerChamfer(c, 1.0f), 0x38000000, 0x18000000);
        }
        geo.fillChamferGradientOctagon(x, fy, w, h, c, topBg, botBg);

        int crownColor = selected ? BRASS_HI : (resolvedBadgeAccent != 0 ? resolvedBadgeAccent : 0x66D0A658);
        float crownXPad = bdrT + NocturnalUiMotion.innerChamfer(c, bdrT);
        geo.rect(x + crownXPad, fy + bdrT, x + w - crownXPad, fy + bdrT + 1.3f, crownColor);
        geo.strokeChamferOctagonRing(x, fy, w, h, c, bdrT, bdrTop, bdrMid, bdrBot);

        // 20×20 头像内凹黄铜相框
        geo.fillChamferOctagon(faceX - 1.5f, faceY - 1.5f, faceSize + 3.0f, faceSize + 3.0f, 1.2f, 0xCC060A14);
        int frameTop = (hovered || selected) ? BRASS_HI : 0x888A6A35;
        int frameBot = (hovered || selected) ? BRASS_DIM : 0x6647371F;
        geo.strokeChamferOctagonRing(faceX - 1.5f, faceY - 1.5f, faceSize + 3.0f, faceSize + 3.0f, 1.2f, 0.78f,
                frameTop, (hovered || selected) ? BRASS : frameTop, frameBot);

        // 底部徽签暗色条带
        if (badgeText != null && !badgeText.isEmpty()) {
            int pillBg = resolvedBadgeAccent != 0
                    ? TrainHudChrome.withFixedAlpha(resolvedBadgeAccent, 0x2C)
                    : 0x44080D19;
            float ic = NocturnalUiMotion.innerChamfer(c, 1.5f);
            geo.bottomCrownOctagonV(x + 1.5f, fy + h - 11.5f, w - 3.0f, 10.0f, ic, pillBg, pillBg);
            geo.rect(x + 4.0f, fy + h - 12.0f, x + w - 4.0f, fy + h - 11.3f, 0x388A6A35);
        }
        geo.end();

        float uiAlpha = NocturnalUiMotion.currentUiAlpha();
        if (skinTexture != null && (!dimmed || hovered || selected)) {
            if (uiAlpha > 0.01f) {
                g.flush();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, uiAlpha);
                try {
                    PlayerFaceRenderer.draw(g, skinTexture, faceX, faceY, faceSize);
                    g.flush();
                } finally {
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                    RenderSystem.disableBlend();
                }
            }
        } else if (uiAlpha > 0.01f) {
            g.fill(faceX, faceY, faceX + faceSize, faceY + faceSize,
                    NocturnalUiMotion.modulateArgb(0xFF2B3347));
        }

        boolean tall = h >= TITLED_PLAYER_CARD_H;
        String cleanName = playerName == null ? "" : StringUtil.stripColor(playerName);
        String shortName = truncatePlain(font, cleanName, w - 6);
        int nameColor = (hovered || selected) ? BRASS_HI : TEXT_CHAMPAGNE;

        if (titleComponent != null) {
            Component fittedTitle = CrewTitleHelper.truncateStyled(font, titleComponent, w - 6);
            int titleY = Math.round(fy) + (tall ? 29 : 28);
            NocturnalUiMotion.drawSafeString(g, font, fittedTitle,
                    x + (w - font.width(fittedTitle)) / 2, titleY, TEXT_SECONDARY, true);
            int nameY = Math.round(fy) + (tall ? 39 : 38);
            NocturnalUiMotion.drawSafeString(g, font, shortName,
                    x + (w - font.width(shortName)) / 2, nameY, nameColor, false);
        } else {
            int nameY = Math.round(fy) + (tall ? 34 : 33);
            NocturnalUiMotion.drawSafeString(g, font, shortName,
                    x + (w - font.width(shortName)) / 2, nameY, nameColor, false);
        }

        if (badgeText != null && !badgeText.isEmpty()) {
            String shortBadge = truncatePlain(font, badgeText, w - 6);
            int badgeY = Math.round(fy) + h - 10;
            int bColor = resolvedBadgeAccent != 0 ? resolvedBadgeAccent : TEXT_MUTED;
            NocturnalUiMotion.drawSafeString(g, font, shortBadge,
                    x + (w - font.width(shortBadge)) / 2, badgeY, bColor, false);
        }
    }

    /**
     * 绘制 96×28 横版职业车票存根卡（RoleStubCard）：
     * 右侧半圆撕票缺口 + 撕票虚线 + 左侧 3.5px HSL 保色相提亮角色识别竖条 + 精确斜切铜边。
     */
    public static void drawRoleStubCard(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            @Nullable SRERole role,
            Component displayLabel,
            boolean hovered,
            boolean selected,
            float hoverT
    ) {
        float lift = isLowMotion() ? 0.0f : (hoverT * 1.0f);
        float fy = y - lift;
        float t = Mth.clamp(hoverT, 0.0f, 1.0f);

        // Level +1 HSL Chroma-Preserving Faction Brightener: keeps deep killer crimson vivid & readable
        int liftedRoleRgb = role != null
                ? NocturnalUiMotion.liftColorHsl(role.color(), 0.54f, 0.68f, 0.88f)
                : 0xFF7E8AA6;
        int topPaper = selected ? 0xFF2B3F6E : TrainHudChrome.lerpColor(ROLE_PAPER_TOP, ROLE_HOVER_TOP, t);
        int botPaper = selected ? 0xFF1A294B : TrainHudChrome.lerpColor(ROLE_PAPER_BOTTOM, ROLE_HOVER_BOTTOM, t);
        int border = selected ? BRASS_HI : TrainHudChrome.lerpColor(0x888A6A35, BRASS_HI, t);

        float c = 2.5f;
        float bdrT = (selected || hovered) ? 1.0f : 0.85f;
        float notchR = 3.2f;
        float notchCy = fy + h * 0.5f;

        VectorBatch geo = VectorBatch.begin(g);
        if (t > 0.05f || selected) {
            geo.fillChamferGradientOctagon(x - 0.8f, fy + 1.2f, w + 1.6f, h + 1.0f,
                    NocturnalUiMotion.outerChamfer(c, 0.8f), 0x32000000, 0x14000000);
        }
        // 票面底纸
        geo.fillChamferGradientOctagon(x, fy, w, h, c, topPaper, botPaper);

        // 左侧 3.5px 角色专属识别色带（精确内切角贴合外框）
        float spineC = NocturnalUiMotion.innerChamfer(c, bdrT);
        geo.leftSpine(x + bdrT, fy + bdrT, 3.5f, h - bdrT * 2.0f, spineC,
                liftedRoleRgb, TrainHudChrome.lerpColor(liftedRoleRgb, 0xFF000000, 0.25f));
        geo.rect(x + bdrT + 3.5f, fy + 2.0f, x + bdrT + 4.2f, fy + h - 2.0f, 0x38FFFFFF);

        // 右侧撕票虚线（x + w - 9）与右缘内挖半圆撕票缺口
        float perfX = x + w - 9.0f;
        int perfColor = selected || hovered ? 0x88F4D894 : 0x488A6A35;
        for (float py = fy + 4.0f; py < fy + h - 4.0f; py += 3.6f) {
            geo.rect(perfX - 0.4f, py, perfX + 0.4f, Math.min(fy + h - 3.5f, py + 1.8f), perfColor);
        }
        // 半圆缺口内凹暗槽 + 铜边弧线
        geo.halfDiscLeft(x + w, notchCy, notchR + 0.6f, TRAY_BG_BOTTOM);
        geo.halfRingLeft(x + w, notchCy, notchR - 0.25f, notchR + 0.6f, 8, border);

        // 精确 CHAMFER_INSET_K 外切角细框（避开右侧半圆缺口区）
        geo.stubOutlineWithRightNotch(x, fy, w, h, c, notchR + 0.35f, bdrT, border);
        geo.end();

        // 整数像素锐利角色标题
        String rawText = TrainHudChrome.cleanPlainText(displayLabel);
        int availTextW = Math.max(24, w - 18);
        String shown = truncatePlain(font, rawText, availTextW);
        int textX = x + 8;
        int textY = Math.round(fy) + (h - 8) / 2;
        int textColor = (hovered || selected) ? BRASS_HI : TEXT_CHAMPAGNE;
        NocturnalUiMotion.drawSafeString(g, font, shown, textX, textY, textColor, true);
    }

    /**
     * 绘制横向剪裁视口的边缘渐隐暗角、可点击微型黄铜箭头 {@code ‹ / ›} 与 2px 底缘拉丝黄铜比例滑轨。
     */
    public static void drawHorizontalScrollChrome(
            GuiGraphics g,
            Font font,
            Rect viewport,
            Rect progressRail,
            float scrollX,
            float maxScrollX,
            int contentWidth,
            int mouseX,
            int mouseY
    ) {
        if (maxScrollX <= 0.5f) {
            return;
        }
        boolean canLeft = scrollX > 1.0f;
        boolean canRight = scrollX < maxScrollX - 1.0f;
        int fadeW = 14;

        VectorBatch geo = VectorBatch.begin(g);
        if (canLeft) {
            geo.rectH(viewport.x(), viewport.y(), viewport.x() + fadeW, viewport.bottom(), 0xCC060A14, 0x00060A14);
        }
        if (canRight) {
            geo.rectH(viewport.right() - fadeW, viewport.y(), viewport.right(), viewport.bottom(), 0x00060A14, 0xCC060A14);
        }
        geo.rect(progressRail.x(), progressRail.y(), progressRail.right(), progressRail.bottom(), 0x8804070E);
        float thumbW = Math.max(18.0f, progressRail.w() * (viewport.w() / Math.max(1.0f, (float) contentWidth)));
        float thumbX = progressRail.x() + (scrollX / maxScrollX) * Math.max(0.0f, progressRail.w() - thumbW);
        boolean railHover = mouseY >= progressRail.y() - 4 && mouseY <= progressRail.bottom() + 4
                && mouseX >= progressRail.x() && mouseX <= progressRail.right();
        geo.rectH(thumbX, progressRail.y(), thumbX + thumbW, progressRail.bottom(),
                railHover ? BRASS_HI : BRASS, railHover ? BRASS : BRASS_DIM);
        geo.end();

        int arrowY = viewport.y() + (viewport.h() - 8) / 2;
        if (canLeft) {
            boolean lh = mouseX >= viewport.x() && mouseX <= viewport.x() + 12
                    && mouseY >= viewport.y() && mouseY <= viewport.bottom();
            NocturnalUiMotion.drawSafeString(g, font, "\u2039", viewport.x() + 3, arrowY, lh ? BRASS_HI : BRASS, true);
        }
        if (canRight) {
            boolean rh = mouseX >= viewport.right() - 12 && mouseX <= viewport.right()
                    && mouseY >= viewport.y() && mouseY <= viewport.bottom();
            NocturnalUiMotion.drawSafeString(g, font, "\u203A", viewport.right() - 8, arrowY, rh ? BRASS_HI : BRASS, true);
        }
    }

    /**
     * 绘制纵向剪裁视口的上下渐隐遮罩与右侧 2.5px 拉丝黄铜比例滚动细轨。
     */
    public static void drawVerticalScrollChrome(
            GuiGraphics g,
            Rect viewport,
            Rect scrollbarRail,
            float scrollY,
            float maxScrollY,
            int contentHeight,
            int mouseX,
            int mouseY
    ) {
        if (maxScrollY <= 0.5f) {
            return;
        }
        boolean canUp = scrollY > 1.0f;
        boolean canDown = scrollY < maxScrollY - 1.0f;

        VectorBatch geo = VectorBatch.begin(g);
        if (canUp) {
            geo.rectV(viewport.x(), viewport.y(), viewport.right(), viewport.y() + 10, 0xB8060A14, 0x00060A14);
        }
        if (canDown) {
            geo.rectV(viewport.x(), viewport.bottom() - 10, viewport.right(), viewport.bottom(), 0x00060A14, 0xB8060A14);
        }
        float rx = scrollbarRail.x();
        float rw = 2.5f;
        geo.rect(rx, scrollbarRail.y(), rx + rw, scrollbarRail.bottom(), 0x8804070E);
        float thumbH = Math.max(16.0f, scrollbarRail.h() * (viewport.h() / Math.max(1.0f, (float) contentHeight)));
        float thumbY = scrollbarRail.y() + (scrollY / maxScrollY) * Math.max(0.0f, scrollbarRail.h() - thumbH);
        boolean railHover = mouseX >= scrollbarRail.x() - 4 && mouseX <= scrollbarRail.right() + 4
                && mouseY >= scrollbarRail.y() && mouseY <= scrollbarRail.bottom();
        geo.rectV(rx, thumbY, rx + rw, thumbY + thumbH,
                railHover ? BRASS_HI : BRASS, railHover ? BRASS : BRASS_DIM);
        geo.end();
    }

    /**
     * 绘制底部一句话状态/阵营定位预览栏（闲置时展示无障碍快捷键提示）。
     */
    public static void drawFooterPreviewBar(
            GuiGraphics g,
            Font font,
            Rect footer,
            @Nullable SRERole previewRole,
            @Nullable String customPreviewText,
            Component idleHint
    ) {
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(footer.x(), footer.y(), footer.w(), footer.h(), 2.0f, STATUS_BAR_BG, 0xCC04070E);
        geo.strokeChamferOctagonRing(footer.x(), footer.y(), footer.w(), footer.h(), 2.0f, 0.72f,
                0x3A8A6A35, 0x3A8A6A35, 0x4C8A6A35);
        geo.end();

        int ty = footer.y() + (footer.h() - 8) / 2;
        if (previewRole != null || (customPreviewText != null && !customPreviewText.isEmpty())) {
            int accent = previewRole != null
                    ? NocturnalUiMotion.liftColorHsl(previewRole.color(), 0.54f, 0.68f, 0.88f)
                    : BRASS;
            TrainHudChrome.drawMicroDiamond(g, footer.x() + 7, footer.y() + footer.h() / 2,
                    NocturnalUiMotion.modulateArgb(accent));
            String roleTitle = previewRole != null ? TrainHudChrome.cleanPlainText(RoleUtils.getRoleName(previewRole)) : "";
            String desc = customPreviewText != null ? customPreviewText : summarizeRoleOneLine(previewRole);
            String combined = roleTitle.isEmpty() ? desc : (roleTitle + "  " + desc);
            String shown = truncatePlain(font, combined, footer.w() - 18);
            NocturnalUiMotion.drawSafeString(g, font, shown, footer.x() + 13, ty, TEXT_CHAMPAGNE, false);
        } else {
            int maxHintW = Math.max(24, footer.w() - 16);
            String hint = formatCompactFooterHint(font, TrainHudChrome.cleanPlainText(idleHint), maxHintW);
            NocturnalUiMotion.drawSafeString(g, font, hint,
                    footer.x() + (footer.w() - font.width(hint)) / 2, ty, TEXT_MUTED, false);
        }
    }

    /**
     * 绘制支持富文本 {@link Component} 的底部状态预览栏（如带彩色称号的乘员悬停摘要），
     * 未选中/悬停时自动回退至居中快捷键提示。
     */
    public static void drawFooterComponentPreviewBar(
            GuiGraphics g,
            Font font,
            Rect footer,
            @Nullable Component previewComponent,
            int accentColor,
            Component idleHint
    ) {
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(footer.x(), footer.y(), footer.w(), footer.h(), 2.0f, STATUS_BAR_BG, 0xCC04070E);
        geo.strokeChamferOctagonRing(footer.x(), footer.y(), footer.w(), footer.h(), 2.0f, 0.72f,
                0x3A8A6A35, 0x3A8A6A35, 0x4C8A6A35);
        geo.end();

        int ty = footer.y() + (footer.h() - 8) / 2;
        if (previewComponent != null && !previewComponent.getString().isBlank()) {
            int diamondColor = accentColor != 0 ? accentColor : BRASS;
            TrainHudChrome.drawMicroDiamond(g, footer.x() + 7, footer.y() + footer.h() / 2,
                    NocturnalUiMotion.modulateArgb(diamondColor));
            Component shown = CrewTitleHelper.truncateStyled(font, previewComponent, Math.max(24, footer.w() - 18));
            NocturnalUiMotion.drawSafeString(g, font, shown, footer.x() + 13, ty, TEXT_CHAMPAGNE, false);
        } else {
            int maxHintW = Math.max(24, footer.w() - 16);
            String hint = formatCompactFooterHint(font, TrainHudChrome.cleanPlainText(idleHint), maxHintW);
            NocturnalUiMotion.drawSafeString(g, font, hint,
                    footer.x() + (footer.w() - font.width(hint)) / 2, ty, TEXT_MUTED, false);
        }
    }

    /**
     * Compacts multi-clause footer keybind hints cleanly without {@code ".."} or {@code "· .."} truncation
     * when rendered inside compact {@code 480x270} / {@code 427x240} modals.
     */
    public static String formatCompactFooterHint(Font font, @Nullable String rawHint, int maxWidth) {
        if (rawHint == null || rawHint.isEmpty() || maxWidth <= 0) {
            return "";
        }
        String trimmed = rawHint.trim();
        if (font.width(trimmed) <= maxWidth) {
            return trimmed;
        }
        String[] rawParts = trimmed.split("\\s*·\\s*");
        if (rawParts.length > 1) {
            List<String> shortParts = new ArrayList<>(rawParts.length);
            for (String part : rawParts) {
                String s = shortenHintSegment(part.trim());
                if (!s.isEmpty()) {
                    shortParts.add(s);
                }
            }
            String joinedShort = String.join(" · ", shortParts);
            if (font.width(joinedShort) <= maxWidth) {
                return joinedShort;
            }
            while (shortParts.size() > 2) {
                int dropIdx = shortParts.size() - 2;
                for (int i = 0; i < shortParts.size() - 1; i++) {
                    String cand = shortParts.get(i);
                    if (cand.startsWith("滚轮") || cand.startsWith("Scroll") || cand.contains("回车") || cand.contains("Enter")) {
                        dropIdx = i;
                        break;
                    }
                }
                shortParts.remove(dropIdx);
                String candidate = String.join(" · ", shortParts);
                if (font.width(candidate) <= maxWidth) {
                    return candidate;
                }
            }
            if (shortParts.size() == 2) {
                String pair = shortParts.get(0) + " · " + shortParts.get(1);
                if (font.width(pair) <= maxWidth) {
                    return pair;
                }
                if (font.width(shortParts.get(1)) <= maxWidth) {
                    return shortParts.get(1);
                }
                if (font.width(shortParts.get(0)) <= maxWidth) {
                    return shortParts.get(0);
                }
            } else if (shortParts.size() == 1 && font.width(shortParts.get(0)) <= maxWidth) {
                return shortParts.get(0);
            }
        }
        String cut = font.plainSubstrByWidth(trimmed, maxWidth).trim();
        while (cut.endsWith("·") || cut.endsWith("/") || cut.endsWith("-") || cut.endsWith(".")) {
            cut = cut.substring(0, cut.length() - 1).trim();
        }
        return cut;
    }

    private static String shortenHintSegment(String seg) {
        if (seg.contains("支持中文/拼音/首字母检索") || seg.contains("拼音/首字母检索")) {
            return "拼音检索";
        }
        if (seg.contains("方向键与回车确认")) {
            return "回车确认";
        }
        if (seg.contains("点击步骤") && seg.contains("ESC")) {
            return "步骤① / ESC 重选";
        }
        if (seg.equalsIgnoreCase("Search name/pinyin")) {
            return "Search";
        }
        if (seg.equalsIgnoreCase("Arrows & Enter confirm")) {
            return "Enter confirm";
        }
        if (seg.toLowerCase().contains("click step") && seg.toUpperCase().contains("ESC")) {
            return "Step ① / ESC back";
        }
        return seg;
    }

    public static String truncatePlain(Font font, @Nullable String text, int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "..";
        int ew = font.width(ellipsis);
        if (maxWidth <= ew) {
            return font.plainSubstrByWidth(text, maxWidth);
        }
        return font.plainSubstrByWidth(text, maxWidth - ew) + ellipsis;
    }

    public static String ellipsizeThreeDots(Font font, @Nullable String text, int maxWidth) {
        return NocturnalUiMotion.ellipsizeThreeDots(text, maxWidth, font::width, font::plainSubstrByWidth);
    }

    // ==================== 8. 星夜快车风格化切角黄铜按钮（替代原版灰色石头 Button） ====================

    public static final class SleeperButton extends Button {
        private final boolean primary;

        public SleeperButton(int x, int y, int width, int height, Component message, boolean primary, OnPress onPress) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.primary = primary;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hov = this.active && this.isHoveredOrFocused();
            int top;
            int bot;
            int bdrTop;
            int bdrMid;
            int bdrBot;
            int txt;
            if (!this.active) {
                top = 0x880D1322;
                bot = 0x94080C17;
                bdrTop = bdrMid = bdrBot = 0x446E6452;
                txt = 0xFF5F6472;
            } else if (primary) {
                top = hov ? 0xF02B4170 : 0xE81F3157;
                bot = hov ? 0xF61B2B4E : 0xF0131F3A;
                bdrTop = BRASS_HI;
                bdrMid = hov ? BRASS_HI : BRASS;
                bdrBot = hov ? BRASS_DIM : BRASS_DARK;
                txt = hov ? BRASS_HI : TEXT_CHAMPAGNE;
            } else {
                top = hov ? 0xE61C2A49 : 0xD8121C32;
                bot = hov ? 0xEE111A30 : 0xE40B1120;
                bdrTop = hov ? BRASS_HI : 0xAA8A6A35;
                bdrMid = hov ? BRASS : 0x888A6A35;
                bdrBot = hov ? BRASS_DIM : BRASS_DARK;
                txt = hov ? TEXT_CHAMPAGNE : TEXT_SECONDARY;
            }

            float c = 3.0f;
            float bdrT = hov ? 1.05f : 0.85f;
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(getX(), getY(), getWidth(), getHeight(), c, top, bot);
            if (this.active) {
                float ic = NocturnalUiMotion.innerChamfer(c, bdrT);
                geo.rect(getX() + bdrT + ic, getY() + bdrT,
                        getX() + getWidth() - bdrT - ic, getY() + bdrT + 0.75f,
                        hov ? 0x40F4D894 : 0x20F4D894);
            }
            geo.strokeChamferOctagonRing(getX(), getY(), getWidth(), getHeight(), c, bdrT, bdrTop, bdrMid, bdrBot);
            if (primary && this.active) {
                if (getWidth() >= 56 && getHeight() >= 16) {
                    float inset = 2.0f;
                    geo.strokeChamferOctagonRing(
                            getX() + inset, getY() + inset, getWidth() - inset * 2.0f, getHeight() - inset * 2.0f,
                            NocturnalUiMotion.innerChamfer(c, inset), 0.55f,
                            BRASS_INNER, BRASS_INNER, 0x3847371F);
                }
                geo.diamond(getX() + 7.0f, getY() + getHeight() * 0.5f, 1.8f, 1.8f, bdrTop);
                geo.diamond(getX() + getWidth() - 7.0f, getY() + getHeight() * 0.5f, 1.8f, 1.8f, bdrTop);
            }
            geo.end();

            Font font = Minecraft.getInstance().font;
            int sidePad = (primary && this.active) ? 16 : 10;
            String label = truncatePlain(font, TrainHudChrome.cleanPlainText(getMessage()), Math.max(12, getWidth() - sidePad));
            NocturnalUiMotion.drawSafeString(g, font, label,
                    getX() + (getWidth() - font.width(label)) / 2,
                    getY() + (getHeight() - 8) / 2, txt, active);
        }
    }
}
