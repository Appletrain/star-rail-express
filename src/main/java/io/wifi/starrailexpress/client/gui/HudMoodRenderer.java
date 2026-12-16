// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Module 2 (Round 07): Top-Left "Antique Brass Sanity Gauge & Telegraph Task Slip Rail".
 *
 * <p>Architectural guarantees:
 * <ul>
 *   <li>Preserves all public static fields ({@code moodOffset}, {@code moodTextWidth}, {@code moodRender},
 *       {@code moodAlpha}, {@code random}, {@code renderers}), {@link TaskRenderer}, and {@code renderKiller}
 *       signatures for 100% Mixin compatibility ({@code GlitchRobotMoodMixin}, {@code JesterMoodRenderer},
 *       {@code DroneMoodHudSuppressMixin}, {@code FixTaskRendererMixin}).</li>
 *   <li>Remains 100% visible when {@code renderers.isEmpty()} (cures the 0-task vanishing sanity bug).</li>
 *   <li>Zero {@code BlitTexAtlasAction} calls — all emblems, chevrons, and graduated columns use matrix-safe
 *       {@code fill}, {@code fillGradient}, and {@link TrainHudChrome#drawSafeString}.</li>
 * </ul>
 */
public class HudMoodRenderer {
    public static final ResourceLocation ARROW_UP = ResourceLocation.fromNamespaceAndPath("wathe", "hud/arrow_up");
    public static final ResourceLocation ARROW_DOWN = ResourceLocation.fromNamespaceAndPath("wathe", "hud/arrow_down");
    public static final ResourceLocation MOOD_HAPPY = ResourceLocation.fromNamespaceAndPath("wathe", "hud/mood_happy");
    public static final ResourceLocation MOOD_MID = ResourceLocation.fromNamespaceAndPath("wathe", "hud/mood_mid");
    public static final ResourceLocation MOOD_DEPRESSIVE = ResourceLocation.fromNamespaceAndPath("wathe", "hud/mood_depressive");
    public static final ResourceLocation MOOD_KILLER = ResourceLocation.fromNamespaceAndPath("wathe", "hud/mood_killer");
    public static final ResourceLocation MOOD_PSYCHO = ResourceLocation.fromNamespaceAndPath("wathe", "hud/mood_psycho");
    public static final ResourceLocation MOOD_PSYCHO_HIT = ResourceLocation.fromNamespaceAndPath("wathe", "hud/mood_psycho_hit");
    public static final ResourceLocation MOOD_PSYCHO_EYES = ResourceLocation.fromNamespaceAndPath("wathe", "hud/mood_psycho_eyes");
    public static final ResourceLocation MOOD_NEU = ResourceLocation.fromNamespaceAndPath("noellesroles", "hud/mood_neu");
    public static final ResourceLocation MOOD_VIG = ResourceLocation.fromNamespaceAndPath("noellesroles", "hud/mood_vig");
    public static final ResourceLocation MOOD_JESTER = ResourceLocation.fromNamespaceAndPath("noellesroles", "hud/mood_jester");

    public static final int BASE_LEFT_X = 6;
    public static final int BASE_TOP_Y = 6;
    public static final int MIN_GAUGE_WIDTH = 148;
    public static final int MAX_GAUGE_WIDTH = 224;
    public static final int GAUGE_HEIGHT = 22;
    public static final int TASK_SLIP_HEIGHT = 14;
    public static final int TASK_SLIP_GAP = 2;

    private static final int OXBLOOD_TOP = 0xEC180C12;
    private static final int OXBLOOD_BOTTOM = 0xF40C060A;
    private static final int OXIDIZED_COPPER = 0xFF9E5A3C;
    private static final int OXIDIZED_COPPER_HI = 0xFFD48862;
    private static final int OXBLOOD_CRIMSON = 0xFFD84A44;

    public static final Map<SREPlayerTaskComponent.Task, TaskRenderer> renderers = new HashMap<>();
    private static final List<SREPlayerTaskComponent.Task> toRemoveList = new ArrayList<>();
    private static final int KILLER_BAR_COLOR = Mth.hsvToRgb(0F, 1.0F, 0.6F);
    private static final int PSYCHO_COLOR = Mth.hsvToRgb(0F, 1.0F, 0.5F);

    public static Random random = new Random();
    public static float arrowProgress = 1f;
    public static float moodRender = 0f;
    public static float moodOffset = 0f;
    public static float moodTextWidth = 112f;
    public static float moodAlpha = 1f;

    private static int activeGaugeWidth = MIN_GAUGE_WIDTH;
    private static int localTaskRailBottomY = 0;
    private static int localMiniGameBottomY = 0;
    private static boolean gaugeVisibleThisTick = false;

    public static void resetSessionState() {
        renderers.clear();
        toRemoveList.clear();
        arrowProgress = 1.0f;
        moodRender = 0.0f;
        moodOffset = 0.0f;
        moodTextWidth = 112.0f;
        moodAlpha = 1.0f;
        activeGaugeWidth = MIN_GAUGE_WIDTH;
        localTaskRailBottomY = 0;
        localMiniGameBottomY = 0;
        gaugeVisibleThisTick = false;
    }

    /**
     * Pure layout calculator returning the screen-space bottom Y of {@code HudMoodRenderer}
     * (+ {@code MiniGameHudRenderer} rows when active).
     */
    public static int computeBottomY(int moodTopOffset, boolean gaugeVisible, int activeTaskSlipCount, int miniGameRows) {
        if (!gaugeVisible && activeTaskSlipCount <= 0 && miniGameRows <= 0) {
            return 6;
        }
        int bottom = BASE_TOP_Y + GAUGE_HEIGHT;
        if (activeTaskSlipCount > 0) {
            bottom += 3 + activeTaskSlipCount * TASK_SLIP_HEIGHT + (activeTaskSlipCount - 1) * TASK_SLIP_GAP;
        }
        if (miniGameRows > 0) {
            bottom += 3 + miniGameRows * 16 + (miniGameRows - 1) * 2;
        }
        return Math.max(6, moodTopOffset + bottom);
    }

    /** Returns the live bottom screen-pixel Y of the Sanity Gauge + Telegraph Task Slips + MiniGame sub-gauges. */
    public static int resolveBottomY() {
        if (!gaugeVisibleThisTick && localMiniGameBottomY <= 0) {
            return 6;
        }
        int topOffset = 0;
        try {
            SREClientConfig cfg = SREClientConfig.instance();
            if (cfg != null) {
                topOffset = cfg.moodTopOffset;
            }
        } catch (Throwable ignored) {
        }
        int localBottom = Math.max(localTaskRailBottomY, localMiniGameBottomY);
        return Math.max(6, topOffset + localBottom);
    }

    public static int getActiveGaugeWidth() {
        return activeGaugeWidth;
    }

    static int getLocalNextSlipY() {
        int base = gaugeVisibleThisTick ? Math.max(BASE_TOP_Y + GAUGE_HEIGHT, localTaskRailBottomY) : BASE_TOP_Y;
        return base + 3;
    }

    static void notifyMiniGameBottomLocalY(int bottomLocalY) {
        localMiniGameBottomY = Math.max(0, bottomLocalY);
    }

    /** Resolves active gauge width (always >= {@link #MIN_GAUGE_WIDTH} even when 0 tasks are active). */
    public static int computeActiveGaugeWidth(int widestTaskTextPx) {
        return Mth.clamp(Math.max(MIN_GAUGE_WIDTH, widestTaskTextPx + 26), MIN_GAUGE_WIDTH, MAX_GAUGE_WIDTH);
    }

    @Environment(EnvType.CLIENT)
    public static void renderHud(@NotNull Player player, Font textRenderer, FakeGuiGraphics context, DeltaTracker tickCounter) {
        localMiniGameBottomY = 0;
        SREGameWorldComponent gameWorldComponent = SREClient.gameComponent;
        if (gameWorldComponent == null || !gameWorldComponent.isRunning() || !SREClient.isPlayerAliveAndInSurvival()
                || !gameWorldComponent.getGameMode().hasMood()) {
            gaugeVisibleThisTick = false;
            localTaskRailBottomY = 0;
            return;
        }

        float delta = 1.0f;
        SREPlayerMoodComponent component = SREPlayerMoodComponent.KEY.get(player);
        float targetMood = Mth.clamp(component.getMood(), 0.0f, 1.0f);
        float oldMood = moodRender;
        if (SleeperModalChrome.isLowMotion()) {
            moodRender = targetMood;
        } else {
            moodRender = Mth.clamp(Mth.lerp(delta / 4.0f, moodRender, targetMood), 0.0f, 1.0f);
        }
        // Always keep sanity gauge opaque (1.0f) even when renderers.isEmpty() (0 active tasks)!
        moodAlpha = 1.0f;

        SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
        if (psycho.getPsychoTicks() > 0) {
            gaugeVisibleThisTick = true;
            activeGaugeWidth = 172;
            localTaskRailBottomY = BASE_TOP_Y + GAUGE_HEIGHT;
            renderPsycho(player, textRenderer, context, psycho);
            return;
        }

        Map<SREPlayerTaskComponent.Task, SREPlayerTaskComponent.TrainTask> tasks = component.getTasks();
        for (var task : tasks.keySet()) {
            if (!renderers.containsKey(task)) {
                for (TaskRenderer renderer : renderers.values()) {
                    renderer.index++;
                }
                renderers.put(task, new TaskRenderer());
            }
        }
        toRemoveList.clear();
        for (var taskType : SREPlayerTaskComponent.Task.values()) {
            TaskRenderer task = renderers.get(taskType);
            if (task != null) {
                task.present = false;
                if (task.tick(tasks.get(taskType), delta)) {
                    toRemoveList.add(taskType);
                }
            }
        }
        for (int i = 0; i < toRemoveList.size(); i++) {
            renderers.remove(toRemoveList.get(i));
        }

        int widestTaskW = 0;
        TaskRenderer maxRenderer = null;
        for (TaskRenderer tr : renderers.values()) {
            widestTaskW = Math.max(widestTaskW, textRenderer.width(tr.text));
            if (maxRenderer == null || tr.offset > maxRenderer.offset) {
                maxRenderer = tr;
            }
        }
        activeGaugeWidth = computeActiveGaugeWidth(widestTaskW);
        float targetTextW = Math.max(MIN_GAUGE_WIDTH - 34, widestTaskW);
        moodOffset = maxRenderer != null
                ? (SleeperModalChrome.isLowMotion() ? maxRenderer.offset : Mth.lerp(delta / 8.0f, moodOffset, maxRenderer.offset))
                : 0.0f;
        moodTextWidth = SleeperModalChrome.isLowMotion()
                ? targetTextW
                : Mth.lerp(delta / 8.0f, Math.max(96.0f, moodTextWidth), targetTextW);

        SRERole role = gameWorldComponent.getRole(player);
        boolean renderedGauge = false;
        if (role != null) {
            if (role.getMoodType() == SRERole.MoodType.FAKE) {
                renderedGauge = true;
                renderKiller(textRenderer, context, role.getMoodColor(), role);
            } else if (role.getMoodType() == SRERole.MoodType.REAL) {
                renderedGauge = true;
                renderCivilian(textRenderer, context, oldMood, role.getMoodColor(), role);
            }
        }
        gaugeVisibleThisTick = renderedGauge || !renderers.isEmpty();

        // Perforated Telegraph Task Slip Rail below Sanity Gauge
        int railStartY = (renderedGauge ? (BASE_TOP_Y + GAUGE_HEIGHT + 3) : BASE_TOP_Y);
        int maxBottomY = renderedGauge ? (BASE_TOP_Y + GAUGE_HEIGHT) : BASE_TOP_Y;

        if (!renderers.isEmpty()) {
            List<TaskRenderer> ordered = new ArrayList<>(renderers.values());
            ordered.sort(Comparator.comparingInt(tr -> tr.index));
            boolean lowMotion = SleeperModalChrome.isLowMotion();
            boolean killerTasks = role != null && role.getMoodType() == SRERole.MoodType.FAKE;

            for (TaskRenderer tr : ordered) {
                float a = Mth.clamp(tr.alpha, 0.0f, 1.0f);
                if (Math.round(a * 255.0f) < 8) {
                    continue;
                }
                float visualRow = lowMotion ? tr.index : Math.max(0.0f, tr.offset);
                int slipY = railStartY + Math.round(visualRow * (TASK_SLIP_HEIGHT + TASK_SLIP_GAP));
                int slideX = lowMotion ? 0 : Math.round(-(1.0f - a) * 6.0f);
                int slipX = BASE_LEFT_X + slideX;
                int slipW = Math.max(activeGaugeWidth, Math.min(MAX_GAUGE_WIDTH, textRenderer.width(tr.text) + 22));

                drawTelegraphTaskSlip(context, textRenderer, slipX, slipY, slipW, TASK_SLIP_HEIGHT, tr.text, a, killerTasks);
                maxBottomY = Math.max(maxBottomY, slipY + TASK_SLIP_HEIGHT);
            }
        }

        localTaskRailBottomY = maxBottomY;
        arrowProgress = SleeperModalChrome.isLowMotion() ? 0.0f : Mth.lerp(delta / 8.0f, arrowProgress, 0.0f);
    }

    private static void renderCivilian(@NotNull Font textRenderer, @NotNull FakeGuiGraphics context,
                                       float prevMood, int color, SRERole role) {
        if (arrowProgress < 0.1f && !SleeperModalChrome.isLowMotion()) {
            if (prevMood >= GameConstants.DEPRESSIVE_MOOD_THRESHOLD && moodRender < GameConstants.DEPRESSIVE_MOOD_THRESHOLD) {
                arrowProgress = -1.0f;
            } else if (prevMood >= GameConstants.MID_MOOD_THRESHOLD && moodRender < GameConstants.MID_MOOD_THRESHOLD) {
                arrowProgress = -1.0f;
            }
        }
        float clampedMood = Mth.clamp(moodRender, 0.0f, 1.0f);
        moodRender = clampedMood;

        boolean lowSanity = clampedMood < GameConstants.DEPRESSIVE_MOOD_THRESHOLD;
        boolean midSanity = !lowSanity && clampedMood < GameConstants.MID_MOOD_THRESHOLD;
        float lowPulse = (lowSanity && !SleeperModalChrome.isLowMotion())
                ? (0.55f + 0.45f * Mth.sin((Util.getMillis() % 1100L) / 1100.0f * Mth.TWO_PI))
                : 1.0f;

        int crestCore;
        int liquidBody;
        int liquidHi;
        if (lowSanity) {
            crestCore = TrainHudChrome.lerpColor(0xFFA8322E, OXBLOOD_CRIMSON, lowPulse);
            liquidBody = crestCore;
            liquidHi = 0xFFFF968A;
        } else if (midSanity) {
            crestCore = TrainHudChrome.STATE_WARN;
            liquidBody = TrainHudChrome.lerpColor(TrainHudChrome.activeBrass(), TrainHudChrome.STATE_WARN, 0.65f);
            liquidHi = TrainHudChrome.activeBrassHi();
        } else if (role.isVigilanteTeam()) {
            crestCore = 0xFF68B9E8;
            liquidBody = TrainHudChrome.lerpColor(0xFF4CA0CE, TrainHudChrome.STATE_SAFE, 0.35f);
            liquidHi = 0xFFB8E8FF;
        } else if (role.isNeutrals() && !role.isNeutralForKiller()) {
            crestCore = 0xFFE0A445;
            liquidBody = TrainHudChrome.lerpColor(TrainHudChrome.activeBrass(), 0xFFE0A445, 0.6f);
            liquidHi = TrainHudChrome.activeBrassHi();
        } else {
            crestCore = TrainHudChrome.STATE_SAFE;
            liquidBody = TrainHudChrome.lerpColor(TrainHudChrome.STATE_SAFE, TrainHudChrome.activeBrass(), 0.28f);
            liquidHi = TrainHudChrome.activeBrassHi();
        }

        Component label = Component.translatable("hud.sre.mood.sanity_title");
        String pctText = Math.round(clampedMood * 100.0f) + "%";
        int pctColor = lowSanity ? TrainHudChrome.STATE_DANGER_TEXT
                : (midSanity ? TrainHudChrome.STATE_WARN : TrainHudChrome.TEXT_PRIMARY);

        drawSanityGaugePlaque(context, textRenderer, BASE_LEFT_X, BASE_TOP_Y, activeGaugeWidth, GAUGE_HEIGHT,
                TrainHudChrome.activeSurfaceTop(), TrainHudChrome.activeSurfaceBottom(),
                lowSanity ? TrainHudChrome.lerpColor(TrainHudChrome.activeBrassDim(), OXBLOOD_CRIMSON, 0.45f * lowPulse)
                        : TrainHudChrome.activeBrassDim(),
                TrainHudChrome.activeBrass(),
                crestCore, false, label, pctText, pctColor, clampedMood, liquidBody, liquidHi);
    }

    /**
     * Shared entry point allowing {@code GlitchRobotMoodMixin} and {@code JesterMoodRenderer} to render
     * disguised role-tinted gauges using the unified 0-task-visible Antique Brass Sanity Gauge.
     */
    public static void renderDisguisedRoleMoodGauge(@NotNull Font textRenderer, @NotNull FakeGuiGraphics context,
                                                    int roleAccentRgb, @Nullable SRERole role) {
        float clamped = Mth.clamp(moodRender <= 0.01f ? 1.0f : moodRender, 0.0f, 1.0f);
        int accent = 0xFF000000 | (roleAccentRgb & 0x00FFFFFF);
        int hi = TrainHudChrome.lerpColor(accent, 0xFFFFFFFF, 0.38f);
        Component label = Component.translatable("hud.sre.mood.sanity_title");
        String pctText = Math.round(clamped * 100.0f) + "%";
        drawSanityGaugePlaque(context, textRenderer, BASE_LEFT_X, BASE_TOP_Y, activeGaugeWidth, GAUGE_HEIGHT,
                TrainHudChrome.activeSurfaceTop(), TrainHudChrome.activeSurfaceBottom(),
                TrainHudChrome.activeBrassDim(), TrainHudChrome.activeBrass(),
                accent, false, label, pctText, TrainHudChrome.TEXT_PRIMARY, clamped, accent, hi);
    }

    private static void renderKiller(@NotNull Font textRenderer, @NotNull FakeGuiGraphics context, int color, SRERole role) {
        if (moodRender < 0) {
            moodRender = 0;
        }
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        // Restrained dual-beat cardiac tension waveform (static high-contrast under F6 low-motion)
        float phase = (Util.getMillis() % 1400L) / 1400.0f;
        float beat1 = phase < 0.16f ? Mth.sin((phase / 0.16f) * Mth.PI) : 0.0f;
        float beat2 = (phase >= 0.22f && phase < 0.36f) ? 0.65f * Mth.sin(((phase - 0.22f) / 0.14f) * Mth.PI) : 0.0f;
        float pulse = lowMotion ? 0.0f : Math.max(beat1, beat2);

        int baseAccent = (color != 0 ? (0xFF000000 | (color & 0x00FFFFFF)) : (0xFF000000 | (KILLER_BAR_COLOR & 0x00FFFFFF)));
        int crestCol = TrainHudChrome.lerpColor(OXIDIZED_COPPER, OXBLOOD_CRIMSON, 0.55f + 0.45f * pulse);
        int barBody = TrainHudChrome.lerpColor(baseAccent, OXBLOOD_CRIMSON, 0.45f + 0.35f * pulse);
        int barHi = TrainHudChrome.lerpColor(OXIDIZED_COPPER_HI, 0xFFFFB0A4, 0.45f * pulse);
        float fillRatio = lowMotion ? 0.84f : Mth.clamp(0.76f + 0.18f * pulse, 0.0f, 1.0f);

        Component label = Component.translatable("hud.sre.mood.killer_pulse");
        String rightTag = renderers.isEmpty() ? "◆" : ("×" + renderers.size());
        drawSanityGaugePlaque(context, textRenderer, BASE_LEFT_X, BASE_TOP_Y, activeGaugeWidth, GAUGE_HEIGHT,
                OXBLOOD_TOP, OXBLOOD_BOTTOM,
                TrainHudChrome.lerpColor(OXIDIZED_COPPER, OXBLOOD_CRIMSON, 0.35f * pulse),
                OXIDIZED_COPPER_HI,
                crestCol, true, label, rightTag, OXIDIZED_COPPER_HI, fillRatio, barBody, barHi);
    }

    private static void renderPsycho(@NotNull Player player, @NotNull Font renderer, @NotNull FakeGuiGraphics context,
                                     SREPlayerPsychoComponent component) {
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        float maxTimer = Math.max(1.0f, GameConstants.getPsychoTimer());
        float durationRatio = Mth.clamp(component.getPsychoTicks() / maxTimer, 0.0f, 1.0f);
        int secondsLeft = Math.max(0, Mth.ceil(component.getPsychoTicks() / 20.0f));
        float pulse = lowMotion ? 0.0f : (0.5f + 0.5f * Mth.sin((Util.getMillis() % 680L) / 680.0f * Mth.TWO_PI));

        int borderCol = TrainHudChrome.lerpColor(OXIDIZED_COPPER, OXBLOOD_CRIMSON, 0.55f + 0.45f * pulse);
        int barBody = TrainHudChrome.lerpColor(0xFFB8322E, 0xFFFF5A52, 0.40f + 0.45f * pulse);
        int barHi = 0xFFFFB4A8;

        Component title = Component.translatable("game.psycho_mode.text");
        String rightTimer = secondsLeft + "s";
        if (component.armour > 0) {
            rightTimer = "♦" + component.armour + " · " + rightTimer;
        }

        drawSanityGaugePlaque(context, renderer, BASE_LEFT_X, BASE_TOP_Y, activeGaugeWidth, GAUGE_HEIGHT,
                0xF2240B10, 0xF6120508,
                borderCol, OXIDIZED_COPPER_HI,
                barBody, true, title, rightTimer, TrainHudChrome.STATE_DANGER_TEXT,
                durationRatio, barBody, barHi);
    }

    private static void drawSanityGaugePlaque(FakeGuiGraphics g, Font font,
                                              int x, int y, int w, int h,
                                              int topBg, int botBg, int borderCol, int cornerCol,
                                              int crestColor, boolean killerCrest,
                                              Component titleComp, String valueText, int valueColor,
                                              float fillRatio, int fillBodyCol, int fillHiCol) {
        TrainHudChrome.drawChamferPlaque(g, x, y, w, h, topBg, botBg, borderCol, cornerCol);

        // Left 16x16 recessed faceted brass sanity medallion cap (zero BlitTexAtlasAction)
        int capX = x + 3;
        int capY = y + 3;
        int capSize = 16;
        g.fill(capX + 1, capY, capX + capSize - 1, capY + capSize, 0xE6060A14);
        g.fill(capX, capY + 1, capX + capSize, capY + capSize - 1, 0xE6060A14);
        int bezelCol = TrainHudChrome.withFixedAlpha(borderCol, 0xCC);
        g.fill(capX + 1, capY, capX + capSize - 1, capY + 1, bezelCol);
        g.fill(capX + 1, capY + capSize - 1, capX + capSize - 1, capY + capSize, bezelCol);
        g.fill(capX, capY + 1, capX + 1, capY + capSize - 1, bezelCol);
        g.fill(capX + capSize - 1, capY + 1, capX + capSize, capY + capSize - 1, bezelCol);

        int cx = capX + capSize / 2;
        int cy = capY + capSize / 2;
        if (killerCrest) {
            // Faceted oxblood dagger / pulse diamond emblem
            g.fill(cx - 1, cy - 5, cx + 1, cy + 5, crestColor);
            g.fill(cx - 3, cy - 1, cx + 3, cy + 1, crestColor);
            g.fill(cx - 2, cy - 2, cx + 2, cy + 2, OXIDIZED_COPPER_HI);
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFFFFE6DC);
        } else {
            // Faceted antique brass & emerald/amber lantern jewel crest
            g.fill(cx - 3, cy - 3, cx + 3, cy + 3, TrainHudChrome.withFixedAlpha(crestColor, 0x55));
            g.fill(cx - 2, cy - 4, cx + 2, cy + 4, crestColor);
            g.fill(cx - 4, cy - 2, cx + 4, cy + 2, crestColor);
            g.fill(cx - 1, cy - 2, cx + 1, cy + 2, fillHiCol);
            g.fill(cx - 2, cy - 1, cx + 2, cy + 1, fillHiCol);
            if (Math.abs(arrowProgress) > 0.08f && !SleeperModalChrome.isLowMotion()) {
                // Procedural sanity drop micro-chevron
                int chevAlpha = Mth.clamp(Math.round(Math.abs(arrowProgress) * 235.0f), 0, 255);
                if (chevAlpha >= 12) {
                    int chevCol = TrainHudChrome.withFixedAlpha(TrainHudChrome.STATE_DANGER_TEXT, chevAlpha);
                    g.fill(cx - 2, capY + capSize - 3, cx + 2, capY + capSize - 2, chevCol);
                    g.fill(cx - 1, capY + capSize - 2, cx + 1, capY + capSize - 1, chevCol);
                }
            }
        }

        // Right column: Title + Value readout above Graduated Sanity Liquid Column
        int colLeft = capX + capSize + 4;
        int colRight = x + w - 5;
        int colW = Math.max(40, colRight - colLeft);

        String cleanTitle = TrainHudChrome.cleanPlainText(titleComp);
        int valW = font.width(valueText);
        int maxTitleW = Math.max(24, colW - valW - 4);
        if (font.width(cleanTitle) > maxTitleW) {
            cleanTitle = font.plainSubstrByWidth(cleanTitle, Math.max(12, maxTitleW - font.width("…"))) + "…";
        }
        int textY = y + 3;
        TrainHudChrome.drawSafeString(g, font, cleanTitle, colLeft, textY,
                killerCrest ? 0xFFE8C4B8 : TrainHudChrome.TEXT_SECONDARY, true);
        TrainHudChrome.drawSafeString(g, font, valueText, colRight - valW, textY, valueColor, true);

        // Recessed #060A14 velvet liquid column with brass tick marks
        int barY = y + 14;
        int barH = 5;
        int frameCol = killerCrest ? TrainHudChrome.withFixedAlpha(OXIDIZED_COPPER, 0xCC) : TrainHudChrome.activeBrassDim();
        g.fill(colLeft, barY, colRight, barY + barH, 0xEB060A14);
        g.fill(colLeft, barY, colRight, barY + 1, frameCol);
        g.fill(colLeft, barY + barH - 1, colRight, barY + barH, frameCol);
        g.fill(colLeft, barY + 1, colLeft + 1, barY + barH - 1, frameCol);
        g.fill(colRight - 1, barY + 1, colRight, barY + barH - 1, frameCol);

        int innerW = Math.max(0, colW - 2);
        int fillW = Math.round(innerW * Mth.clamp(fillRatio, 0.0f, 1.0f));
        if (fillW > 0) {
            int fx0 = colLeft + 1;
            int fx1 = fx0 + fillW;
            g.fill(fx0, barY + 1, fx1, barY + 2, fillHiCol);
            g.fill(fx0, barY + 2, fx1, barY + barH - 1, fillBodyCol);
            if (fillW >= 2) {
                g.fill(fx1 - 1, barY + 1, fx1, barY + barH - 1, fillHiCol);
            }
        }

        // Precision graduation tick marks at Depressive (30%), Mid (55%), and High (80%) thresholds
        int tickCol = TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrassDark(), 0xAA);
        int t30 = colLeft + 1 + Math.round(innerW * GameConstants.DEPRESSIVE_MOOD_THRESHOLD);
        int t55 = colLeft + 1 + Math.round(innerW * GameConstants.MID_MOOD_THRESHOLD);
        int t80 = colLeft + 1 + Math.round(innerW * 0.80f);
        g.fill(t30, barY, t30 + 1, barY + barH, tickCol);
        g.fill(t55, barY, t55 + 1, barY + barH, tickCol);
        g.fill(t80, barY + 1, t80 + 1, barY + 2, tickCol);
    }

    private static void drawTelegraphTaskSlip(FakeGuiGraphics g, Font font,
                                              int x, int y, int w, int h,
                                              Component taskText, float alpha, boolean killerTask) {
        int topBg = TrainHudChrome.withAlpha(0xE60D1526, alpha);
        int botBg = TrainHudChrome.withAlpha(0xEE080E1B, alpha);
        int border = TrainHudChrome.withAlpha(
                killerTask ? OXIDIZED_COPPER : TrainHudChrome.activeBrassDim(), alpha * 0.85f);
        int pipCol = TrainHudChrome.withAlpha(
                killerTask ? OXIDIZED_COPPER_HI : TrainHudChrome.STATE_SAFE, alpha);

        TrainHudChrome.drawChamferPlaque(g, x, y, w, h, topBg, botBg, border, 0);
        // Left 2px perforated telegraph spine + diamond pip
        g.fill(x + 1, y + 2, x + 3, y + h - 2, pipCol);
        TrainHudChrome.drawMicroDiamond(g, x + 7, y + h / 2, pipCol);

        String clean = TrainHudChrome.cleanPlainText(taskText);
        int maxTextW = Math.max(32, w - 18);
        if (font.width(clean) > maxTextW) {
            clean = font.plainSubstrByWidth(clean, Math.max(16, maxTextW - font.width("…"))) + "…";
        }
        int textColor = TrainHudChrome.withAlpha(
                killerTask ? 0xFFF2DDD4 : TrainHudChrome.TEXT_PRIMARY, alpha);
        int textY = y + (h - font.lineHeight) / 2 + 1;
        TrainHudChrome.drawSafeString(g, font, clean, x + 13, textY, textColor, true);
    }

    public static class TaskRenderer {
        public int index = 0;
        public float offset = -1f;
        public float alpha = 0.075f;
        public boolean present = false;
        public Component text = Component.empty();

        public boolean tick(SREPlayerTaskComponent.TrainTask present, float delta) {
            if (present != null) {
                Component taskNameComponent;
                if (present.getType() == SREPlayerTaskComponent.Task.CUSTOM) {
                    taskNameComponent = Component.literal(present.getName());
                } else {
                    taskNameComponent = Component.translatable("task." + present.getName());
                }
                this.text = Component.translatable("task." + (SREClient.isKiller() ? "fake" : "feel"))
                        .append(taskNameComponent);
            }
            this.present = present != null;
            if (SleeperModalChrome.isLowMotion()) {
                this.alpha = present != null ? 1.0f : 0.0f;
                this.offset = this.index;
            } else {
                this.alpha = Mth.lerp(delta / 4.0f, this.alpha, present != null ? 1.0f : 0.0f);
                this.offset = Mth.lerp(delta / 6.0f, this.offset, this.index);
            }
            return this.alpha < 0.075f || (((int) (this.alpha * 255.0f) << 24) & -67108864) == 0;
        }
    }
}
