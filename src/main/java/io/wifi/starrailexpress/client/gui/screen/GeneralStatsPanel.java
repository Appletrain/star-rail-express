// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.stats.PlayerStats;
import net.exmo.sre.record.client.VoyageLedgerArt;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 「乘员航行生涯统计台账 · 总览履历面板 (Voyage Career Overview Ledger Panel)」
 *
 * <p>对齐 {@link VoyageLedgerArt} 午夜摩洛哥深蓝与古铜火漆视觉体系：
 * 上半区陈列四枚吉洛施内凹核心 KPI 铭牌（总航行场次、累计凯旋、总胜率刻度槽、航行时长/综合 K/D），
 * 下半区以 2x2 对称矩阵呈现 HSL 保色相四大阵营生涯胜率台账（平民、义警、杀手、中立），
 * 彻底根除旧版 {@code 总胜率: %s} 占位符未格式化漏出缺陷。</p>
 */
public class GeneralStatsPanel extends AbstractWidget {

    public static final int VELVET_FEATHER_HEIGHT_PX = 6;
    public static final int VELVET_FEATHER_CLEAR = 0x00070C16;
    public static final int VELVET_FEATHER_EDGE = 0xE8070C16;

    public record StatMetricEntry(String labelKey, String labelText, String valueText, int accentColor) {
    }

    public record FactionCareerSummary(
            String titleKey,
            int waxAccentColor,
            int factionKind,
            int games,
            int wins,
            int kills,
            int deaths,
            double winRatePercent
    ) {
    }

    private PlayerStats stats;
    private final boolean compact;
    private final ScrollController scrollController = new ScrollController();
    private int cachedMaxScroll = 0;
    private int cachedContentHeight = 0;

    public GeneralStatsPanel(int x, int y, int width, int height, PlayerStats stats, int screenWidth, int screenHeight) {
        super(x, y, width, height, Component.empty());
        this.stats = stats != null ? stats : new PlayerStats(java.util.UUID.nameUUIDFromBytes(new byte[]{0}));
        this.compact = screenHeight <= 295 || height <= 170;
    }

    public void setStats(PlayerStats updated) {
        if (updated != null) {
            this.stats = updated;
        }
    }

    public void init() {
        recomputeScrollBounds();
    }

    public void setBounds(Rect bounds) {
        this.setX(bounds.x());
        this.setY(bounds.y());
        this.setWidth(bounds.w());
        this.setHeight(bounds.h());
        recomputeScrollBounds();
    }

    private void recomputeScrollBounds() {
        int pad = compact ? 5 : 7;
        int kpiH = compact ? 34 : 42;
        int ribbonH = compact ? 15 : 17;
        int facCardH = compact ? 44 : 58;
        int gap = compact ? 4 : 6;
        this.cachedContentHeight = kpiH + gap + ribbonH + gap + facCardH * 2 + gap;
        int viewportH = Math.max(40, getHeight() - pad * 2);
        this.cachedMaxScroll = Math.max(0, this.cachedContentHeight - viewportH);
        this.scrollController.clampToMax(this.cachedMaxScroll);
    }

    /**
     * Strips any accidental unformatted {@code %s}/{@code %d} placeholders and trailing colons
     * so resource-pack overrides can never print raw {@code "%s"} on screen.
     */
    public static String sanitizeStatLabel(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String cleaned = raw.replace("%1$s", "")
                .replace("%2$s", "")
                .replace("%s", "")
                .replace("%d", "")
                .trim();
        while (cleaned.endsWith(":") || cleaned.endsWith("：")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        return cleaned;
    }

    public static String resolveCleanLabel(String key, String fallback) {
        try {
            Language lang = Language.getInstance();
            if (lang != null && lang.has(key)) {
                String val = sanitizeStatLabel(lang.getOrDefault(key));
                if (!val.isEmpty()) {
                    return val;
                }
            }
        } catch (Throwable ignored) {
        }
        return sanitizeStatLabel(fallback);
    }

    public static double computeWinRatePercent(int wins, int games) {
        if (games <= 0 || wins <= 0) {
            return 0.0;
        }
        return Mth.clamp((wins * 100.0) / games, 0.0, 100.0);
    }

    public static String formatPercentOneDecimal(double pct) {
        if (!Double.isFinite(pct) || pct <= 0.0) {
            return "0.0%";
        }
        return String.format(Locale.ROOT, "%.1f%%", Mth.clamp(pct, 0.0, 100.0));
    }

    public static String formatPlayTimeCompact(long ticks) {
        long sec = Math.max(0L, ticks) / 20L;
        long min = sec / 60L;
        long hour = min / 60L;
        long day = hour / 24L;
        if (day > 0L) {
            return day + "d " + (hour % 24L) + "h";
        }
        if (hour > 0L) {
            return hour + "h " + String.format(Locale.ROOT, "%02dm", min % 60L);
        }
        if (min > 0L) {
            return min + "m " + String.format(Locale.ROOT, "%02ds", sec % 60L);
        }
        return sec + "s";
    }

    public static List<StatMetricEntry> buildKpiEntries(PlayerStats s) {
        double winRate = computeWinRatePercent(s.getTotalWins(), s.getTotalGamesPlayed());
        double kd = s.getTotalDeaths() <= 0
                ? s.getTotalKills()
                : ((double) s.getTotalKills() / s.getTotalDeaths());
        List<StatMetricEntry> list = new ArrayList<>(8);
        list.add(new StatMetricEntry(
                "screen.sre.player_stats.kpi.voyages",
                resolveCleanLabel("screen.sre.player_stats.kpi.voyages", "总航行场次"),
                String.valueOf(s.getTotalGamesPlayed()),
                VoyageLedgerArt.BRASS_HI
        ));
        list.add(new StatMetricEntry(
                "screen.sre.player_stats.kpi.victories",
                resolveCleanLabel("screen.sre.player_stats.kpi.victories", "累计凯旋"),
                String.valueOf(s.getTotalWins()),
                VoyageLedgerArt.INK_INNOCENT
        ));
        list.add(new StatMetricEntry(
                "screen.sre.player_stats.kpi.win_rate",
                resolveCleanLabel("screen.sre.player_stats.kpi.win_rate", "总胜率"),
                formatPercentOneDecimal(winRate),
                winRate >= 50.0 ? VoyageLedgerArt.INK_INNOCENT : VoyageLedgerArt.BRASS_HI
        ));
        list.add(new StatMetricEntry(
                "screen.sre.player_stats.kpi.duration",
                resolveCleanLabel("screen.sre.player_stats.kpi.duration", "航行总时长"),
                formatPlayTimeCompact(s.getTotalPlayTime()),
                VoyageLedgerArt.INK_VIGILANTE
        ));
        list.add(new StatMetricEntry(
                "screen.sre.player_stats.kpi.eliminations",
                resolveCleanLabel("screen.sre.player_stats.kpi.eliminations", "累计淘汰"),
                String.valueOf(s.getTotalKills()),
                VoyageLedgerArt.INK_KILLER
        ));
        list.add(new StatMetricEntry(
                "screen.sre.player_stats.kpi.casualties",
                resolveCleanLabel("screen.sre.player_stats.kpi.casualties", "累计阵亡"),
                String.valueOf(s.getTotalDeaths()),
                VoyageLedgerArt.TEXT_SILVER_BLUE
        ));
        list.add(new StatMetricEntry(
                "screen.sre.player_stats.kpi.kd_ratio",
                resolveCleanLabel("screen.sre.player_stats.kpi.kd_ratio", "综合 K/D"),
                String.format(Locale.ROOT, "%.2f", kd),
                VoyageLedgerArt.BRASS
        ));
        list.add(new StatMetricEntry(
                "screen.sre.player_stats.kpi.lovers_wins",
                resolveCleanLabel("screen.sre.player_stats.kpi.lovers_wins", "羁绊同胜"),
                String.valueOf(s.getTotalLoversWins()),
                VoyageLedgerArt.INK_KILLER_NEUTRAL
        ));
        return list;
    }

    public static List<FactionCareerSummary> buildFactionSummaries(PlayerStats s) {
        return List.of(
                new FactionCareerSummary(
                        "screen.sre.player_stats.faction.civilian",
                        VoyageLedgerArt.brightenFactionInk(VoyageLedgerArt.INK_INNOCENT),
                        1,
                        s.getTotalCivilianGames(),
                        s.getTotalCivilianWins(),
                        s.getTotalCivilianKills(),
                        s.getTotalCivilianDeaths(),
                        computeWinRatePercent(s.getTotalCivilianWins(), s.getTotalCivilianGames())
                ),
                new FactionCareerSummary(
                        "screen.sre.player_stats.faction.vigilante",
                        VoyageLedgerArt.brightenFactionInk(VoyageLedgerArt.INK_VIGILANTE),
                        5,
                        s.getTotalSheriffGames(),
                        s.getTotalSheriffWins(),
                        s.getTotalSheriffKills(),
                        s.getTotalSheriffDeaths(),
                        computeWinRatePercent(s.getTotalSheriffWins(), s.getTotalSheriffGames())
                ),
                new FactionCareerSummary(
                        "screen.sre.player_stats.faction.killer",
                        VoyageLedgerArt.brightenFactionInk(VoyageLedgerArt.INK_KILLER),
                        4,
                        s.getTotalKillerGames(),
                        s.getTotalKillerWins(),
                        s.getTotalKillerKills(),
                        s.getTotalKillerDeaths(),
                        computeWinRatePercent(s.getTotalKillerWins(), s.getTotalKillerGames())
                ),
                new FactionCareerSummary(
                        "screen.sre.player_stats.faction.neutral",
                        VoyageLedgerArt.brightenFactionInk(VoyageLedgerArt.INK_NEUTRAL),
                        2,
                        s.getTotalNeutralGames(),
                        s.getTotalNeutralWins(),
                        s.getTotalNeutralKills(),
                        s.getTotalNeutralDeaths(),
                        computeWinRatePercent(s.getTotalNeutralWins(), s.getTotalNeutralGames())
                )
        );
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        if (!isVisible()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        long nowMs = Util.getMillis();
        recomputeScrollBounds();
        scrollController.update(nowMs, cachedMaxScroll, SleeperModalChrome.isLowMotion(), 0.0f);
        float scrollY = scrollController.offset();

        Rect tray = new Rect(getX(), getY(), getWidth(), getHeight());
        SleeperModalChrome.drawRecessedTray(g, tray);

        int pad = compact ? 5 : 7;
        int rightInset = cachedMaxScroll > 0 ? 11 : pad;
        Rect vp = new Rect(
                tray.x() + pad,
                tray.y() + pad,
                Math.max(160, tray.w() - pad - rightInset),
                Math.max(40, tray.h() - pad * 2)
        );
        Rect sb = new Rect(tray.right() - 6, vp.y() + 1, 3, Math.max(16, vp.h() - 2));

        List<StatMetricEntry> kpis = buildKpiEntries(this.stats);
        List<FactionCareerSummary> factions = buildFactionSummaries(this.stats);
        double overallWinRate = computeWinRatePercent(stats.getTotalWins(), stats.getTotalGamesPlayed());

        int gap = compact ? 4 : 6;
        int kpiH = compact ? 34 : 42;
        int ribbonH = compact ? 15 : 17;
        int availRemainH = vp.h() - kpiH - ribbonH - gap * 2;
        int facCardH = cachedMaxScroll == 0
                ? Math.max(compact ? 44 : 56, (availRemainH - gap) / 2)
                : (compact ? 44 : 58);

        SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            int curY = Math.round(vp.y() - scrollY);

            // 1) Top Row: 4 Recessed Guilloche KPI Plaques
            int kpiGap = compact ? 4 : 6;
            int eachKpiW = (vp.w() - kpiGap * 3) / 4;
            for (int i = 0; i < 4; i++) {
                int kx = vp.x() + i * (eachKpiW + kpiGap);
                int kw = (i == 3) ? (vp.right() - kx) : eachKpiW;
                StatMetricEntry entry = kpis.get(i);
                drawKpiPlaque(g, font, new Rect(kx, curY, kw, kpiH), entry, i == 2 ? (overallWinRate / 100.0) : -1.0);
            }
            curY += kpiH + gap;

            // 2) Middle Secondary Telemetry Ribbon (Eliminations, Casualties, K/D, Lovers Wins)
            drawSecondaryTelemetryRibbon(g, font, new Rect(vp.x(), curY, vp.w(), ribbonH), kpis.subList(4, 8));
            curY += ribbonH + gap;

            // 3) Lower Half: 2x2 HSL-Lifted 4-Faction Career Win-Rate Ledger
            int colW = (vp.w() - gap) / 2;
            for (int idx = 0; idx < factions.size(); idx++) {
                int col = idx % 2;
                int row = idx / 2;
                int fx = col == 0 ? vp.x() : (vp.x() + colW + gap);
                int fw = col == 0 ? colW : (vp.right() - fx);
                int fy = curY + row * (facCardH + gap);
                drawFactionCareerPlaque(g, font, new Rect(fx, fy, fw, facCardH), factions.get(idx));
            }
        } finally {
            g.disableScissor();
        }

        if (cachedMaxScroll > 0) {
            drawVelvetEdgeFeather(g, vp, scrollY, cachedMaxScroll);
            SleeperModalChrome.drawVerticalScrollChrome(
                    g, vp, sb, scrollY, cachedMaxScroll, cachedContentHeight, mx, my
            );
        }
    }

    private void drawKpiPlaque(
            GuiGraphics g, Font font, Rect box, StatMetricEntry entry, double winRateProgress01
    ) {
        int accent = entry.accentColor();
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(box.x(), box.y(), box.w(), box.h(), 2.6f, 0xE6111B31, 0xF0090F1E);
        geo.rect(box.x() + 3.0f, box.y() + 1.0f, box.right() - 3.0f, box.y() + 2.0f,
                TrainHudChrome.withFixedAlpha(accent, 0x90));
        geo.strokeChamferOctagonRing(box.x(), box.y(), box.w(), box.h(), 2.6f, 0.85f,
                TrainHudChrome.withFixedAlpha(accent, 0xB8),
                0x668A6A35,
                0x4847371F);

        if (winRateProgress01 >= 0.0) {
            float barX = box.x() + 6.0f;
            float barW = Math.max(20.0f, box.w() - 12.0f);
            float barY = box.bottom() - (compact ? 6.0f : 7.5f);
            float barH = 3.2f;
            geo.rect(barX, barY, barX + barW, barY + barH, 0xAA04070E);
            float fillW = barW * (float) Mth.clamp(winRateProgress01, 0.0, 1.0);
            if (fillW > 0.4f) {
                geo.rectH(barX, barY, barX + fillW, barY + barH, VoyageLedgerArt.BRASS, accent);
            }
        }
        geo.end();

        String label = SleeperModalChrome.truncatePlain(font, entry.labelText(), box.w() - 10);
        NocturnalUiMotion.drawSafeString(
                g, font, label,
                box.x() + 6, box.y() + (compact ? 4 : 6),
                VoyageLedgerArt.TEXT_SILVER_BLUE, false
        );

        int valY = box.y() + (winRateProgress01 >= 0.0 ? (compact ? 15 : 18) : (compact ? 18 : 22));
        int monoW = NocturnalUiMotion.monospaceWidth(font, entry.valueText());
        if (monoW <= box.w() - 10) {
            NocturnalUiMotion.drawMonospaceString(g, font, entry.valueText(), box.x() + 6, valY, accent, true);
        } else {
            String clipped = SleeperModalChrome.truncatePlain(font, entry.valueText(), box.w() - 10);
            NocturnalUiMotion.drawSafeString(g, font, clipped, box.x() + 6, valY, accent, true);
        }
    }

    private void drawSecondaryTelemetryRibbon(
            GuiGraphics g, Font font, Rect bar, List<StatMetricEntry> items
    ) {
        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(bar.x(), bar.y(), bar.w(), bar.h(), 2.2f, 0xC80B1222, 0xD8070C17);
        geo.strokeChamferOctagonRing(bar.x(), bar.y(), bar.w(), bar.h(), 2.2f, 0.75f,
                0x4E8A6A35, 0x3E8A6A35, 0x3447371F);
        int n = items.size();
        for (int i = 1; i < n; i++) {
            float sx = bar.x() + (bar.w() * i) / (float) n;
            geo.rect(sx - 0.35f, bar.y() + 3.0f, sx + 0.35f, bar.bottom() - 3.0f, 0x448A6A35);
        }
        geo.end();

        int segW = bar.w() / Math.max(1, items.size());
        int textY = bar.y() + (bar.h() - 8) / 2;
        for (int i = 0; i < items.size(); i++) {
            StatMetricEntry item = items.get(i);
            int sx = bar.x() + i * segW;
            int sw = (i == items.size() - 1) ? (bar.right() - sx) : segW;
            String lbl = SleeperModalChrome.truncatePlain(font, item.labelText(), Math.max(24, sw - 34));
            NocturnalUiMotion.drawSafeString(g, font, lbl, sx + 6, textY, VoyageLedgerArt.TEXT_MUTED_BLUE, false);
            int vw = NocturnalUiMotion.monospaceWidth(font, item.valueText());
            NocturnalUiMotion.drawMonospaceString(
                    g, font, item.valueText(),
                    sx + sw - 6 - vw, textY, item.accentColor(), false
            );
        }
    }

    private void drawFactionCareerPlaque(GuiGraphics g, Font font, Rect box, FactionCareerSummary f) {
        int accent = f.waxAccentColor();
        int spineDark = TrainHudChrome.lerpColor(accent, 0xFF000000, 0.30f);

        float barX = box.x() + 10.0f;
        float barW = Math.max(36.0f, box.w() - 18.0f);
        float barY = box.y() + (compact ? 18.0f : 23.0f);
        float barH = compact ? 4.5f : 5.5f;
        float ratio = (float) Mth.clamp(f.winRatePercent() / 100.0, 0.0, 1.0);

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(box.x(), box.y(), box.w(), box.h(), 2.8f, 0xEC131F39, 0xF40B1325);
        geo.leftSpine(box.x() + 0.85f, box.y() + 0.85f, 3.4f, box.h() - 1.7f,
                NocturnalUiMotion.innerChamfer(2.8f, 0.85f), accent, spineDark);
        geo.strokeChamferOctagonRing(box.x(), box.y(), box.w(), box.h(), 2.8f, 0.85f,
                TrainHudChrome.withFixedAlpha(accent, 0xAA),
                0x668A6A35,
                0x4847371F);

        // Sealing-wax faction crest
        float cx = box.x() + 12.0f;
        float cy = box.y() + (compact ? 9.5f : 11.5f);
        geo.disc(cx, cy, 4.0f, 10, 0xAA060A14);
        geo.ring(cx, cy, 3.1f, 4.0f, 10, accent);
        geo.diamond(cx, cy, 1.8f, 1.8f, VoyageLedgerArt.BRASS_HI);

        // Graduated brass-trimmed win-rate bar
        geo.rect(barX, barY, barX + barW, barY + barH, 0xB804070E);
        geo.rect(barX, barY - 0.5f, barX + barW, barY, 0x448A6A35);
        geo.rect(barX, barY + barH, barX + barW, barY + barH + 0.5f, 0x448A6A35);
        if (ratio > 0.004f) {
            int barStart = TrainHudChrome.lerpColor(accent, VoyageLedgerArt.BRASS_HI, 0.22f);
            geo.rectH(barX, barY + 0.35f, barX + barW * ratio, barY + barH - 0.35f, barStart, accent);
        }
        for (int t = 1; t <= 3; t++) {
            float tx = barX + barW * (t * 0.25f);
            geo.rect(tx - 0.35f, barY, tx + 0.35f, barY + barH, 0x66050811);
        }
        geo.end();

        String title = resolveCleanLabel(f.titleKey(), "阵营统计");
        String rateStr = formatPercentOneDecimal(f.winRatePercent());
        int rateW = NocturnalUiMotion.monospaceWidth(font, rateStr);
        int topTextY = box.y() + (compact ? 5 : 7);

        String fitTitle = SleeperModalChrome.truncatePlain(font, title, Math.max(40, box.w() - 32 - rateW));
        NocturnalUiMotion.drawSafeString(g, font, fitTitle, box.x() + 20, topTextY, VoyageLedgerArt.TEXT_CHAMPAGNE, true);
        NocturnalUiMotion.drawMonospaceString(g, font, rateStr, box.right() - 8 - rateW, topTextY, accent, true);

        // Bottom tabular row: Wins / Games on left, Eliminations / Casualties on right
        int botY = box.bottom() - (compact ? 12 : 15);
        String wlLabel = resolveCleanLabel("screen.sre.player_stats.wins_over_games", "凯旋/场次");
        String wlNums = f.wins() + "/" + f.games();
        NocturnalUiMotion.drawSafeString(g, font, wlLabel, box.x() + 10, botY, VoyageLedgerArt.TEXT_MUTED_BLUE, false);
        NocturnalUiMotion.drawMonospaceString(
                g, font, wlNums,
                box.x() + 14 + font.width(wlLabel), botY, VoyageLedgerArt.TEXT_IVORY, false
        );

        String kdNums = "K " + f.kills() + " · D " + f.deaths();
        int kdW = NocturnalUiMotion.monospaceWidth(font, kdNums);
        if (box.x() + 22 + font.width(wlLabel) + NocturnalUiMotion.monospaceWidth(font, wlNums) + kdW <= box.right() - 8) {
            NocturnalUiMotion.drawMonospaceString(
                    g, font, kdNums,
                    box.right() - 8 - kdW, botY, VoyageLedgerArt.TEXT_SILVER_BLUE, false
            );
        }
    }

    private static void drawVelvetEdgeFeather(GuiGraphics g, Rect vp, float scrollOffset, int maxScroll) {
        boolean fadeTop = scrollOffset > 0.5f;
        boolean fadeBot = scrollOffset < maxScroll - 0.05f;
        if (!fadeTop && !fadeBot) {
            return;
        }
        VectorBatch feather = VectorBatch.begin(g, 18.0f);
        if (fadeTop) {
            feather.rectV(vp.x() - 1.0f, vp.y(), vp.right() + 1.0f, vp.y() + VELVET_FEATHER_HEIGHT_PX,
                    VELVET_FEATHER_EDGE, VELVET_FEATHER_CLEAR);
        }
        if (fadeBot) {
            feather.rectV(vp.x() - 1.0f, vp.bottom() - VELVET_FEATHER_HEIGHT_PX, vp.right() + 1.0f, vp.bottom(),
                    VELVET_FEATHER_CLEAR, VELVET_FEATHER_EDGE);
        }
        feather.end();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!isVisible() || button != 0 || !isMouseOver(mx, my)) {
            return false;
        }
        int pad = compact ? 5 : 7;
        Rect sb = new Rect(getX() + getWidth() - 6, getY() + pad + 1, 3, Math.max(16, getHeight() - pad * 2 - 2));
        return scrollController.mouseClickedTrack(mx, my, sb, false, getHeight() - pad * 2, cachedContentHeight);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!isVisible() || button != 0) {
            return false;
        }
        int pad = compact ? 5 : 7;
        Rect sb = new Rect(getX() + getWidth() - 6, getY() + pad + 1, 3, Math.max(16, getHeight() - pad * 2 - 2));
        return scrollController.mouseDraggedTrack(mx, my, sb, false, getHeight() - pad * 2, cachedContentHeight);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        scrollController.mouseReleased();
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horiz, double vert) {
        if (!isVisible() || !isMouseOver(mx, my) || cachedMaxScroll <= 0) {
            return false;
        }
        return scrollController.scrollBy(vert, 24.0f, cachedMaxScroll, Util.getMillis());
    }

    public boolean isVisible() {
        return this.visible;
    }

    public void setVisible(boolean visible) {
        super.visible = visible;
    }

    @Override
    public boolean isMouseOver(double mx, double my) {
        return isVisible()
                && mx >= getX() && mx <= getX() + getWidth()
                && my >= getY() && my <= getY() + getHeight();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
    }
}
