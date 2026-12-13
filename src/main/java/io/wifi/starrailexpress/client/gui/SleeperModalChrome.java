// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.api.SRERole;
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
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * 「星夜快车 · 乘务调度卷宗」独立弹窗统一视觉与无翻页交互底座（零图集像素占用，纯程序化 2D 几何绘制）。
 *
 * <p>服务于所有独立弹出的「选择玩家窗口」与「选择角色页面」（{@code ConspiratorScreen}、{@code GuessRoleScreen}、
 * {@code RecorderScreen}、{@code CourierPlayerSelectScreen}、{@code MercenaryContractScreen}、
 * {@code GodfatherRecruitScreen} 以及 {@code habitrain-core} 的 {@code RoleScreen}），与
 * {@link TrainHudChrome}、{@code RailArt}、{@code TicketArt} 严格共享色彩与材质语义。</p>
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

    // ==================== 2. F6 低动效偏好桥接 ====================

    private static volatile BooleanSupplier lowMotionSupplier = () -> false;
    private static volatile @Nullable Runnable lowMotionToggleHandler = null;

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
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.options != null && mc.options.screenEffectScale().get() <= 0.01) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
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
        // 检查是否是未翻译原始 key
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
            // 剥离前导【平民阵营】等重复阵营括号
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

    public static PlayerModalLayout solvePlayerModalLayout(
            int screenW,
            int screenH,
            int candidateCount,
            boolean hasBreadcrumb,
            boolean hasSubtitle,
            boolean hasActionButtons
    ) {
        int safeCount = Math.max(0, candidateCount);
        boolean compactH = screenH < 285;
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
            // > 8 人：双排（极矮屏单排）横向滚轮视口，宽度严格取 N + 0.5 张卡片以自然半露下一列
            rows = (compactH && screenH < 245) ? 1 : 2;
            int maxHalfFitCols = Math.max(3, (int) Math.floor((maxInnerW - PLAYER_CARD_W * 0.5f) / pitchX));
            visibleWholeCols = Mth.clamp(maxHalfFitCols, 3, 7);
            int totalCols = (safeCount + rows - 1) / rows;
            if (totalCols <= visibleWholeCols) {
                // 若双排恰好能全部放下且不超宽，则退回居中无滚动；否则收缩 visibleWholeCols 保证半露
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

        int cursorY = HEADER_HEIGHT + 6;
        int breadcrumbH = hasBreadcrumb ? 16 : 0;
        if (hasBreadcrumb) {
            cursorY += breadcrumbH + 4;
        }
        int subtitleH = hasSubtitle ? 12 : 0;
        if (hasSubtitle) {
            cursorY += subtitleH + 3;
        }
        int searchYRel = cursorY;
        cursorY += SEARCH_HEIGHT + 6;

        int trayPadTop = 6;
        int trayPadBottom = horizontalScroll ? 10 : 6;
        int trayH = trayPadTop + gridH + trayPadBottom;
        int trayYRel = cursorY;
        cursorY += trayH + 5;

        int footerH = hasActionButtons ? 22 : 14;
        int footerYRel = cursorY;
        int modalH = cursorY + footerH + 6;

        int modalX = (screenW - modalW) / 2;
        int modalY = Math.max(6, (screenH - modalH) / 2);

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, HEADER_HEIGHT);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);

        int yTrack = modalY + HEADER_HEIGHT + 6;
        Rect breadcrumb = null;
        Rect stepOneHit = null;
        if (hasBreadcrumb) {
            breadcrumb = new Rect(modalX + padX, yTrack, modalW - padX * 2, breadcrumbH);
            stepOneHit = new Rect(breadcrumb.x(), yTrack, breadcrumb.w() / 2, breadcrumbH);
            yTrack += breadcrumbH + 4;
        }
        Rect subtitle = null;
        if (hasSubtitle) {
            subtitle = new Rect(modalX + padX, yTrack, modalW - padX * 2, subtitleH);
        }

        Rect searchWell = new Rect(modalX + padX, modalY + searchYRel, modalW - padX * 2, SEARCH_HEIGHT);
        Rect searchEdit = new Rect(searchWell.x() + 18, searchWell.y() + 5, Math.max(40, searchWell.w() - 36), 10);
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
        int padX = 12;
        int pitchX = ROLE_STUB_W + ROLE_GAP_X;
        int pitchY = ROLE_STUB_H + ROLE_GAP_Y;

        int maxColsByWidth = Math.max(2, (screenW - 44 + ROLE_GAP_X) / pitchX);
        int capCols = preferredMaxCols > 0 ? Math.min(preferredMaxCols, maxColsByWidth) : Math.min(4, maxColsByWidth);
        int columns = Mth.clamp(capCols, 2, 4);

        int gridW = columns * pitchX - ROLE_GAP_X;
        int trayW = gridW + 14; // 左右内边距 + 右侧 2.5px 黄铜滑轨留白
        int modalW = Math.min(screenW - 14, Math.max(248, trayW + padX * 2));
        trayW = modalW - padX * 2;

        int chromeOverhead = HEADER_HEIGHT + 6
                + (hasBreadcrumb ? 20 : 0)
                + SEARCH_HEIGHT + 5
                + (hasFactionFilter ? 19 : 0)
                + 14 // tray top+bottom padding + gap
                + (hasCancelFooterButton ? 40 : 22)
                + 8;

        int availForViewport = Math.max(pitchY * 2 - ROLE_GAP_Y, screenH - 16 - chromeOverhead);
        int maxVisibleRows = Mth.clamp((availForViewport + ROLE_GAP_Y) / pitchY, 2, 5);
        int totalRows = Math.max(1, (Math.max(1, filteredRoleCount) + columns - 1) / columns);
        int visibleRows = preferredMaxCols == 2
                ? Mth.clamp(Math.max(2, totalRows), 2, maxVisibleRows)
                : Mth.clamp(4, 2, maxVisibleRows);

        int viewportH = visibleRows * pitchY - ROLE_GAP_Y;
        int trayH = viewportH + 10;

        int cursorY = HEADER_HEIGHT + 6;
        int breadcrumbYRel = cursorY;
        if (hasBreadcrumb) {
            cursorY += 16 + 4;
        }
        int searchYRel = cursorY;
        cursorY += SEARCH_HEIGHT + 4;

        int factionYRel = cursorY;
        if (hasFactionFilter) {
            cursorY += 16 + 4;
        }
        int trayYRel = cursorY;
        cursorY += trayH + 5;

        int footerH = hasCancelFooterButton ? 36 : 18;
        int footerYRel = cursorY;
        int modalH = cursorY + footerH + 6;

        int modalX = (screenW - modalW) / 2;
        int modalY = Math.max(6, (screenH - modalH) / 2);

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, HEADER_HEIGHT);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);

        Rect breadcrumb = null;
        Rect stepOneHit = null;
        if (hasBreadcrumb) {
            breadcrumb = new Rect(modalX + padX, modalY + breadcrumbYRel, modalW - padX * 2, 16);
            stepOneHit = new Rect(breadcrumb.x(), breadcrumb.y(), breadcrumb.w() / 2, 16);
        }

        Rect searchWell = new Rect(modalX + padX, modalY + searchYRel, modalW - padX * 2, SEARCH_HEIGHT);
        Rect searchEdit = new Rect(searchWell.x() + 18, searchWell.y() + 5, Math.max(40, searchWell.w() - 36), 10);
        Rect searchClear = new Rect(searchWell.right() - 16, searchWell.y() + 2, 14, 14);

        List<Rect> capsules = new ArrayList<>(4);
        if (hasFactionFilter) {
            int capGap = 4;
            int totalCapW = modalW - padX * 2;
            int eachW = (totalCapW - capGap * 3) / 4;
            for (int i = 0; i < 4; i++) {
                int cx = modalX + padX + i * (eachW + capGap);
                int cw = (i == 3) ? (modalX + modalW - padX - cx) : eachW;
                capsules.add(new Rect(cx, modalY + factionYRel, cw, 15));
            }
        }

        Rect tray = new Rect(modalX + padX, modalY + trayYRel, trayW, trayH);
        int innerGridLeft = tray.x() + Math.max(4, (tray.w() - 6 - gridW) / 2);
        Rect viewport = new Rect(tray.x() + 3, tray.y() + 5, tray.w() - 9, viewportH);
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
        int padX = 14;
        int modalW = Math.min(screenW - 20, 308);
        boolean hasSearch = totalOptions > 5;

        int overhead = HEADER_HEIGHT + 6 + (hasSearch ? (SEARCH_HEIGHT + 5) : 0) + 12 + 26 + 8;
        int pitchY = LIST_ROW_H + LIST_ROW_GAP;
        int maxVisRows = Mth.clamp((Math.max(pitchY * 2, screenH - 18 - overhead) + LIST_ROW_GAP) / pitchY, 2, 6);
        int visRows = Mth.clamp(Math.max(3, totalOptions), 2, maxVisRows);

        int viewportH = visRows * pitchY - LIST_ROW_GAP;
        int trayH = viewportH + 10;

        int cursorY = HEADER_HEIGHT + 6;
        int searchYRel = cursorY;
        if (hasSearch) {
            cursorY += SEARCH_HEIGHT + 5;
        }
        int trayYRel = cursorY;
        cursorY += trayH + 6;
        int actionYRel = cursorY;
        int modalH = cursorY + 18 + 8;

        int modalX = (screenW - modalW) / 2;
        int modalY = Math.max(6, (screenH - modalH) / 2);

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, HEADER_HEIGHT);
        Rect closeBtn = new Rect(modalX + modalW - 22, modalY + 5, 16, 16);

        Rect searchWell = null;
        Rect searchEdit = null;
        Rect searchClear = null;
        if (hasSearch) {
            searchWell = new Rect(modalX + padX, modalY + searchYRel, modalW - padX * 2, SEARCH_HEIGHT);
            searchEdit = new Rect(searchWell.x() + 18, searchWell.y() + 5, Math.max(40, searchWell.w() - 36), 10);
            searchClear = new Rect(searchWell.right() - 16, searchWell.y() + 2, 14, 14);
        }

        Rect tray = new Rect(modalX + padX, modalY + trayYRel, modalW - padX * 2, trayH);
        Rect viewport = new Rect(tray.x() + 4, tray.y() + 5, tray.w() - 11, viewportH);
        Rect scrollbarRail = new Rect(tray.right() - 5, viewport.y() + 1, 3, Math.max(14, viewport.h() - 2));

        int btnW = (modalW - padX * 2 - 8) / 2;
        Rect confirmBtn = new Rect(modalX + padX, modalY + actionYRel, btnW, 18);
        Rect cancelBtn = new Rect(modalX + modalW - padX - btnW, modalY + actionYRel, btnW, 18);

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
        int modalY = Math.max(8, (screenH - modalH) / 2);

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
     * 绘制宽幅调度条目车票横签（供 Role v2 {@code LIST} 列表选择使用）。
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

        QuadBatch geo = QuadBatch.begin(g);
        geo.chamferOctagonV(x, y, w, h, 2.5f, topPaper, botPaper);
        geo.leftSpine(x + 1.0f, y + 1.0f, 3.2f, h - 2.0f, 1.5f, spine, BRASS_DARK);
        geo.halfDiscLeft(x + w, y + h * 0.5f, 3.0f, TRAY_BG_BOTTOM);
        geo.halfRingLeft(x + w, y + h * 0.5f, 2.2f, 3.0f, 8, border);
        geo.stubOutlineWithRightNotch(x, y, w, h, 2.5f, 2.6f, selected || hovered ? 1.0f : 0.8f, border);
        geo.end();

        int badgeW = 0;
        if (rightBadge != null && !rightBadge.isEmpty()) {
            badgeW = font.width(rightBadge) + 10;
            g.drawString(font, rightBadge, x + w - 10 - font.width(rightBadge), y + (h - 8) / 2,
                    selected ? BRASS_HI : TEXT_SECONDARY, false);
        }
        String text = truncatePlain(font, TrainHudChrome.cleanPlainText(label), Math.max(30, w - 18 - badgeW));
        g.drawString(font, text, x + 9, y + (h - 8) / 2, (selected || hovered) ? BRASS_HI : TEXT_CHAMPAGNE, true);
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
            float thumbLen = Math.max(14.0f, trackLen * (viewportSpan / Math.max(1.0f, contentSpan)));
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
            float thumbLen = Math.max(14.0f, trackLen * (viewportSpan / Math.max(1.0f, contentSpan)));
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
        if (!isLowMotion() && openedAtMs > 0L) {
            float t = Mth.clamp((Util.getMillis() - openedAtMs) / 115.0f, 0.0f, 1.0f);
            float inv = 1.0f - t;
            fade = 1.0f - inv * inv * inv;
        }
        int baseAlpha = Math.round(0x59 * fade);
        if (baseAlpha > 0) {
            g.fill(0, 0, screenW, screenH, (baseAlpha << 24));
        }
        int edgeAlpha = Math.round(0x2A * fade);
        if (edgeAlpha > 0) {
            int band = Math.max(24, screenH / 7);
            g.fillGradient(0, 0, screenW, band, (edgeAlpha << 24), 0x00000000);
            g.fillGradient(0, screenH - band, screenW, screenH, 0x00000000, (edgeAlpha << 24));
        }
    }

    /**
     * 绘制午夜摩洛哥皮革 + 6px 切角双层拉丝黄铜主匣体 + 26px 顶部深色黄铜铭牌标题栏 + 四角内凹花饰 + 右上关闭/返回微钮。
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

        QuadBatch geo = QuadBatch.begin(g);
        // 1) 多层柔和底缘环境投影
        for (int i = 4; i >= 1; i--) {
            float sp = i * 2.0f;
            int sa = Math.round(34.0f * (5 - i) / 4.0f);
            geo.chamferOctagonV(x - sp * 0.45f, y + sp * 0.65f + 1.0f, w + sp * 0.9f, h + sp * 0.6f, c + sp * 0.4f,
                    (sa << 24), (sa << 24));
        }

        // 2) 主匣体摩洛哥深蓝皮革渐变底
        geo.chamferOctagonV(x, y, w, h, c, LEATHER_TOP, LEATHER_BOTTOM);

        // 3) 顶部 26px 深色黄铜铭牌标题横梁（贴合上两角 6px 切角）
        geo.topCrownOctagonV(x + 1.0f, y + 1.0f, w - 2.0f, HEADER_HEIGHT - 1.0f, Math.max(1.0f, c - 0.8f),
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

        // 5) 6px 切角双层拉丝黄铜外框 + 内缩 2.5px 细线
        geo.chamferOutline(x, y, w, h, c, 1.15f, BRASS, BRASS_HI, BRASS_DIM);
        geo.chamferOutline(x + 2.5f, y + 2.5f, w - 5.0f, h - 5.0f, Math.max(1.5f, c - 1.5f), 0.7f,
                BRASS_INNER, BRASS_INNER, BRASS_INNER);

        // 6) 四角内凹黄铜花饰（Art Deco 阶梯角花 + 菱形微铆钉）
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
        int cbBorder = closeHover ? BRASS_HI : 0x888A6A35;
        geo.chamferOctagonV(closeBtn.x(), closeBtn.y(), closeBtn.w(), closeBtn.h(), 2.5f, cbBg, cbBg);
        geo.chamferOutline(closeBtn.x(), closeBtn.y(), closeBtn.w(), closeBtn.h(), 2.5f, 0.85f, cbBorder, cbBorder, cbBorder);
        geo.end();

        // 居中香槟金标题
        g.drawString(font, cleanTitle, Math.round(cx - titleW * 0.5f), modal.y() + (HEADER_HEIGHT - 8) / 2, TEXT_CHAMPAGNE, true);

        // 微钮符号（↩ 或 ×）
        String glyph = closeIsReturn ? "\u21A9" : "\u00D7";
        int gw = font.width(glyph);
        g.drawString(font, glyph, closeBtn.x() + (closeBtn.w() - gw) / 2, closeBtn.y() + (closeBtn.h() - 8) / 2,
                closeHover ? BRASS_HI : TEXT_SECONDARY, false);
    }

    private static void drawCornerFlourish(QuadBatch geo, float ox, float oy, float dx, float dy) {
        int hi = 0xAAEAD096;
        int mid = 0x88A88344;
        geo.line(ox, oy + dy * 3.0f, ox, oy + dy * 10.5f, 0.8f, mid);
        geo.line(ox + dx * 3.0f, oy, ox + dx * 10.5f, oy, 0.8f, mid);
        geo.line(ox + dx * 2.2f, oy + dy * 4.5f, ox + dx * 2.2f, oy + dy * 8.0f, 0.65f, BRASS_INNER);
        geo.line(ox + dx * 4.5f, oy + dy * 2.2f, ox + dx * 8.0f, oy + dy * 2.2f, 0.65f, BRASS_INNER);
        geo.diamond(ox + dx * 2.3f, oy + dy * 2.3f, 1.5f, 1.5f, hi);
    }

    private static void drawHeaderWings(QuadBatch geo, float cx, float cy, float gap, float len) {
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

        QuadBatch geo = QuadBatch.begin(g);
        // Pill 1
        int p1Top = phase == 0 ? 0xD81E2E52 : (step1Hover ? 0xCC243760 : 0x99111B31);
        int p1Bot = phase == 0 ? 0xE6131F3A : (step1Hover ? 0xD8172542 : 0xAA0A1120);
        int p1Border = phase == 0 ? BRASS : (step1Hover ? BRASS_HI : 0x778A6A35);
        geo.chamferOctagonV(pill1.x(), pill1.y(), pill1.w(), pill1.h(), 2.5f, p1Top, p1Bot);
        geo.chamferOutline(pill1.x(), pill1.y(), pill1.w(), pill1.h(), 2.5f, 0.85f, p1Border, p1Border, p1Border);

        // Pill 2
        int p2Top = phase == 1 ? 0xD81E2E52 : 0x770C1324;
        int p2Bot = phase == 1 ? 0xE6131F3A : 0x88080D19;
        int p2Border = phase == 1 ? BRASS : 0x448A6A35;
        geo.chamferOctagonV(pill2.x(), pill2.y(), pill2.w(), pill2.h(), 2.5f, p2Top, p2Bot);
        geo.chamferOutline(pill2.x(), pill2.y(), pill2.w(), pill2.h(), 2.5f, 0.85f, p2Border, p2Border, p2Border);
        geo.end();

        String s1 = truncatePlain(font, TrainHudChrome.cleanPlainText(stepOneLabel), pill1.w() - 10);
        String s2 = truncatePlain(font, TrainHudChrome.cleanPlainText(stepTwoLabel), pill2.w() - 10);
        int c1 = phase == 0 ? BRASS_HI : (step1Hover ? TEXT_CHAMPAGNE : TEXT_SECONDARY);
        int c2 = phase == 1 ? BRASS_HI : TEXT_MUTED;

        g.drawString(font, s1, pill1.x() + (pill1.w() - font.width(s1)) / 2, pill1.y() + (pill1.h() - 8) / 2, c1, false);
        g.drawString(font, "\u25B8", midX - font.width("\u25B8") / 2, bar.y() + (bar.h() - 8) / 2,
                phase == 1 ? BRASS : BRASS_DIM, false);
        g.drawString(font, s2, pill2.x() + (pill2.w() - font.width(s2)) / 2, pill2.y() + (pill2.h() - 8) / 2, c2, false);
    }

    /**
     * 配置无边框 {@link EditBox} 以嵌入内凹式暗色搜索槽。
     */
    public static EditBox createSearchEditBox(Font font, Rect editBounds, Component placeholder) {
        EditBox box = new EditBox(font, editBounds.x(), editBounds.y(), editBounds.w(), editBounds.h(), Component.empty());
        box.setBordered(false);
        box.setMaxLength(48);
        box.setHint(Component.literal(TrainHudChrome.cleanPlainText(placeholder)).withColor(0xFF6C7488));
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
            box.setTextColor(noMatch ? TEXT_DANGER_SOFT : TEXT_CHAMPAGNE);
        }

        int border = noMatch ? SEARCH_BORDER_EMPTY : (focused ? SEARCH_BORDER_FOCUS : SEARCH_BORDER_IDLE);
        int bgTop = noMatch ? 0xC01A0B10 : SEARCH_WELL_BG;
        int bgBot = noMatch ? 0xB412080C : 0xA4080D1B;

        QuadBatch geo = QuadBatch.begin(g);
        geo.chamferOctagonV(well.x(), well.y(), well.w(), well.h(), 2.5f, bgTop, bgBot);
        // 内凹顶部暗影
        geo.rect(well.x() + 2.0f, well.y() + 1.0f, well.right() - 2.0f, well.y() + 2.2f, 0x55000000);
        geo.chamferOutline(well.x(), well.y(), well.w(), well.h(), 2.5f, focused ? 1.0f : 0.85f, border, border, border);

        // 左侧几何放大镜微图标（零贴图）
        float gx = well.x() + 8.5f;
        float gy = well.y() + well.h() * 0.5f - 0.6f;
        int iconColor = noMatch ? SEARCH_BORDER_EMPTY : (focused ? BRASS_HI : BRASS_DIM);
        geo.ring(gx, gy, 2.3f, 3.25f, 10, iconColor);
        geo.line(gx + 2.1f, gy + 2.1f, gx + 4.4f, gy + 4.4f, 1.05f, iconColor);
        geo.end();

        if (hasText) {
            boolean clearHover = clearHit.contains(mouseX, mouseY);
            String xGlyph = "\u00D7";
            g.drawString(font, xGlyph, clearHit.x() + (clearHit.w() - font.width(xGlyph)) / 2,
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
        QuadBatch geo = QuadBatch.begin(g);
        for (int i = 0; i < n; i++) {
            Rect r = capsuleRects.get(i);
            RoleFactionFilter f = filters[i];
            boolean active = f == activeFilter;
            boolean hover = r.contains(mouseX, mouseY);
            int top = active ? 0xE01F3056 : (hover ? 0xC4162442 : 0x8C0A1120);
            int bot = active ? 0xEC131F3A : (hover ? 0xD00E182E : 0x99060B15);
            int bdr = active ? f.accentColor : (hover ? BRASS : 0x558A6A35);
            geo.chamferOctagonV(r.x(), r.y(), r.w(), r.h(), 2.0f, top, bot);
            geo.chamferOutline(r.x(), r.y(), r.w(), r.h(), 2.0f, active ? 1.0f : 0.75f, bdr, bdr, bdr);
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
            TrainHudChrome.drawMicroDiamond(g, diamondCx, diamondCy, f.accentColor);
            int textColor = active ? TEXT_CHAMPAGNE : (hover ? 0xFFDAD2BE : TEXT_SECONDARY);
            g.drawString(font, full, startX + 6, r.y() + (r.h() - 8) / 2, textColor, false);
        }
    }

    /**
     * 绘制内凹绒布内容托盘底框（带极淡防伪暗格细线与顶部内凹阴影）。
     */
    public static void drawRecessedTray(GuiGraphics g, Rect tray) {
        QuadBatch geo = QuadBatch.begin(g);
        geo.chamferOctagonV(tray.x(), tray.y(), tray.w(), tray.h(), 3.0f, TRAY_BG_TOP, TRAY_BG_BOTTOM);
        geo.rect(tray.x() + 3.0f, tray.y() + 1.0f, tray.right() - 3.0f, tray.y() + 2.5f, 0x50000000);
        // 极淡车票防伪水平暗纹（alpha <= 0.05）
        for (int ly = tray.y() + 8; ly < tray.bottom() - 6; ly += 10) {
            geo.rect(tray.x() + 5.0f, ly, tray.right() - 5.0f, ly + 0.6f, 0x0CD0A658);
        }
        geo.chamferOutline(tray.x(), tray.y(), tray.w(), tray.h(), 3.0f, 0.8f, TRAY_BORDER, TRAY_BORDER, TRAY_BORDER);
        geo.end();
    }

    /**
     * 绘制 44×54 切角深蓝黄铜乘员肖像牌（PlayerCard）：
     * 24×24 高清玩家头像居中偏上 + 黄铜细内框 + 单行截断香槟白玩家名 + 底部状态/猜测注记小签 + 悬停平滑抬升。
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
        int outerBorder = selected ? BRASS_HI : (hovered ? BRASS_HI : 0x998A6A35);

        QuadBatch geo = QuadBatch.begin(g);
        if (hovered || selected) {
            geo.chamferOctagonV(x - 1.0f, fy + 1.5f, w + 2.0f, h + 1.5f, 3.5f, 0x38000000, 0x18000000);
        }
        geo.chamferOctagonV(x, fy, w, h, 3.0f, topBg, botBg);
        // 顶部 1.5px 状态装饰细楣
        int crownColor = selected ? BRASS_HI : (badgeAccentColor != 0 ? badgeAccentColor : 0x66D0A658);
        geo.rect(x + 3.0f, fy + 1.0f, x + w - 3.0f, fy + 2.3f, crownColor);
        geo.chamferOutline(x, fy, w, h, 3.0f, (hovered || selected) ? 1.05f : 0.8f, outerBorder, outerBorder, outerBorder);

        // 24×24 头像内凹黄铜相框
        int faceSize = PLAYER_FACE_SIZE;
        int faceX = x + (w - faceSize) / 2;
        int faceY = Math.round(fy) + 5;
        geo.rect(faceX - 1.5f, faceY - 1.5f, faceX + faceSize + 1.5f, faceY + faceSize + 1.5f, 0xCC060A14);
        int frameTrim = (hovered || selected) ? BRASS : 0x888A6A35;
        geo.chamferOutline(faceX - 1.5f, faceY - 1.5f, faceSize + 3.0f, faceSize + 3.0f, 1.0f, 0.75f,
                frameTrim, frameTrim, frameTrim);

        // 底部徽签暗色条带
        if (badgeText != null && !badgeText.isEmpty()) {
            int pillBg = badgeAccentColor != 0 ? TrainHudChrome.withFixedAlpha(badgeAccentColor, 0x30) : 0x44080D19;
            geo.rect(x + 2.5f, fy + h - 11.5f, x + w - 2.5f, fy + h - 2.0f, pillBg);
            geo.rect(x + 4.0f, fy + h - 12.0f, x + w - 4.0f, fy + h - 11.3f, 0x388A6A35);
        }
        geo.end();

        if (skinTexture != null && (!dimmed || hovered || selected)) {
            PlayerFaceRenderer.draw(g, skinTexture, faceX, faceY, PLAYER_FACE_SIZE);
        } else {
            g.fill(faceX, faceY, faceX + PLAYER_FACE_SIZE, faceY + PLAYER_FACE_SIZE, 0xFF2B3347);
        }

        // 玩家名（整数像素对齐，绝不浮点缩放）
        String cleanName = playerName == null ? "" : StringUtil.stripColor(playerName);
        String shortName = truncatePlain(font, cleanName, w - 4);
        int nameY = Math.round(fy) + 32;
        int nameColor = (hovered || selected) ? BRASS_HI : TEXT_CHAMPAGNE;
        g.drawString(font, shortName, x + (w - font.width(shortName)) / 2, nameY, nameColor, false);

        // 底部状态/猜测小签
        if (badgeText != null && !badgeText.isEmpty()) {
            String shortBadge = truncatePlain(font, badgeText, w - 6);
            int badgeY = Math.round(fy) + h - 10;
            int bColor = badgeAccentColor != 0 ? badgeAccentColor : TEXT_MUTED;
            g.drawString(font, shortBadge, x + (w - font.width(shortBadge)) / 2, badgeY, bColor, false);
        }
    }

    /**
     * 绘制 96×28 横版职业车票存根卡（RoleStubCard）：
     * 右侧半圆撕票缺口 + 撕票虚线 + 左侧 3.5px 角色专属识别色竖条 + 暖深蓝票纸 + 悬停象牙金高光。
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

        int rawRoleRgb = role != null ? (0xFF000000 | (role.color() & 0x00FFFFFF)) : 0xFF7E8AA6;
        int topPaper = selected ? 0xFF2B3F6E : TrainHudChrome.lerpColor(ROLE_PAPER_TOP, ROLE_HOVER_TOP, t);
        int botPaper = selected ? 0xFF1A294B : TrainHudChrome.lerpColor(ROLE_PAPER_BOTTOM, ROLE_HOVER_BOTTOM, t);
        int border = selected ? BRASS_HI : TrainHudChrome.lerpColor(0x888A6A35, BRASS_HI, t);

        float c = 2.5f;
        float notchR = 3.2f;
        float notchCy = fy + h * 0.5f;

        QuadBatch geo = QuadBatch.begin(g);
        if (t > 0.05f || selected) {
            geo.chamferOctagonV(x - 0.8f, fy + 1.2f, w + 1.6f, h + 1.0f, c + 0.5f, 0x32000000, 0x14000000);
        }
        // 票面底纸
        geo.chamferOctagonV(x, fy, w, h, c, topPaper, botPaper);

        // 左侧 3.5px 角色专属识别色带
        geo.leftSpine(x + 1.0f, fy + 1.0f, 3.5f, h - 2.0f, Math.max(1.0f, c - 0.8f),
                rawRoleRgb, TrainHudChrome.lerpColor(rawRoleRgb, 0xFF000000, 0.25f));
        geo.rect(x + 4.5f, fy + 2.0f, x + 5.2f, fy + h - 2.0f, 0x38FFFFFF);

        // 右侧撕票虚线（x + w - 9）与右缘内挖半圆撕票缺口
        float perfX = x + w - 9.0f;
        int perfColor = selected || hovered ? 0x88F4D894 : 0x488A6A35;
        for (float py = fy + 4.0f; py < fy + h - 4.0f; py += 3.6f) {
            geo.rect(perfX - 0.4f, py, perfX + 0.4f, Math.min(fy + h - 3.5f, py + 1.8f), perfColor);
        }
        // 半圆缺口内凹暗槽 + 铜边弧线
        geo.halfDiscLeft(x + w, notchCy, notchR + 0.6f, TRAY_BG_BOTTOM);
        geo.halfRingLeft(x + w, notchCy, notchR - 0.3f, notchR + 0.6f, 8, border);

        // 外切角细框（避开右侧半圆缺口区）
        geo.stubOutlineWithRightNotch(x, fy, w, h, c, notchR, selected || hovered ? 1.0f : 0.8f, border);
        geo.end();

        // 整数像素锐利角色标题
        String rawText = TrainHudChrome.cleanPlainText(displayLabel);
        int availTextW = Math.max(24, w - 18);
        String shown = truncatePlain(font, rawText, availTextW);
        int textX = x + 8;
        int textY = Math.round(fy) + (h - 8) / 2;
        int textColor = (hovered || selected) ? BRASS_HI : TEXT_CHAMPAGNE;
        g.drawString(font, shown, textX, textY, textColor, true);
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

        QuadBatch geo = QuadBatch.begin(g);
        if (canLeft) {
            geo.rectH(viewport.x(), viewport.y(), viewport.x() + fadeW, viewport.bottom(), 0xCC060A14, 0x00060A14);
        }
        if (canRight) {
            geo.rectH(viewport.right() - fadeW, viewport.y(), viewport.right(), viewport.bottom(), 0x00060A14, 0xCC060A14);
        }
        // 2px 黄铜进度细轨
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
            g.drawString(font, "\u2039", viewport.x() + 3, arrowY, lh ? BRASS_HI : BRASS, true);
        }
        if (canRight) {
            boolean rh = mouseX >= viewport.right() - 12 && mouseX <= viewport.right()
                    && mouseY >= viewport.y() && mouseY <= viewport.bottom();
            g.drawString(font, "\u203A", viewport.right() - 8, arrowY, rh ? BRASS_HI : BRASS, true);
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

        QuadBatch geo = QuadBatch.begin(g);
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
        QuadBatch geo = QuadBatch.begin(g);
        geo.chamferOctagonV(footer.x(), footer.y(), footer.w(), footer.h(), 2.0f, STATUS_BAR_BG, 0xCC04070E);
        geo.chamferOutline(footer.x(), footer.y(), footer.w(), footer.h(), 2.0f, 0.7f, 0x3A8A6A35, 0x3A8A6A35, 0x3A8A6A35);
        geo.end();

        int ty = footer.y() + (footer.h() - 8) / 2;
        if (previewRole != null || (customPreviewText != null && !customPreviewText.isEmpty())) {
            int accent = previewRole != null ? classifyRole(previewRole).accentColor : BRASS;
            TrainHudChrome.drawMicroDiamond(g, footer.x() + 7, footer.y() + footer.h() / 2, accent);
            String roleTitle = previewRole != null ? TrainHudChrome.cleanPlainText(RoleUtils.getRoleName(previewRole)) : "";
            String desc = customPreviewText != null ? customPreviewText : summarizeRoleOneLine(previewRole);
            String combined = roleTitle.isEmpty() ? desc : (roleTitle + "  " + desc);
            String shown = truncatePlain(font, combined, footer.w() - 18);
            g.drawString(font, shown, footer.x() + 13, ty, TEXT_CHAMPAGNE, false);
        } else {
            String hint = truncatePlain(font, TrainHudChrome.cleanPlainText(idleHint), footer.w() - 10);
            g.drawString(font, hint, footer.x() + (footer.w() - font.width(hint)) / 2, ty, TEXT_MUTED, false);
        }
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
            int bdr;
            int txt;
            if (!this.active) {
                top = 0x880D1322;
                bot = 0x94080C17;
                bdr = 0x446E6452;
                txt = 0xFF5F6472;
            } else if (primary) {
                top = hov ? 0xF02B4170 : 0xE81F3157;
                bot = hov ? 0xF61B2B4E : 0xF0131F3A;
                bdr = hov ? BRASS_HI : BRASS;
                txt = hov ? BRASS_HI : TEXT_CHAMPAGNE;
            } else {
                top = hov ? 0xE61C2A49 : 0xD8121C32;
                bot = hov ? 0xEE111A30 : 0xE40B1120;
                bdr = hov ? BRASS : 0x888A6A35;
                txt = hov ? TEXT_CHAMPAGNE : TEXT_SECONDARY;
            }

            QuadBatch geo = QuadBatch.begin(g);
            geo.chamferOctagonV(getX(), getY(), getWidth(), getHeight(), 3.0f, top, bot);
            geo.chamferOutline(getX(), getY(), getWidth(), getHeight(), 3.0f, hov ? 1.0f : 0.8f, bdr, bdr, bdr);
            if (primary && this.active) {
                geo.diamond(getX() + 7.0f, getY() + getHeight() * 0.5f, 1.8f, 1.8f, bdr);
                geo.diamond(getX() + getWidth() - 7.0f, getY() + getHeight() * 0.5f, 1.8f, 1.8f, bdr);
            }
            geo.end();

            Font font = Minecraft.getInstance().font;
            String label = truncatePlain(font, TrainHudChrome.cleanPlainText(getMessage()), getWidth() - 16);
            g.drawString(font, label, getX() + (getWidth() - font.width(label)) / 2,
                    getY() + (getHeight() - 8) / 2, txt, active);
        }
    }

    // ==================== 9. 内部单批次立即模式 2D 矢量四边形提交器 ====================

    private static final class QuadBatch {
        private final Matrix4f pose;
        private float[] pos = new float[256];
        private int[] col = new int[128];
        private int count;

        private QuadBatch(GuiGraphics g) {
            g.flush();
            this.pose = new Matrix4f(g.pose().last().pose());
        }

        static QuadBatch begin(GuiGraphics g) {
            return new QuadBatch(g);
        }

        void end() {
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
            if (count == col.length) {
                col = java.util.Arrays.copyOf(col, col.length * 2);
                pos = java.util.Arrays.copyOf(pos, pos.length * 2);
            }
            pos[count * 2] = x;
            pos[count * 2 + 1] = y;
            col[count++] = argb;
        }

        void quad(float x0, float y0, int c0, float x1, float y1, int c1,
                  float x2, float y2, int c2, float x3, float y3, int c3) {
            v(x0, y0, c0);
            v(x1, y1, c1);
            v(x2, y2, c2);
            v(x3, y3, c3);
        }

        void tri(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2) {
            quad(x0, y0, c0, x1, y1, c1, x2, y2, c2, x2, y2, c2);
        }

        void rect(float x0, float y0, float x1, float y1, int c) {
            quad(x0, y0, c, x1, y0, c, x1, y1, c, x0, y1, c);
        }

        void rectV(float x0, float y0, float x1, float y1, int top, int bot) {
            quad(x0, y0, top, x1, y0, top, x1, y1, bot, x0, y1, bot);
        }

        void rectH(float x0, float y0, float x1, float y1, int left, int right) {
            quad(x0, y0, left, x1, y0, right, x1, y1, right, x0, y1, left);
        }

        void line(float x0, float y0, float x1, float y1, float width, int c) {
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

        void diamond(float cx, float cy, float rx, float ry, int c) {
            quad(cx, cy - ry, c, cx + rx, cy, c, cx, cy + ry, c, cx - rx, cy, c);
        }

        void ring(float cx, float cy, float rIn, float rOut, int segs, int c) {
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

        void halfDiscLeft(float cx, float cy, float r, int c) {
            int segs = 8;
            for (int i = 0; i < segs; i++) {
                float a0 = Mth.HALF_PI + i * Mth.PI / segs;
                float a1 = Mth.HALF_PI + (i + 1) * Mth.PI / segs;
                tri(cx, cy, c, cx + Mth.cos(a0) * r, cy + Mth.sin(a0) * r, c,
                        cx + Mth.cos(a1) * r, cy + Mth.sin(a1) * r, c);
            }
        }

        void halfRingLeft(float cx, float cy, float rIn, float rOut, int segs, int c) {
            for (int i = 0; i < segs; i++) {
                float a0 = Mth.HALF_PI + i * Mth.PI / segs;
                float a1 = Mth.HALF_PI + (i + 1) * Mth.PI / segs;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quad(cx + c0 * rOut, cy + s0 * rOut, c,
                        cx + c1 * rOut, cy + s1 * rOut, c,
                        cx + c1 * rIn, cy + s1 * rIn, c,
                        cx + c0 * rIn, cy + s0 * rIn, c);
            }
        }

        void chamferOctagonV(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.min(c, Math.min(w, h) * 0.48f);
            if (k <= 0.1f) {
                rectV(x, y, x + w, y + h, top, bot);
                return;
            }
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            int lower = TrainHudChrome.lerpColor(top, bot, (h - k) / Math.max(1.0f, h));
            // 上梯形
            quad(x + k, y, top, x + w - k, y, top, x + w, y + k, upper, x, y + k, upper);
            // 中矩形
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h - k, lower, x, y + h - k, lower);
            // 下梯形
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w - k, y + h, bot, x + k, y + h, bot);
        }

        void topCrownOctagonV(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.min(c, Math.min(w * 0.45f, h * 0.85f));
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            quad(x + k, y, top, x + w - k, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h, bot, x, y + h, bot);
        }

        void leftSpine(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.min(c, Math.min(w, h * 0.45f));
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            int lower = TrainHudChrome.lerpColor(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x + k, y, top, x + w, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w, y + h, bot, x + k, y + h, bot);
        }

        void chamferOutline(float x, float y, float w, float h, float c, float thickness,
                            int sideColor, int topColor, int botColor) {
            float k = Math.min(c, Math.min(w, h) * 0.48f);
            line(x + k, y, x + w - k, y, thickness, topColor);
            line(x + w - k, y, x + w, y + k, thickness, topColor);
            line(x + w, y + k, x + w, y + h - k, thickness, sideColor);
            line(x + w, y + h - k, x + w - k, y + h, thickness, botColor);
            line(x + w - k, y + h, x + k, y + h, thickness, botColor);
            line(x + k, y + h, x, y + h - k, thickness, botColor);
            line(x, y + h - k, x, y + k, thickness, sideColor);
            line(x, y + k, x + k, y, thickness, topColor);
        }

        void stubOutlineWithRightNotch(float x, float y, float w, float h, float c, float notchR,
                                       float thickness, int color) {
            float k = Math.min(c, Math.min(w, h) * 0.48f);
            float midY = y + h * 0.5f;
            line(x + k, y, x + w - k, y, thickness, color);
            line(x + w - k, y, x + w, y + k, thickness, color);
            if (midY - notchR > y + k) {
                line(x + w, y + k, x + w, midY - notchR, thickness, color);
            }
            if (y + h - k > midY + notchR) {
                line(x + w, midY + notchR, x + w, y + h - k, thickness, color);
            }
            line(x + w, y + h - k, x + w - k, y + h, thickness, color);
            line(x + w - k, y + h, x + k, y + h, thickness, color);
            line(x + k, y + h, x, y + h - k, thickness, color);
            line(x, y + h - k, x, y + k, thickness, color);
            line(x, y + k, x + k, y, thickness, color);
        }
    }
}
