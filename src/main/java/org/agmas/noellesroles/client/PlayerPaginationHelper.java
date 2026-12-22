// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.contract.client.PlayerSeat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public class PlayerPaginationHelper<T> {
    public interface Layout {
        void reserve(Screen screen);
        int offset(Screen screen);
        int centerY(Screen screen);
        boolean usesStrip(Screen screen);
        int stripY(Screen screen);
        void track(Screen screen, List<Button> widgets);
        void untrack(Screen screen, List<Button> widgets);
    }

    private static Layout layout;
    public static void setLayout(Layout layout) { PlayerPaginationHelper.layout = layout; }

    public static final int PLAYERS_PER_PAGE = 8;
    public static final int HEAD_SLOT_PITCH = 36;
    public static final int SEARCH_BAR_HEIGHT = 18;
    public static final long NO_MATCH_SHAKE_MS = 220L;
    public static final long FOCUS_SWEEP_MS = 320L;
    public static final long FILTER_PULSE_MS = 220L;

    private static final int CASE_TOP = 0xEE111A30;
    private static final int CASE_BOTTOM = 0xF2090E1C;
    private static final int TRAY_TOP = 0x9004070E;
    private static final int TRAY_BOTTOM = 0xA6060B16;
    private static final int SEARCH_BG_TOP = 0xCC050914;
    private static final int SEARCH_BG_BOT = 0xD6080E1D;
    private static final int SEARCH_EMPTY_TOP = 0xCC1A0B10;
    private static final int SEARCH_EMPTY_BOT = 0xD412080C;

    private int appliedOffset;
    private int lastCenterY;
    private int currentPage = 0;
    private List<T> playerEntries = List.of();
    private List<T> filteredEntries = List.of();
    private final List<Button> managedButtons = new ArrayList<>();
    private final List<Button> managedPlayerWidgets = new ArrayList<>();
    private final List<Object> managedWidgetKeys = new ArrayList<>();
    private final List<Float> widgetCurrentX = new ArrayList<>();
    private final List<Integer> widgetTargetX = new ArrayList<>();
    private final Map<Object, Float> lastKnownEntryX = new HashMap<>();

    private final PlayerWidgetCreator<T> widgetCreator;
    private final PaginationTextProvider textProvider;
    private @Nullable Function<T, @Nullable String> entryNameResolver;

    private @Nullable Screen hostScreen;
    private @Nullable EditBox searchBox;
    private String searchQuery = "";
    private boolean suppressingResponder;
    private @Nullable SearchLayout cachedLayout;

    // Animation state (framerate-independent)
    private long lastLayoutAnimMs = -1L;
    private long lastFgAnimMs = -1L;
    private float focusAnim;
    private float hoverAnim;
    private float clearAnim;
    private float clearHoverAnim;
    private float filterBadgeAnim;
    private float noMatchAnim;
    private long focusSweepStartMs = -1L;
    private long noMatchShakeStartMs = -1L;
    private long filterPulseStartMs = -1L;
    private boolean wasSearchFocused;

    public interface PlayerWidgetCreator<T> {
        Button createWidget(int x, int y, T playerEntry, int index);
    }

    public interface PaginationTextProvider {
        String getPageTranslationKey();
        String getPrevTranslationKey();
        String getNextTranslationKey();
    }

    /**
     * Pure-function layout snapshot for the native/classic player selection bar and its bottom-left search box.
     */
    public record SearchLayout(
            boolean visible,
            int panelLeft,
            int panelTop,
            int panelWidth,
            int panelHeight,
            int trayLeft,
            int trayTop,
            int trayWidth,
            int trayHeight,
            int rowY,
            int footerY,
            int searchX,
            int searchY,
            int searchW,
            int searchH,
            int editX,
            int editY,
            int editW,
            int editH,
            int clearX,
            int clearY,
            int clearSize,
            boolean hasPagination,
            int prevX,
            int prevY,
            int prevW,
            int nextX,
            int nextY,
            int nextW,
            int pagerH,
            int pageTextCenterX,
            int pageTextY
    ) {
        public static final SearchLayout EMPTY = new SearchLayout(
                false, 0, 0, 0, 0,
                0, 0, 0, 0,
                0, 0,
                0, 0, 0, 0,
                0, 0, 0, 0,
                0, 0, 0,
                false, 0, 0, 0, 0, 0, 0, 0, 0, 0
        );

        public int panelRight() { return panelLeft + panelWidth; }
        public int panelBottom() { return panelTop + panelHeight; }
        public int searchRight() { return searchX + searchW; }
        public int searchBottom() { return searchY + searchH; }

        public boolean containsPanel(double mx, double my) {
            return visible && mx >= panelLeft && mx < panelRight() && my >= panelTop && my < panelBottom();
        }

        public boolean containsSearch(double mx, double my) {
            return visible && mx >= searchX && mx < searchRight() && my >= searchY && my < searchBottom();
        }

        public boolean containsClear(double mx, double my) {
            return visible && mx >= clearX && mx < clearX + clearSize && my >= clearY && my < clearY + clearSize;
        }
    }

    public PlayerPaginationHelper(PlayerWidgetCreator<T> widgetCreator, PaginationTextProvider textProvider) {
        this.widgetCreator = widgetCreator;
        this.textProvider = textProvider;
    }

    public void setEntryNameResolver(@Nullable Function<T, @Nullable String> resolver) {
        this.entryNameResolver = resolver;
    }

    public String getSearchQuery() {
        return searchQuery;
    }

    public void setPlayerEntries(List<T> playerEntries) {
        this.playerEntries = List.copyOf(playerEntries);
        recomputeFilteredEntries(false);
        int totalPages = getTotalPages();
        if (totalPages <= 0) {
            this.currentPage = 0;
        } else {
            this.currentPage = Math.min(this.currentPage, totalPages - 1);
        }
    }

    // ==================== Pure Headless-Testable Helpers ====================

    public static boolean matchesPlayerName(@Nullable String query, @Nullable String candidateName) {
        if (query == null || query.trim().isEmpty()) {
            return true;
        }
        if (candidateName == null || candidateName.isEmpty()) {
            return false;
        }
        return PinYinUtils.contains(query, candidateName);
    }

    public static List<Integer> filterMatchingIndices(List<String> names, @Nullable String query) {
        List<Integer> result = new ArrayList<>(names.size());
        boolean blank = query == null || query.trim().isEmpty();
        for (int i = 0; i < names.size(); i++) {
            if (blank || matchesPlayerName(query, names.get(i))) {
                result.add(i);
            }
        }
        return result;
    }

    public static float stepDamped(float current, float target, float dtSec, float rate, boolean lowMotion) {
        if (lowMotion || Math.abs(target - current) < 0.004f) {
            return target;
        }
        float alpha = 1.0f - (float) Math.exp(-rate * Mth.clamp(dtSec, 0.001f, 0.08f));
        return Mth.lerp(alpha, current, target);
    }

    public static float computeNoMatchShakeOffsetX(long elapsedMs, boolean lowMotion) {
        if (lowMotion || elapsedMs < 0L || elapsedMs >= NO_MATCH_SHAKE_MS) {
            return 0.0f;
        }
        float u = elapsedMs / (float) NO_MATCH_SHAKE_MS;
        float envelope = (float) Math.pow(1.0f - u, 1.55f);
        return Mth.sin(u * Mth.PI * 3.5f) * 2.6f * envelope;
    }

    public static float computeFocusSweepProgress(long elapsedMs, boolean lowMotion) {
        if (lowMotion || elapsedMs < 0L || elapsedMs >= FOCUS_SWEEP_MS) {
            return -1.0f;
        }
        float u = elapsedMs / (float) FOCUS_SWEEP_MS;
        float inv = 1.0f - u;
        return 1.0f - inv * inv * inv;
    }

    public static SearchLayout solveSearchLayout(
            int screenW,
            int screenH,
            int centerY,
            int totalCount,
            boolean hasPagination
    ) {
        if (totalCount <= 0 || screenW < 180 || screenH < 120) {
            return SearchLayout.EMPTY;
        }
        int anchorSlots = Math.max(4, Math.min(totalCount, PLAYERS_PER_PAGE));
        int desiredPanelW = Math.max(248, anchorSlots * HEAD_SLOT_PITCH + 24);
        int panelW = Math.min(Math.max(176, screenW - 16), desiredPanelW);
        int panelLeft = (screenW - panelW) / 2;

        int rawRowY = centerY + 80;
        int maxBottom = screenH - 4;
        int footerOffsetFromRow = 30;
        int footerBottomPad = 5;
        int rawBottom = rawRowY + footerOffsetFromRow + SEARCH_BAR_HEIGHT + footerBottomPad;
        int shiftUp = rawBottom > maxBottom ? Math.min(rawBottom - maxBottom, 16) : 0;
        int rowY = rawRowY - shiftUp;

        int panelTop = rowY - 12;
        int footerY = rowY + footerOffsetFromRow;
        int panelHeight = (footerY + SEARCH_BAR_HEIGHT + footerBottomPad) - panelTop;

        int trayLeft = panelLeft + 5;
        int trayTop = rowY - 9;
        int trayWidth = panelW - 10;
        int trayHeight = 34;

        int padX = 7;
        int innerW = panelW - padX * 2;
        int searchX = panelLeft + padX;
        int searchY = footerY;
        int searchH = SEARCH_BAR_HEIGHT;

        int prevW = 22;
        int nextW = 22;
        int pageGap = panelW >= 260 ? 44 : 34;
        int pagerTotalW = prevW + pageGap + nextW;

        int searchW;
        int prevX = 0;
        int nextX = 0;
        int pageTextCenterX = 0;
        if (hasPagination) {
            int maxSearchW = Math.max(72, innerW - pagerTotalW - 8);
            searchW = Math.min(136, maxSearchW);
            prevX = panelLeft + panelW - padX - pagerTotalW;
            nextX = panelLeft + panelW - padX - nextW;
            pageTextCenterX = prevX + prevW + pageGap / 2;
        } else {
            searchW = Mth.clamp(Math.round(innerW * 0.50f), 96, Math.min(144, innerW));
        }

        int clearSize = 14;
        int clearX = searchX + searchW - clearSize - 2;
        int clearY = searchY + (searchH - clearSize) / 2;
        int editX = searchX + 18;
        int editY = searchY + 5;
        int editW = Math.max(24, clearX - editX - 2);
        int editH = 10;

        int pageTextY = footerY + (searchH - 8) / 2;

        return new SearchLayout(
                true,
                panelLeft, panelTop, panelW, panelHeight,
                trayLeft, trayTop, trayWidth, trayHeight,
                rowY, footerY,
                searchX, searchY, searchW, searchH,
                editX, editY, editW, editH,
                clearX, clearY, clearSize,
                hasPagination,
                prevX, footerY, prevW,
                nextX, footerY, nextW,
                searchH, pageTextCenterX, pageTextY
        );
    }

    // ==================== Lifecycle & Widget Management ====================

    public void drawPagination(GuiGraphics context, Screen screen, int centerY) {
        if (layout != null) {
            if (layout.usesStrip(screen)) return;
            int offset = layout.offset(screen);
            int delta = offset - appliedOffset;
            if (delta != 0) {
                for (Button widget : managedPlayerWidgets) widget.setY(widget.getY() + delta);
                for (Button button : managedButtons) button.setY(button.getY() + delta);
                appliedOffset = offset;
            }
            centerY = layout.centerY(screen);
        }
        this.hostScreen = screen;
        this.lastCenterY = centerY;
        syncLayoutAndAnimations(screen, centerY);

        if (!(screen instanceof LimitedInventoryScreen)) {
            // Standalone Screen fallback: render both backdrop and foreground inline
            renderBackdrop(context, -10000, -10000, 0.0f);
            renderForeground(context, -10000, -10000, 0.0f);
        }
    }

    public void addPageWidgets(Screen screen) {
        this.hostScreen = screen;
        if (layout != null) {
            layout.reserve(screen);
            if (layout.usesStrip(screen)) {
                unregisterFromHost(screen);
                int y = layout.stripY(screen);
                for (int i = 0; i < playerEntries.size(); i++) {
                    Button widget = widgetCreator.createWidget(screen.width / 2, y, playerEntries.get(i), i);
                    if (widget != null) {
                        widget.visible = false;
                        managedPlayerWidgets.add(widget);
                    }
                }
                layout.track(screen, managedPlayerWidgets);
                appliedOffset = layout.offset(screen);
                return;
            }
        }
        recomputeFilteredEntries(false);
        addStandardWidgets(screen);
        if (layout != null) {
            layout.track(screen, managedPlayerWidgets);
            layout.track(screen, managedButtons);
            appliedOffset = layout.offset(screen);
        }
        if (screen instanceof LimitedInventoryScreen limited && !playerEntries.isEmpty()) {
            limited.registerPaginationHelper(this);
        }
    }

    private void addStandardWidgets(Screen screen) {
        if (playerEntries.isEmpty()) {
            cachedLayout = SearchLayout.EMPTY;
            return;
        }
        int totalPages = getTotalPages();
        if (totalPages > 0) {
            currentPage = Mth.clamp(currentPage, 0, totalPages - 1);
        } else {
            currentPage = 0;
        }

        int centerY = (screen.height - 32) / 2 + (layout == null ? 0 : layout.offset(screen));
        this.lastCenterY = centerY;
        SearchLayout sl = solveSearchLayout(screen.width, screen.height, centerY, playerEntries.size(), totalPages > 1);
        this.cachedLayout = sl;
        ensureSearchBox(sl);

        boolean lowMotion = SleeperModalChrome.isLowMotion();
        managedWidgetKeys.clear();
        widgetCurrentX.clear();
        widgetTargetX.clear();

        if (totalPages > 0) {
            int startIndex = currentPage * PLAYERS_PER_PAGE;
            int endIndex = Math.min(startIndex + PLAYERS_PER_PAGE, filteredEntries.size());
            int visibleCount = endIndex - startIndex;
            int startX = screen.width / 2 - visibleCount * HEAD_SLOT_PITCH / 2 + 9;
            int y = sl.visible() ? sl.rowY() : centerY + 80;

            for (int i = startIndex; i < endIndex; ++i) {
                T playerEntry = filteredEntries.get(i);
                int targetX = startX + HEAD_SLOT_PITCH * (i - startIndex);
                Object key = entryIdentityKey(playerEntry);
                float initialX = targetX;
                if (!lowMotion) {
                    Float prev = lastKnownEntryX.get(key);
                    if (prev != null) {
                        initialX = prev;
                    }
                }
                Button playerWidget = widgetCreator.createWidget(Math.round(initialX), y, playerEntry, i);
                if (playerWidget != null) {
                    managedPlayerWidgets.add(playerWidget);
                    managedWidgetKeys.add(key);
                    widgetCurrentX.add(initialX);
                    widgetTargetX.add(targetX);
                }
            }
        }

        if (totalPages > 1 && sl.visible()) {
            PaginationNavButton prevButton = new PaginationNavButton(
                    sl.prevX(), sl.prevY(), sl.prevW(), sl.pagerH(),
                    Component.translatable(textProvider.getPrevTranslationKey()),
                    -1,
                    button -> {
                        if (currentPage > 0) {
                            snapshotWidgetPositions();
                            currentPage--;
                            refreshPagePreservingSearch(screen);
                        }
                    }
            );
            prevButton.active = currentPage > 0;

            PaginationNavButton nextButton = new PaginationNavButton(
                    sl.nextX(), sl.nextY(), sl.nextW(), sl.pagerH(),
                    Component.translatable(textProvider.getNextTranslationKey()),
                    1,
                    button -> {
                        if (currentPage < totalPages - 1) {
                            snapshotWidgetPositions();
                            currentPage++;
                            refreshPagePreservingSearch(screen);
                        }
                    }
            );
            nextButton.active = currentPage < totalPages - 1;

            managedButtons.add(prevButton);
            managedButtons.add(nextButton);
            ((ScreenWithChildren) screen).addDrawableChild(prevButton);
            ((ScreenWithChildren) screen).addDrawableChild(nextButton);
        }
    }

    public void clearManagedWidgets(ScreenWithChildren screen) {
        clearManagedButtonsOnly(screen);
        if (screen instanceof Screen owner) {
            unregisterFromHost(owner);
        }
    }

    private void clearManagedButtonsOnly(ScreenWithChildren screen) {
        if (layout != null && screen instanceof Screen owner) {
            layout.untrack(owner, managedButtons);
            layout.untrack(owner, managedPlayerWidgets);
        }
        for (Button button : managedButtons) { screen.removeDrawableChild(button); }
        managedButtons.clear();
        for (Button widget : managedPlayerWidgets) { screen.removeDrawableChild(widget); }
        managedPlayerWidgets.clear();
        managedWidgetKeys.clear();
        widgetCurrentX.clear();
        widgetTargetX.clear();
    }

    public void refreshPage(Screen screen) {
        snapshotWidgetPositions();
        clearManagedWidgets((ScreenWithChildren) screen);
        addPageWidgets(screen);
    }

    private void refreshPagePreservingSearch(Screen screen) {
        clearManagedButtonsOnly((ScreenWithChildren) screen);
        addPageWidgets(screen);
    }

    public void onScreenRemoved() {
        if (searchBox != null) {
            searchBox.setFocused(false);
        }
        searchBox = null;
        searchQuery = "";
        cachedLayout = SearchLayout.EMPTY;
        lastKnownEntryX.clear();
        hostScreen = null;
        wasSearchFocused = false;
        focusAnim = 0.0f;
        hoverAnim = 0.0f;
        clearAnim = 0.0f;
        clearHoverAnim = 0.0f;
        filterBadgeAnim = 0.0f;
        noMatchAnim = 0.0f;
        lastLayoutAnimMs = -1L;
        lastFgAnimMs = -1L;
    }

    private void unregisterFromHost(Screen screen) {
        if (screen instanceof LimitedInventoryScreen limited) {
            limited.unregisterPaginationHelper(this);
        }
    }

    private int getTotalPages() {
        return filteredEntries.isEmpty() ? 0 : (int) Math.ceil((double) filteredEntries.size() / PLAYERS_PER_PAGE);
    }

    // ==================== Search Filtering & Name Resolution ====================

    private void recomputeFilteredEntries(boolean triggerNoMatchShake) {
        if (playerEntries.isEmpty()) {
            filteredEntries = List.of();
            return;
        }
        String trimmed = searchQuery == null ? "" : searchQuery.trim();
        if (trimmed.isEmpty()) {
            filteredEntries = playerEntries;
            return;
        }
        List<T> matched = new ArrayList<>(playerEntries.size());
        for (T entry : playerEntries) {
            String name = resolveEntryName(entry);
            if (name != null && matchesPlayerName(trimmed, name)) {
                matched.add(entry);
            }
        }
        filteredEntries = List.copyOf(matched);
        if (triggerNoMatchShake && filteredEntries.isEmpty()) {
            noMatchShakeStartMs = Util.getMillis();
        }
    }

    private @Nullable String resolveEntryName(@Nullable T entry) {
        if (entry == null) {
            return null;
        }
        if (entryNameResolver != null) {
            String custom = entryNameResolver.apply(entry);
            if (custom != null && !custom.isEmpty()) {
                return custom;
            }
        }
        if (entry instanceof PlayerInfo info) {
            return info.getProfile() != null ? info.getProfile().getName() : null;
        }
        if (entry instanceof Player p) {
            return p.getGameProfile() != null ? p.getGameProfile().getName() : p.getName().getString();
        }
        if (entry instanceof UUID uuid) {
            Minecraft mc = Minecraft.getInstance();
            PlayerInfo info = (mc != null && mc.getConnection() != null)
                    ? mc.getConnection().getPlayerInfo(uuid)
                    : null;
            if (info == null) {
                info = ClientSkinCache.getCachedPlayerInfo(uuid);
            }
            return info != null && info.getProfile() != null ? info.getProfile().getName() : null;
        }
        if (entry instanceof PlayerSeat seat) {
            PlayerInfo info = seat.seatInfo();
            if (info != null && info.getProfile() != null) {
                return info.getProfile().getName();
            }
            Player entity = seat.seatEntity();
            if (entity != null) {
                return entity.getName().getString();
            }
            Component label = seat.seatLabel();
            return label != null ? TrainHudChrome.cleanPlainText(label) : null;
        }
        if (entry instanceof Component component) {
            return TrainHudChrome.cleanPlainText(component);
        }
        if (entry instanceof CharSequence cs) {
            return cs.toString();
        }
        return null;
    }

    private static Object entryIdentityKey(@Nullable Object entry) {
        if (entry instanceof PlayerInfo info && info.getProfile() != null && info.getProfile().getId() != null) {
            return info.getProfile().getId();
        }
        if (entry instanceof Player p) {
            return p.getUUID();
        }
        return entry != null ? entry : "";
    }

    private void snapshotWidgetPositions() {
        int count = Math.min(managedPlayerWidgets.size(), Math.min(managedWidgetKeys.size(), widgetCurrentX.size()));
        for (int i = 0; i < count; i++) {
            lastKnownEntryX.put(managedWidgetKeys.get(i), widgetCurrentX.get(i));
        }
    }

    private void ensureSearchBox(SearchLayout sl) {
        if (!sl.visible()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) {
            return;
        }
        if (searchBox == null) {
            searchBox = new EditBox(mc.font, sl.editX(), sl.editY(), sl.editW(), sl.editH(), Component.empty());
            searchBox.setBordered(false);
            searchBox.setMaxLength(48);
            searchBox.setTextColor(SleeperModalChrome.TEXT_CHAMPAGNE);
            searchBox.setTextColorUneditable(SleeperModalChrome.TEXT_MUTED);
            searchBox.setResponder(this::onSearchQueryChanged);
            if (!searchQuery.isEmpty()) {
                suppressingResponder = true;
                try {
                    searchBox.setValue(searchQuery);
                } finally {
                    suppressingResponder = false;
                }
            }
        } else {
            searchBox.setX(sl.editX());
            searchBox.setY(sl.editY());
            searchBox.setWidth(sl.editW());
            searchBox.setHeight(sl.editH());
        }
    }

    private void onSearchQueryChanged(String nextText) {
        if (suppressingResponder) {
            return;
        }
        String sanitized = nextText == null ? "" : nextText;
        if (sanitized.equals(this.searchQuery)) {
            return;
        }
        snapshotWidgetPositions();
        this.searchQuery = sanitized;
        this.currentPage = 0;
        this.filterPulseStartMs = Util.getMillis();
        recomputeFilteredEntries(true);
        if (hostScreen != null) {
            refreshPagePreservingSearch(hostScreen);
        }
    }

    // ==================== Rendering & Animations ====================

    private void syncLayoutAndAnimations(Screen screen, int centerY) {
        if (playerEntries.isEmpty()) {
            cachedLayout = SearchLayout.EMPTY;
            return;
        }
        int totalPages = getTotalPages();
        SearchLayout sl = solveSearchLayout(screen.width, screen.height, centerY, playerEntries.size(), totalPages > 1);
        cachedLayout = sl;
        ensureSearchBox(sl);

        if (sl.visible() && managedButtons.size() >= 2) {
            managedButtons.get(0).setPosition(sl.prevX(), sl.prevY());
            managedButtons.get(1).setPosition(sl.nextX(), sl.nextY());
        }

        long now = Util.getMillis();
        float dt = lastLayoutAnimMs < 0L ? 0.016f : Mth.clamp((now - lastLayoutAnimMs) / 1000.0f, 0.001f, 0.08f);
        lastLayoutAnimMs = now;
        boolean lowMotion = SleeperModalChrome.isLowMotion();

        int count = Math.min(managedPlayerWidgets.size(), Math.min(widgetCurrentX.size(), widgetTargetX.size()));
        for (int i = 0; i < count; i++) {
            float cur = widgetCurrentX.get(i);
            float target = widgetTargetX.get(i);
            float next = stepDamped(cur, target, dt, 18.0f, lowMotion);
            widgetCurrentX.set(i, next);
            managedPlayerWidgets.get(i).setX(Math.round(next));
            if (sl.visible()) {
                managedPlayerWidgets.get(i).setY(sl.rowY());
            }
        }
    }

    /** Draws the component frame & recessed head tray behind the player-head Button widgets. */
    public void renderBackdrop(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (hostScreen == null || playerEntries.isEmpty()) {
            return;
        }
        if (layout != null && layout.usesStrip(hostScreen)) {
            return;
        }
        if (cachedLayout == null || !cachedLayout.visible()) {
            int cy = layout != null ? layout.centerY(hostScreen) : (hostScreen.height - 32) / 2;
            syncLayoutAndAnimations(hostScreen, cy);
        }
        SearchLayout sl = cachedLayout;
        if (sl == null || !sl.visible()) {
            return;
        }
        boolean lowMotion = SleeperModalChrome.isLowMotion();

        float x = sl.panelLeft();
        float y = sl.panelTop();
        float w = sl.panelWidth();
        float h = sl.panelHeight();

        VectorBatch geo = VectorBatch.begin(g);

        // 1. Soft drop shadow
        if (!lowMotion) {
            for (int i = 3; i >= 1; i--) {
                float sp = i * 1.1f;
                int aTop = Math.round((0.14f - i * 0.03f) * 255.0f);
                int aBot = Math.round((0.24f - i * 0.04f) * 255.0f);
                geo.fillChamferGradientOctagon(
                        x - sp * 0.45f, y + sp * 0.65f + 0.7f,
                        w + sp * 0.9f, h + sp * 0.75f,
                        3.5f + i * 0.35f,
                        (aTop << 24), (aBot << 24));
            }
        } else {
            geo.fillChamferOctagon(x + 1.0f, y + 1.5f, w, h, 3.5f, 0x3E000000);
        }

        // 2. Midnight Morocco leather panel + brushed brass double frame + micro-rivets
        geo.fillChamferGradientOctagon(x, y, w, h, 3.5f, CASE_TOP, CASE_BOTTOM);
        if (!lowMotion) {
            geo.line(x + 4.5f, y + 0.9f, x + w - 4.5f, y + 0.9f, 0.55f, 0x24FFFFFF);
        }
        geo.strokeChamferOctagonRing(x, y, w, h, 3.5f, 0.9f,
                SleeperModalChrome.BRASS_DIM, SleeperModalChrome.BRASS_DIM, 0xFF5A4524);
        if (!lowMotion) {
            float ic = NocturnalUiMotion.innerChamfer(3.5f, 1.4f);
            geo.strokeChamferOctagonRing(x + 1.4f, y + 1.4f, w - 2.8f, h - 2.8f, ic, 0.5f,
                    0x44D0A658, 0x38D0A658, 0x308A6A35);
            float rInset = 3.8f;
            for (float rx : new float[]{x + rInset, x + w - rInset}) {
                for (float ry : new float[]{y + rInset, y + h - rInset}) {
                    geo.disc(rx, ry, 0.95f, 8, 0x88050811);
                    geo.disc(rx, ry, 0.6f, 8, 0xC6F4D894);
                }
            }
        }

        // 3. Recessed head tray
        geo.fillChamferGradientOctagon(sl.trayLeft(), sl.trayTop(), sl.trayWidth(), sl.trayHeight(), 2.2f,
                TRAY_TOP, TRAY_BOTTOM);
        geo.rectV(sl.trayLeft() + 2.0f, sl.trayTop(), sl.trayLeft() + sl.trayWidth() - 2.0f, sl.trayTop() + 1.8f,
                0x56000000, 0x00000000);
        geo.strokeChamferOctagonRing(sl.trayLeft(), sl.trayTop(), sl.trayWidth(), sl.trayHeight(), 2.2f, 0.55f,
                0x368A6A35, 0x368A6A35, 0x368A6A35);

        // 4. Subtle filter-settle brass shimmer pulse across tray top edge
        if (!lowMotion && filterPulseStartMs > 0L) {
            long elapsed = Util.getMillis() - filterPulseStartMs;
            if (elapsed >= 0L && elapsed < FILTER_PULSE_MS) {
                float u = elapsed / (float) FILTER_PULSE_MS;
                float glow = Mth.sin(u * Mth.PI);
                int shimmerCol = TrainHudChrome.withFixedAlpha(SleeperModalChrome.BRASS_HI, Math.round(72.0f * glow));
                geo.rectH(sl.trayLeft() + 3.0f, sl.trayTop() + 0.6f,
                        sl.trayLeft() + sl.trayWidth() * 0.5f, sl.trayTop() + 1.6f,
                        0x00F4D894, shimmerCol);
                geo.rectH(sl.trayLeft() + sl.trayWidth() * 0.5f, sl.trayTop() + 0.6f,
                        sl.trayLeft() + sl.trayWidth() - 3.0f, sl.trayTop() + 1.6f,
                        shimmerCol, 0x00F4D894);
            }
        }

        // 5. Highlight halo when narrowing down to a single exact match
        if (!searchQuery.trim().isEmpty() && filteredEntries.size() == 1 && managedPlayerWidgets.size() == 1) {
            Button sole = managedPlayerWidgets.getFirst();
            float pulse = lowMotion ? 0.6f : (0.5f + 0.5f * Mth.sin(Util.getMillis() * 0.007f));
            int ringCol = TrainHudChrome.withFixedAlpha(SleeperModalChrome.BRASS_HI, Math.round((0.55f + 0.35f * pulse) * 255.0f));
            geo.strokeChamferOctagonRing(sole.getX() - 9.0f, sole.getY() - 9.0f, 34.0f, 34.0f, 2.5f, 1.0f,
                    ringCol, ringCol, ringCol);
        }

        // 6. Hairline divider between head tray and bottom utility bar
        float divY = sl.footerY() - 2.2f;
        geo.line(x + 6.0f, divY, x + w - 6.0f, divY, 0.5f, 0x3C8A6A35);

        geo.end();
    }

    /** Draws the bottom-left search well, EditBox, match counter, pagination text, and no-match message. */
    public void renderForeground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (hostScreen == null || playerEntries.isEmpty()) {
            return;
        }
        if (layout != null && layout.usesStrip(hostScreen)) {
            return;
        }
        SearchLayout sl = cachedLayout;
        if (sl == null || !sl.visible()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) {
            return;
        }
        Font font = mc.font;
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        long now = Util.getMillis();
        float dt = lastFgAnimMs < 0L ? 0.016f : Mth.clamp((now - lastFgAnimMs) / 1000.0f, 0.001f, 0.08f);
        lastFgAnimMs = now;

        boolean focused = searchBox != null && searchBox.isFocused();
        if (focused && !wasSearchFocused) {
            focusSweepStartMs = now;
        }
        wasSearchFocused = focused;

        boolean hasQuery = !searchQuery.isEmpty();
        boolean hasTrimmedQuery = !searchQuery.trim().isEmpty();
        boolean noMatch = hasTrimmedQuery && filteredEntries.isEmpty();
        boolean hoveredSearch = sl.containsSearch(mouseX, mouseY);
        boolean hoveredClear = hasQuery && sl.containsClear(mouseX, mouseY);

        focusAnim = stepDamped(focusAnim, focused ? 1.0f : 0.0f, dt, 16.0f, lowMotion);
        hoverAnim = stepDamped(hoverAnim, (hoveredSearch && !focused) ? 1.0f : 0.0f, dt, 16.0f, lowMotion);
        clearAnim = stepDamped(clearAnim, hasQuery ? 1.0f : 0.0f, dt, 18.0f, lowMotion);
        clearHoverAnim = stepDamped(clearHoverAnim, hoveredClear ? 1.0f : 0.0f, dt, 18.0f, lowMotion);
        filterBadgeAnim = stepDamped(filterBadgeAnim, hasTrimmedQuery ? 1.0f : 0.0f, dt, 16.0f, lowMotion);
        noMatchAnim = stepDamped(noMatchAnim, noMatch ? 1.0f : 0.0f, dt, 16.0f, lowMotion);

        float shakeX = noMatchShakeStartMs > 0L
                ? computeNoMatchShakeOffsetX(now - noMatchShakeStartMs, lowMotion)
                : 0.0f;

        float sx = sl.searchX() + shakeX;
        float sy = sl.searchY();
        float sw = sl.searchW();
        float sh = sl.searchH();

        if (searchBox != null) {
            searchBox.setX(Math.round(sl.editX() + shakeX));
            searchBox.setY(sl.editY());
            searchBox.setWidth(sl.editW());
            searchBox.setHeight(sl.editH());
            searchBox.setTextColor(noMatch ? SleeperModalChrome.TEXT_DANGER_SOFT : SleeperModalChrome.TEXT_CHAMPAGNE);
        }

        // 1. Recessed Bottom-Left Search Well
        float highlightT = Math.max(focusAnim, hoverAnim * 0.42f);
        int bgTop = TrainHudChrome.lerpColor(SEARCH_BG_TOP, SEARCH_EMPTY_TOP, noMatchAnim);
        int bgBot = TrainHudChrome.lerpColor(SEARCH_BG_BOT, SEARCH_EMPTY_BOT, noMatchAnim);
        int baseRim = TrainHudChrome.lerpColor(
                SleeperModalChrome.SEARCH_BORDER_IDLE,
                SleeperModalChrome.BRASS_HI,
                highlightT);
        int rimCol = TrainHudChrome.lerpColor(baseRim, SleeperModalChrome.SEARCH_BORDER_EMPTY, noMatchAnim);

        VectorBatch geo = VectorBatch.begin(g);
        if (!lowMotion && focusAnim > 0.03f) {
            int halo = TrainHudChrome.withFixedAlpha(
                    noMatch ? SleeperModalChrome.SEARCH_BORDER_EMPTY : SleeperModalChrome.BRASS_HI,
                    Math.round(42.0f * focusAnim));
            geo.strokeChamferOctagonRing(sx - 1.1f, sy - 1.1f, sw + 2.2f, sh + 2.2f,
                    NocturnalUiMotion.outerChamfer(2.4f, 1.1f), 1.1f, halo, halo, halo);
        }
        geo.fillChamferGradientOctagon(sx, sy, sw, sh, 2.4f, bgTop, bgBot);
        geo.rectV(sx + 2.0f, sy + 0.8f, sx + sw - 2.0f, sy + 2.6f, 0x5A000000, 0x00000000);

        // Diagonal gilt focus sweep across search well
        float sweepU = focusSweepStartMs > 0L ? computeFocusSweepProgress(now - focusSweepStartMs, lowMotion) : -1.0f;
        if (sweepU >= 0.0f && sweepU < 1.0f) {
            float bandW = 20.0f;
            float cx = sx - bandW + (sw + bandW * 2.0f) * sweepU;
            float x0T = Mth.clamp(cx - bandW * 0.5f + 5.0f, sx + 1.5f, sx + sw - 1.5f);
            float x1T = Mth.clamp(cx + bandW * 0.5f + 5.0f, sx + 1.5f, sx + sw - 1.5f);
            float x0B = Mth.clamp(cx - bandW * 0.5f - 5.0f, sx + 1.5f, sx + sw - 1.5f);
            float x1B = Mth.clamp(cx + bandW * 0.5f - 5.0f, sx + 1.5f, sx + sw - 1.5f);
            if (x1T > x0T && x1B > x0B) {
                int alpha = Math.round(36.0f * Mth.sin(sweepU * Mth.PI));
                int sheen = TrainHudChrome.withFixedAlpha(SleeperModalChrome.BRASS_HI, alpha);
                geo.quad(x0T, sy + 1.0f, sheen, x1T, sy + 1.0f, sheen,
                        x1B, sy + sh - 1.0f, sheen, x0B, sy + sh - 1.0f, sheen);
            }
        }

        geo.strokeChamferOctagonRing(sx, sy, sw, sh, 2.4f, focused ? 1.0f : 0.85f, rimCol, rimCol, rimCol);

        // Vector magnifying glass icon
        float gx = sx + 8.5f;
        float gy = sy + sh * 0.5f - 0.6f;
        int iconCol = TrainHudChrome.lerpColor(
                TrainHudChrome.lerpColor(SleeperModalChrome.BRASS_DIM, SleeperModalChrome.BRASS_HI, highlightT),
                SleeperModalChrome.SEARCH_BORDER_EMPTY,
                noMatchAnim);
        geo.ring(gx, gy, 2.0f, 2.95f, 10, iconCol);
        geo.line(gx + 1.9f, gy + 1.9f, gx + 4.2f, gy + 4.2f, 1.0f, iconCol);

        // Animated clear 'x' button
        if (clearAnim > 0.03f) {
            float ccx = sl.clearX() + shakeX + sl.clearSize() * 0.5f;
            float ccy = sl.clearY() + sl.clearSize() * 0.5f;
            if (clearHoverAnim > 0.03f) {
                int pillBg = TrainHudChrome.withFixedAlpha(0xFF4A2028, Math.round(140.0f * clearAnim * clearHoverAnim));
                geo.fillChamferOctagon(sl.clearX() + shakeX + 1.0f, sl.clearY() + 1.0f,
                        sl.clearSize() - 2.0f, sl.clearSize() - 2.0f, 1.8f, pillBg);
            }
            float r = (1.6f + 0.7f * clearAnim);
            int xCol = TrainHudChrome.withFixedAlpha(
                    TrainHudChrome.lerpColor(SleeperModalChrome.TEXT_MUTED, SleeperModalChrome.TEXT_DANGER_SOFT, clearHoverAnim),
                    Math.round(235.0f * clearAnim));
            geo.line(ccx - r, ccy - r, ccx + r, ccy + r, 1.0f, xCol);
            geo.line(ccx + r, ccy - r, ccx - r, ccy + r, 1.0f, xCol);
        }
        geo.end();

        // 2. Placeholder & EditBox rendering
        if (searchBox != null) {
            if (searchQuery.isEmpty()) {
                String hint = TrainHudChrome.cleanPlainText(
                        Component.translatable("hud.pagination.search.placeholder"));
                int hintOffset = focused ? 4 : 0;
                int avail = Math.max(12, sl.editW() - hintOffset);
                String shownHint = SleeperModalChrome.truncatePlain(font, hint, avail);
                int hintCol = focused ? 0x787E8AA4 : 0xB8919BB3;
                NocturnalUiMotion.drawSafeString(g, font, shownHint,
                        Math.round(sl.editX() + shakeX) + hintOffset, sl.editY(), hintCol, false);
            }
            searchBox.render(g, mouseX, mouseY, delta);
        }

        // 3. Pagination text OR match count / shortcut badge on the bottom-right
        int totalPages = getTotalPages();
        if (sl.hasPagination() && totalPages > 1) {
            String pageStr = (currentPage + 1) + " / " + totalPages;
            int pw = font.width(pageStr);
            NocturnalUiMotion.drawSafeString(g, font, pageStr,
                    sl.pageTextCenterX() - pw / 2, sl.pageTextY(),
                    SleeperModalChrome.TEXT_CHAMPAGNE, false);

            // Compact match count between search box and pager if room allows
            if (filterBadgeAnim > 0.05f) {
                String countStr = filteredEntries.size() + "/" + playerEntries.size();
                int cw = font.width(countStr);
                int gapLeft = sl.searchRight() + 5;
                int gapRight = sl.prevX() - 5;
                if (gapRight - gapLeft >= cw) {
                    int cx = gapLeft + (gapRight - gapLeft - cw) / 2;
                    int badgeInk = TrainHudChrome.withFixedAlpha(
                            noMatch ? SleeperModalChrome.TEXT_DANGER_SOFT : SleeperModalChrome.BRASS_HI,
                            Math.round(230.0f * filterBadgeAnim));
                    NocturnalUiMotion.drawSafeString(g, font, countStr, cx, sl.pageTextY(), badgeInk, false);
                }
            }
        } else {
            int rightEdge = sl.panelRight() - 7;
            int availRight = rightEdge - (sl.searchRight() + 6);
            if (availRight >= 28) {
                if (filterBadgeAnim > 0.05f) {
                    Component badgeComp = noMatch
                            ? Component.translatable("hud.pagination.search.no_match_short")
                            : Component.translatable("hud.pagination.search.count",
                                    filteredEntries.size(), playerEntries.size());
                    String badgeStr = SleeperModalChrome.truncatePlain(font,
                            TrainHudChrome.cleanPlainText(badgeComp), availRight);
                    int badgeInk = TrainHudChrome.withFixedAlpha(
                            noMatch ? SleeperModalChrome.TEXT_DANGER_SOFT : SleeperModalChrome.BRASS_HI,
                            Math.round(235.0f * filterBadgeAnim));
                    NocturnalUiMotion.drawSafeString(g, font, badgeStr,
                            rightEdge - font.width(badgeStr), sl.pageTextY(), badgeInk, false);
                } else {
                    String hintStr = SleeperModalChrome.truncatePlain(font,
                            TrainHudChrome.cleanPlainText(Component.translatable("hud.pagination.search.shortcut")),
                            availRight);
                    NocturnalUiMotion.drawSafeString(g, font, hintStr,
                            rightEdge - font.width(hintStr), sl.pageTextY(), 0xFF7B859C, false);
                }
            }
        }

        // 4. Empty search result message inside recessed head tray
        if (noMatch) {
            String emptyMsg = TrainHudChrome.cleanPlainText(
                    Component.translatable("hud.pagination.search.empty"));
            String fitted = SleeperModalChrome.truncatePlain(font, emptyMsg, Math.max(40, sl.trayWidth() - 16));
            int ex = sl.trayLeft() + (sl.trayWidth() - font.width(fitted)) / 2;
            int ey = sl.trayTop() + (sl.trayHeight() - 8) / 2;
            NocturnalUiMotion.drawSafeString(g, font, fitted, ex, ey, SleeperModalChrome.TEXT_DANGER_SOFT, false);
        }
    }

    // ==================== Input Routing ====================

    public boolean isSearchFocused() {
        return searchBox != null && searchBox.isFocused();
    }

    public void blurSearch() {
        if (searchBox != null) {
            searchBox.setFocused(false);
        }
    }

    public boolean focusSearch() {
        if (cachedLayout == null || !cachedLayout.visible() || playerEntries.isEmpty()) {
            return false;
        }
        ensureSearchBox(cachedLayout);
        if (searchBox == null) {
            return false;
        }
        searchBox.setFocused(true);
        focusSweepStartMs = Util.getMillis();
        return true;
    }

    public boolean containsPoint(double mouseX, double mouseY) {
        return cachedLayout != null && cachedLayout.containsPanel(mouseX, mouseY);
    }

    public boolean handleMouseClicked(double mouseX, double mouseY, int button) {
        if (cachedLayout == null || !cachedLayout.visible() || playerEntries.isEmpty()) {
            return false;
        }
        if (layout != null && hostScreen != null && layout.usesStrip(hostScreen)) {
            return false;
        }
        SearchLayout sl = cachedLayout;
        if (button == 0 && !searchQuery.isEmpty() && sl.containsClear(mouseX, mouseY)) {
            clearSearchQuery(true);
            return true;
        }
        if (sl.containsSearch(mouseX, mouseY)) {
            ensureSearchBox(sl);
            if (searchBox != null) {
                searchBox.setFocused(true);
                focusSweepStartMs = Util.getMillis();
                searchBox.mouseClicked(mouseX, mouseY, button);
                return true;
            }
        } else if (isSearchFocused()) {
            blurSearch();
        }
        return false;
    }

    public boolean handleKeyPressed(Screen screen, int keyCode, int scanCode, int modifiers) {
        if (cachedLayout == null || !cachedLayout.visible() || playerEntries.isEmpty()) {
            return false;
        }
        if (layout != null && layout.usesStrip(screen)) {
            return false;
        }
        if (isSearchFocused() && searchBox != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                if (!searchQuery.isEmpty()) {
                    clearSearchQuery(false);
                    return true;
                }
                blurSearch();
                return false;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (filteredEntries.size() == 1 && managedPlayerWidgets.size() == 1) {
                    Button sole = managedPlayerWidgets.getFirst();
                    blurSearch();
                    sole.onPress();
                    return true;
                }
                blurSearch();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_TAB) {
                blurSearch();
                return true;
            }
            searchBox.keyPressed(keyCode, scanCode, modifiers);
            // Swallow all typing/inventory/hotbar keys (E, U, 1-9, Space, etc.) while search input has focus
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SLASH) {
            return focusSearch();
        }
        return false;
    }

    public boolean handleCharTyped(char codePoint, int modifiers) {
        if (cachedLayout == null || !cachedLayout.visible() || !isSearchFocused() || searchBox == null) {
            return false;
        }
        if (layout != null && hostScreen != null && layout.usesStrip(hostScreen)) {
            return false;
        }
        return searchBox.charTyped(codePoint, modifiers);
    }

    private void clearSearchQuery(boolean keepFocus) {
        if (searchBox != null) {
            searchBox.setValue("");
            searchBox.setFocused(keepFocus);
        } else {
            onSearchQueryChanged("");
        }
        noMatchShakeStartMs = -1L;
    }

    public interface ScreenWithChildren {
        void addDrawableChild(Button button);
        void removeDrawableChild(Button button);
        void clearChildren();
    }

    /** Sleek Midnight-Brass chevron pagination button preserving original prev/next translation labels. */
    private static final class PaginationNavButton extends Button {
        private final int direction;
        private float hoverT;
        private long lastMs = -1L;

        PaginationNavButton(int x, int y, int width, int height, Component message, int direction, OnPress onPress) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.direction = direction;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            if (!this.visible) {
                return;
            }
            long now = Util.getMillis();
            float dt = lastMs < 0L ? 0.016f : Mth.clamp((now - lastMs) / 1000.0f, 0.001f, 0.08f);
            lastMs = now;
            boolean lowMotion = SleeperModalChrome.isLowMotion();
            boolean activeHover = this.active && this.isHovered();
            hoverT = stepDamped(hoverT, activeHover ? 1.0f : 0.0f, dt, 18.0f, lowMotion);

            float x = getX();
            float y = getY();
            float w = getWidth();
            float h = getHeight();

            int topCol = !this.active ? 0x990A101E
                    : TrainHudChrome.lerpColor(0xD8152340, 0xEE243862, hoverT);
            int botCol = !this.active ? 0xA8070B16
                    : TrainHudChrome.lerpColor(0xE20C1528, 0xF2162442, hoverT);
            int borderCol = !this.active ? 0x44606A80
                    : TrainHudChrome.lerpColor(0xAA8A6A35, SleeperModalChrome.BRASS_HI, hoverT);
            int arrowCol = !this.active ? 0x66646E85
                    : TrainHudChrome.lerpColor(SleeperModalChrome.BRASS, SleeperModalChrome.TEXT_CHAMPAGNE, hoverT);

            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(x, y, w, h, 2.2f, topCol, botCol);
            geo.strokeChamferOctagonRing(x, y, w, h, 2.2f, activeHover ? 1.0f : 0.8f, borderCol, borderCol, borderCol);
            float cx = x + w * 0.5f;
            float cy = y + h * 0.5f;
            float tipX = cx + direction * 2.2f;
            float backX = cx - direction * 1.8f;
            geo.line(backX, cy - 3.3f, tipX, cy, 1.15f, arrowCol);
            geo.line(tipX, cy, backX, cy + 3.3f, 1.15f, arrowCol);
            geo.end();
        }

        @Override
        public void renderString(GuiGraphics context, Font textRenderer, int color) {
        }
    }
}
