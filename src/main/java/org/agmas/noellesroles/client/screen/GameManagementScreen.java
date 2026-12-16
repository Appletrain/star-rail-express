// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.widget.custom_button.ModernButton;
import org.agmas.noellesroles.commands.GameUtilsCommand;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * 「列车长总控调度台 (Trainmaster Game Management Console)」
 *
 * <p>升级至 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革 + 双层 45° 拉丝黄铜切角外框 + 黄铜分类标签页与
 * 降饱和语义火漆色带指令行，根除 {@code java.awt.Color} 随机霓虹色与赛博蓝框 {@code #1E3060}。</p>
 */
@Environment(EnvType.CLIENT)
public class GameManagementScreen extends Screen {
    Screen parent;

    public enum EntryType {
        LABEL, BUTTON, SEPARATOR
    }

    public static class Entry {
        public final EntryType type;
        public final Component text;
        public final String command;
        public final int color;

        private Entry(EntryType type, Component text, String command, int color) {
            this.type = type;
            this.text = text;
            this.command = command;
            this.color = color;
        }

        public static Entry label(String key) {
            return new Entry(EntryType.LABEL, Component.translatable(key).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD),
                    null, 0xFFD0A658);
        }

        public static Entry label(String key, int color) {
            return new Entry(EntryType.LABEL, Component.translatable(key).withStyle(ChatFormatting.BOLD), null, color);
        }

        public static Entry label(Component text, int color) {
            return new Entry(EntryType.LABEL, text, null, color);
        }

        public static Entry button(String key, String command) {
            return new Entry(EntryType.BUTTON, Component.translatable(key), command, 0xFFC8A258);
        }

        public static Entry button(String key, String command, int color) {
            return new Entry(EntryType.BUTTON, Component.translatable(key), command, color);
        }

        public static Entry button(Component text, String command, int color) {
            return new Entry(EntryType.BUTTON, text, command, color);
        }

        public static Entry separator() {
            return new Entry(EntryType.SEPARATOR, Component.empty(), null, 0xFF8A6A35);
        }
    }

    public static class Category {
        public final String labelKey;
        public final int color;
        public final List<Entry> entries = new ArrayList<>();

        public Category(String labelKey, int color) {
            this.labelKey = labelKey;
            this.color = color;
        }

        public Category add(Entry e) {
            entries.add(e);
            return this;
        }

        public Category section(String titleKey) {
            return section(titleKey, color);
        }

        public Category section(String titleKey, int titleColor) {
            entries.add(Entry.label(titleKey, titleColor));
            entries.add(Entry.separator());
            return this;
        }
    }

    private static final int[] WAX_ACCENT_CYCLE = {
            0xFFD0A658, 0xFF47B384, 0xFF5D8AD4, 0xFFD45560, 0xFFB068C8, 0xFFE0A445
    };

    public static final Random random = new Random();
    public static final List<Category> CATEGORIES = initializeCategories();

    private static List<Category> initializeCategories() {
        List<Category> categories = new ArrayList<>();
        Category game = new Category("screen.game_manage.category.game", 0xFFD0A658);
        {
            var section = game.section("screen.game_manage.section.start", 0xFFD0A658);
            int idx = 0;
            for (var gameMode : SREGameModes.GAME_MODES.keySet()) {
                section.add(Entry.button(Component.literal(gameMode.getPath()), "tmm:start " + gameMode,
                        WAX_ACCENT_CYCLE[idx++ % WAX_ACCENT_CYCLE.length]));
            }
        }
        {
            var section = game.section("screen.game_manage.section.win", 0xFFB068C8);
            int idx = 0;
            for (var status : GameUtilsCommand.WinStatusSuggestions.allWinStatus) {
                var statusName = status.toString().toLowerCase(Locale.ROOT);
                section.add(Entry.button(Component.translatable("announcement.star.win." + statusName)
                                .append(Component.literal(" " + statusName).withStyle(ChatFormatting.GRAY)),
                        "tmm:game win " + statusName,
                        WAX_ACCENT_CYCLE[idx++ % WAX_ACCENT_CYCLE.length]));
            }
        }
        game.section("screen.game_manage.section.stop", 0xFFD45560)
                .add(Entry.button("screen.game_manage.btn.stop", "tmm:stop", 0xFFE0A445))
                .add(Entry.button("screen.game_manage.btn.stop_force", "tmm:stop force", 0xFFD45560));
        game.section("screen.game_manage.section.vote", 0xFF47B384)
                .add(Entry.button("screen.game_manage.btn.vote_10s", "tmm:votemap 200", 0xFF47B384))
                .add(Entry.button("screen.game_manage.btn.vote_20s", "tmm:votemap 400", 0xFF47B384))
                .add(Entry.button("screen.game_manage.btn.vote_30s", "tmm:votemap 600", 0xFF47B384));
        categories.add(game);

        Category effects = new Category("screen.game_manage.category.effects", 0xFF47B384);
        effects.section("screen.game_manage.section.blackout", 0xFF47B384)
                .add(Entry.button("screen.game_manage.btn.trigger_blackout", "tmm:game blackout", 0xFF53A8CC))
                .add(Entry.button("screen.game_manage.btn.stop_blackout", "tmm:game blackout stop", 0xFF47B384));
        effects.section("screen.game_manage.section.psycho", 0xFFD45560)
                .add(Entry.button("screen.game_manage.btn.trigger_psycho", "tmm:game psycho", 0xFFD45560))
                .add(Entry.button("screen.game_manage.btn.stop_psycho", "tmm:game psycho stop", 0xFF5D8AD4));
        effects.section("screen.game_manage.section.timestop", 0xFFE0A445)
                .add(Entry.button("screen.game_manage.btn.trigger_timestop_5s",
                        "tmm:game timestop 100 \"5s Time Stop\"", 0xFFE0A445))
                .add(Entry.button("screen.game_manage.btn.trigger_timestop_10s",
                        "tmm:game timestop 200 \"10s Time Stop\"", 0xFFE0A445))
                .add(Entry.button("screen.game_manage.btn.trigger_timestop_20s",
                        "tmm:game timestop 400 \"20s Time Stop\"", 0xFFE0A445))
                .add(Entry.button("screen.game_manage.btn.trigger_timestop_30s",
                        "tmm:game timestop 600 \"30s Time Stop\"", 0xFFE0A445))
                .add(Entry.button("screen.game_manage.btn.stop_timestop", "tmm:game timestop stop", 0xFF5D8AD4));
        categories.add(effects);

        Category world = new Category("screen.game_manage.category.world", 0xFFE0A445);
        world.section("screen.game_manage.section.time", 0xFFE0A445)
                .add(Entry.button("screen.game_manage.btn.time_day", "time set day", 0xFFE0A445))
                .add(Entry.button("screen.game_manage.btn.time_noon", "time set noon", 0xFFF4D894))
                .add(Entry.button("screen.game_manage.btn.time_night", "time set night", 0xFF5D8AD4))
                .add(Entry.button("screen.game_manage.btn.time_midnight", "time set midnight", 0xFF4C6AA8));
        world.section("screen.game_manage.section.weather", 0xFF53A8CC)
                .add(Entry.button("screen.game_manage.btn.weather_clear", "weather clear", 0xFF53A8CC))
                .add(Entry.button("screen.game_manage.btn.weather_rain", "weather rain", 0xFF5D8AD4))
                .add(Entry.button("screen.game_manage.btn.weather_thunder", "weather thunder", 0xFFD0A658));
        categories.add(world);

        Category maps = new Category("screen.game_manage.category.maps", 0xFFB068C8);
        maps.section("screen.game_manage.section.switchmap", 0xFFB068C8)
                .add(Entry.button("screen.game_manage.btn.switchmap_info", "tmm:switchmap", 0xFFB068C8))
                .add(Entry.button("screen.game_manage.btn.switchmap_list", "tmm:switchmap list", 0xFFD45560))
                .add(Entry.button("screen.game_manage.btn.switchmap_random", "tmm:switchmap random", 0xFF53A8CC));
        maps.section("screen.game_manage.section.reset_map", 0xFF9C72C4)
                .add(Entry.button("screen.game_manage.btn.simple_reset_map", "tmm:game reset blocks simple", 0xFF9C72C4))
                .add(Entry.button("screen.game_manage.btn.full_reset_map", "tmm:game reset blocks copy", 0xFF5D8AD4));
        maps.section("screen.game_manage.section.map_scanner", 0xFFD08A58)
                .add(Entry.button("screen.game_manage.section.scan_reset", "tmm:game scan reset_points", 0xFF9C72C4))
                .add(Entry.button("screen.game_manage.section.scan_task", "tmm:game scan task_points", 0xFF5D8AD4));
        categories.add(maps);

        Category misc = new Category("screen.game_manage.category.misc", 0xFFAAB9DA);
        misc.section("screen.game_manage.section.infos", 0xFFAAB9DA)
                .add(Entry.button("screen.game_manage.btn.list_roles", "listRoles", 0xFFAAB9DA))
                .add(Entry.button("screen.game_manage.btn.list_game_roles", "listGameRoles", 0xFFAAB9DA))
                .add(Entry.button("screen.game_manage.btn.list_rooms", "room", 0xFF8EA0C8))
                .add(Entry.button("screen.game_manage.btn.show_game_time", "tmm:game time", 0xFF8EA0C8))
                .add(Entry.button("screen.game_manage.btn.list_tasks", "tmm:game tasks list", 0xFF8EA0C8));
        misc.section("screen.game_manage.section.misc", 0xFFD0A658)
                .add(Entry.button("screen.game_manage.btn.reload_config", "tmm:config reload", 0xFF5D8AD4))
                .add(Entry.button("screen.game_manage.btn.role_management", "manageRolesUI", 0xFFD0A658));
        categories.add(misc);
        return categories;
    }

    private static final int MAX_USABLE_WIDTH = 500;
    private static final int PANEL_PAD = 10;
    private static final int SCROLL_W = 5;
    private static final int SCROLL_GAP = 6;
    private static final int SCROLL_MIN_THUMB = 20;
    private static final int TAB_BAR_H = 18;
    private static final int TAB_GAP = 4;
    private static final int BUTTON_H = 22;
    private static final int LABEL_H = 17;
    private static final int SEPARATOR_H = 6;
    private static final int ENTRY_SPACING = 3;

    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private Rect panelRect;
    private Rect closeBtnRect;
    private int panelX, panelY, panelW, panelH;
    private int contentX, contentY, contentW, contentH;
    private int tabBarY;
    private int selectedCatIdx = 0;
    private final int[] tabX = new int[32];
    private final int[] tabW = new int[32];
    private final List<Entry> currentEntries = new ArrayList<>();
    private final float[] hoverAnims = new float[256];
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private boolean isDraggingScroll = false;
    private double dragStartY = 0;
    private int dragStartOffset = 0;

    public GameManagementScreen() {
        super(Component.translatable("screen.game_manage.title"));
    }

    public GameManagementScreen(Screen parent) {
        this();
        this.parent = parent;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
        refreshEntries();
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        int safeTop = compact ? 6 : 14;
        int safeBottom = Math.max(safeTop + 194, this.height - (compact ? 24 : 28));
        this.panelW = Math.min(Math.max(320, (int) (width * 0.78f)), Math.min(MAX_USABLE_WIDTH, width - 16));
        this.panelH = Math.min(compact ? 236 : 330, safeBottom - safeTop);
        this.panelX = (width - panelW) / 2;
        this.panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        this.tabBarY = panelY + SleeperModalChrome.HEADER_HEIGHT + 5;
        this.contentX = panelX + PANEL_PAD + 4;
        this.contentY = tabBarY + TAB_BAR_H + 6;
        this.contentW = panelW - (PANEL_PAD + 4) * 2 - SCROLL_W - SCROLL_GAP;
        this.contentH = Math.max(80, panelY + panelH - 18 - contentY);
    }

    private void refreshEntries() {
        currentEntries.clear();
        if (selectedCatIdx >= 0 && selectedCatIdx < CATEGORIES.size()) {
            currentEntries.addAll(CATEGORIES.get(selectedCatIdx).entries);
        }
        Arrays.fill(hoverAnims, 0f);
        maxScroll = Math.max(0, totalEntriesHeight() - contentH);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
    }

    private int getEntryH(Entry e) {
        return switch (e.type) {
            case BUTTON -> BUTTON_H;
            case LABEL -> LABEL_H;
            case SEPARATOR -> SEPARATOR_H;
        };
    }

    private int totalEntriesHeight() {
        int h = 0;
        for (int i = 0; i < currentEntries.size(); i++) {
            h += getEntryH(currentEntries.get(i));
            if (i < currentEntries.size() - 1) {
                h += ENTRY_SPACING;
            }
        }
        return h;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (panelRect == null) {
            computeLayout();
        }
        long nowMs = Util.getMillis();
        modalTransition.update(nowMs, SleeperModalChrome.isLowMotion());
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, panelRect, closeBtnRect, this.title, false, mouseX, mouseY
            );

            renderTabBar(g, mouseX, mouseY);

            // Recessed velvet command list tray
            int trayX = panelX + PANEL_PAD;
            int trayY = contentY - 3;
            int trayW = panelW - PANEL_PAD * 2;
            int trayH = contentH + 6;
            VectorBatch tray = VectorBatch.begin(g);
            tray.fillChamferGradientOctagon(trayX, trayY, trayW, trayH, 3.0f, 0xD8050912, 0xE6081020);
            tray.strokeChamferOctagonRing(trayX, trayY, trayW, trayH, 3.0f, 1.0f,
                    0x778A6A35, 0x558A6A35, SleeperModalChrome.BRASS_DARK);
            tray.end();

            renderEntryList(g, mouseX, mouseY);
            renderVScrollbar(g, panelX + panelW - PANEL_PAD - 3 - SCROLL_W, contentY, contentH,
                    scrollOffset, maxScroll, Math.max(1, totalEntriesHeight()), mouseX, mouseY, isDraggingScroll);

            String hint = SleeperModalChrome.truncatePlain(
                    font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.game_manage.hint")),
                    panelW - 24
            );
            NocturnalUiMotion.drawSafeString(
                    g, font, hint,
                    panelX + (panelW - font.width(hint)) / 2,
                    panelY + panelH - 12,
                    SleeperModalChrome.TEXT_MUTED, false
            );

            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void renderTabBar(GuiGraphics g, int mouseX, int mouseY) {
        int n = CATEGORIES.size();
        int availW = panelW - PANEL_PAD * 2;
        int[] naturalW = new int[n];
        int totalNatural = TAB_GAP * (n - 1);
        for (int i = 0; i < n; i++) {
            String lbl = TrainHudChrome.cleanPlainText(Component.translatable(CATEGORIES.get(i).labelKey));
            naturalW[i] = Math.max(48, font.width(lbl) + 16);
            totalNatural += naturalW[i];
        }
        float scale = totalNatural > availW ? (float) availW / totalNatural : 1.0f;
        int curX = panelX + PANEL_PAD;
        for (int i = 0; i < n; i++) {
            int tw = (i == n - 1)
                    ? Math.max(36, (panelX + panelW - PANEL_PAD) - curX)
                    : Math.max(36, Math.round(naturalW[i] * scale));
            tabX[i] = curX;
            tabW[i] = tw;
            boolean active = (i == selectedCatIdx);
            boolean hovered = !active && isInRect(mouseX, mouseY, curX, tabBarY, tw, TAB_BAR_H);
            int accent = ModernButton.calibrateSemanticAccent(CATEGORIES.get(i).color);

            int topCol = active ? 0xF022345B : (hovered ? 0xE61A2848 : 0xD80F182C);
            int botCol = active ? 0xF413203B : (hovered ? 0xEC101930 : 0xE0090E1C);
            int borderHi = active ? SleeperModalChrome.BRASS_HI : (hovered ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM);
            int borderLo = active ? accent : SleeperModalChrome.BRASS_DARK;

            VectorBatch tab = VectorBatch.begin(g);
            tab.fillChamferGradientOctagon(curX, tabBarY, tw, TAB_BAR_H, 2.5f, topCol, botCol);
            tab.strokeChamferOctagonRing(curX, tabBarY, tw, TAB_BAR_H, 2.5f, 0.9f, borderHi, borderHi, borderLo);
            if (active) {
                tab.rect(curX + 3, tabBarY + TAB_BAR_H - 2, curX + tw - 3, tabBarY + TAB_BAR_H - 1, accent);
            }
            tab.end();

            String lbl = TrainHudChrome.cleanPlainText(Component.translatable(CATEGORIES.get(i).labelKey));
            String truncated = SleeperModalChrome.truncatePlain(font, lbl, tw - 8);
            int textCol = active ? SleeperModalChrome.BRASS_HI
                    : (hovered ? SleeperModalChrome.TEXT_CHAMPAGNE : SleeperModalChrome.TEXT_SECONDARY);
            NocturnalUiMotion.drawSafeString(
                    g, font, truncated,
                    curX + (tw - font.width(truncated)) / 2,
                    tabBarY + (TAB_BAR_H - font.lineHeight) / 2 + 1,
                    textCol, active
            );
            curX += tw + TAB_GAP;
        }
    }

    private void renderEntryList(GuiGraphics g, int mouseX, int mouseY) {
        Component pendingTooltip = null;
        int tipX = mouseX;
        int tipY = mouseY;

        SleeperModalChrome.enableModalScissor(g, contentX - 2, contentY, contentX + contentW + 2, contentY + contentH);
        try {
            int curY = contentY - scrollOffset;
            for (int i = 0; i < currentEntries.size(); i++) {
                Entry entry = currentEntries.get(i);
                int eh = getEntryH(entry);
                if (curY + eh >= contentY && curY <= contentY + contentH) {
                    Component tip = renderEntry(g, entry, i, contentX, curY, contentW, eh, mouseX, mouseY);
                    if (tip != null) {
                        pendingTooltip = tip;
                    }
                }
                curY += eh + ENTRY_SPACING;
            }
            if (scrollOffset > 0) {
                g.fillGradient(contentX, contentY, contentX + contentW, contentY + 6, 0xCC050912, 0x00050912);
            }
            if (scrollOffset < maxScroll) {
                g.fillGradient(contentX, contentY + contentH - 6, contentX + contentW, contentY + contentH, 0x00081020, 0xCC081020);
            }
        } finally {
            g.disableScissor();
        }

        if (pendingTooltip != null) {
            g.renderTooltip(font, pendingTooltip, tipX, tipY);
        }
    }

    private Component renderEntry(GuiGraphics g, Entry entry, int idx, int x, int y, int w, int h, int mouseX, int mouseY) {
        switch (entry.type) {
            case LABEL -> {
                int col = ModernButton.calibrateSemanticAccent(entry.color);
                TrainHudChrome.drawMicroDiamond(g, x + 4, y + h / 2, col);
                String str = SleeperModalChrome.truncatePlain(font, TrainHudChrome.cleanPlainText(entry.text), w - 16);
                NocturnalUiMotion.drawSafeString(g, font, str, x + 11, y + (h - font.lineHeight) / 2 + 1,
                        SleeperModalChrome.BRASS_HI, true);
                return null;
            }
            case SEPARATOR -> {
                int midY = y + h / 2;
                g.fill(x + 4, midY, x + w - 4, midY + 1, 0x668A6A35);
                return null;
            }
            case BUTTON -> {
                boolean hovered = isInRect(mouseX, mouseY, x, y, w, h)
                        && mouseY >= contentY && mouseY < contentY + contentH;
                float anim = hoverAnims[idx % hoverAnims.length];
                anim = SleeperModalChrome.isLowMotion()
                        ? (hovered ? 1.0f : 0.0f)
                        : Mth.lerp(0.24f, anim, hovered ? 1.0f : 0.0f);
                hoverAnims[idx % hoverAnims.length] = anim;

                int accent = ModernButton.calibrateSemanticAccent(entry.color);
                int topBg = hovered ? 0xEE1F3056 : 0xE2121D34;
                int botBg = hovered ? 0xF2121D38 : 0xEA0A1120;
                int borderHi = hovered ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS_DIM;
                int borderLo = hovered ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DARK;

                VectorBatch btn = VectorBatch.begin(g);
                btn.fillChamferGradientOctagon(x, y, w, h, 2.5f, topBg, botBg);
                btn.strokeChamferOctagonRing(x, y, w, h, 2.5f, 0.9f, borderHi, borderHi, borderLo);
                btn.rect(x + 2, y + 2, x + 5, y + h - 2, accent);
                btn.end();

                String labelStr = SleeperModalChrome.truncatePlain(font, TrainHudChrome.cleanPlainText(entry.text), w - 26);
                int textCol = hovered ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE;
                NocturnalUiMotion.drawSafeString(
                        g, font, labelStr,
                        x + (w - font.width(labelStr)) / 2,
                        y + (h - font.lineHeight) / 2 + 1,
                        textCol, hovered
                );

                if (anim > 0.08f) {
                    NocturnalUiMotion.drawSafeString(
                            g, font, "▸",
                            x + w - 12,
                            y + (h - font.lineHeight) / 2 + 1,
                            SleeperModalChrome.BRASS_HI, false
                    );
                }

                if (hovered) {
                    return Component.translatable("screen.game_manage.click_to_send",
                                    Component.literal("/" + entry.command).withStyle(ChatFormatting.WHITE))
                            .withStyle(ChatFormatting.GOLD);
                }
                return null;
            }
        }
        return null;
    }

    private void renderVScrollbar(GuiGraphics g, int x, int y, int h, int scrollOff, int maxScr, int totalContentH,
                                  int mouseX, int mouseY, boolean dragging) {
        g.fill(x, y, x + SCROLL_W, y + h, 0x338A6A35);
        if (maxScr <= 0) {
            return;
        }
        float ratio = Math.min(1f, (float) h / Math.max(1, totalContentH));
        int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (h * ratio));
        int thumbY = y + (int) ((h - thumbH) * ((float) scrollOff / maxScr));
        boolean hl = dragging || isInRect(mouseX, mouseY, x - 1, thumbY, SCROLL_W + 2, thumbH);
        g.fill(x, thumbY, x + SCROLL_W, thumbY + thumbH,
                hl ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && closeBtnRect != null && closeBtnRect.contains(mx, my)) {
            onClose();
            return true;
        }
        if (button == 0) {
            for (int i = 0; i < CATEGORIES.size(); i++) {
                if (tabW[i] > 0 && isInRect((int) mx, (int) my, tabX[i], tabBarY, tabW[i], TAB_BAR_H)) {
                    if (selectedCatIdx != i) {
                        selectedCatIdx = i;
                        scrollOffset = 0;
                        refreshEntries();
                        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    }
                    return true;
                }
            }
            int sbX = panelX + panelW - PANEL_PAD - 3 - SCROLL_W;
            if (isInRect((int) mx, (int) my, sbX - 2, contentY, SCROLL_W + 4, contentH) && maxScroll > 0) {
                isDraggingScroll = true;
                dragStartY = my;
                dragStartOffset = scrollOffset;
                return true;
            }
            if (isInRect((int) mx, (int) my, contentX, contentY, contentW, contentH)) {
                int curY = contentY - scrollOffset;
                for (Entry entry : currentEntries) {
                    int eh = getEntryH(entry);
                    if (entry.type == EntryType.BUTTON && isInRect((int) mx, (int) my, contentX, curY, contentW, eh)) {
                        executeCommand(entry.command);
                        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                        return true;
                    }
                    curY += eh + ENTRY_SPACING;
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (isDraggingScroll && maxScroll > 0) {
            int total = Math.max(1, totalEntriesHeight());
            int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (contentH * Math.min(1f, (float) contentH / total)));
            double trackH = contentH - thumbH;
            if (trackH > 0) {
                scrollOffset = Mth.clamp((int) (dragStartOffset + (my - dragStartY) / trackH * maxScroll), 0, maxScroll);
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        isDraggingScroll = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (isInRect((int) mx, (int) my, panelX, panelY, panelW, panelH)) {
            scrollOffset = Mth.clamp((int) (scrollOffset - scrollY * (BUTTON_H + ENTRY_SPACING)), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 263 || keyCode == 262) {
            int newIdx = Mth.clamp(selectedCatIdx + (keyCode == 263 ? -1 : 1), 0, CATEGORIES.size() - 1);
            if (newIdx != selectedCatIdx) {
                selectedCatIdx = newIdx;
                scrollOffset = 0;
                refreshEntries();
                this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void executeCommand(String command) {
        if (command == null || command.isBlank()) {
            return;
        }
        var text = Component.translatable("tip.game_manage.send_command",
                        Component.literal("/" + command).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GREEN)
                .withStyle(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/" + command))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("tip.game_manage.click_to_suggest"))));
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(text, false);
            minecraft.player.connection.sendCommand(command);
        }
    }

    private static boolean isInRect(int px, int py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }
}
