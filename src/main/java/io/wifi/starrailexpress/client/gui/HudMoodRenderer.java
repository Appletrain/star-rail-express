// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import org.agmas.noellesroles.client.BuiltinRoleVisuals;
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
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Original mood sprite, task text and underline in the top-left corner. */
public class HudMoodRenderer {
    private static final java.util.Map<ResourceLocation, ResourceLocation> ROLE_ICONS = new java.util.HashMap<>();

    public static void registerRoleIcon(ResourceLocation role, ResourceLocation sprite) {
        ROLE_ICONS.put(role, sprite);
    }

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
    public static final int GAUGE_HEIGHT = 17;
    public static final int TASK_SLIP_HEIGHT = 10;
    public static final int TASK_SLIP_GAP = 0;

    public static final Map<SREPlayerTaskComponent.Task, TaskRenderer> renderers = new HashMap<>();
    private static final List<SREPlayerTaskComponent.Task> toRemoveList = new ArrayList<>();
    private static final int KILLER_BAR_COLOR = Mth.hsvToRgb(0F, 1.0F, 0.6F);
    private static final int PSYCHO_COLOR = Mth.hsvToRgb(0F, 1.0F, 0.5F);

    public static Random random = new Random();
    public static float arrowProgress = 1f;
    public static float moodRender = 0f;
    public static float moodOffset = 0f;
    public static float moodTextWidth = 0f;
    public static float moodAlpha = 0f;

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
        moodTextWidth = 0.0f;
        moodAlpha = 0.0f;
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
        int lastRow = Math.max(0, activeTaskSlipCount - 1);
        int bottom = BASE_TOP_Y;
        if (gaugeVisible) {
            bottom += Math.max(GAUGE_HEIGHT + 3 * lastRow, 12 + TASK_SLIP_HEIGHT * lastRow);
        } else if (activeTaskSlipCount > 0) {
            bottom += TASK_SLIP_HEIGHT * activeTaskSlipCount;
        }
        if (miniGameRows > 0) {
            bottom += 3 + miniGameRows * 16 + (miniGameRows - 1) * 2;
        }
        return Math.max(6, moodTopOffset + bottom);
    }

    /** Returns the live bottom screen-pixel Y of the mood icon, tasks and mini-game rows. */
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
        int base = gaugeVisibleThisTick ? localTaskRailBottomY : BASE_TOP_Y;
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
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.MOOD)) return;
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
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        moodRender = lowMotion ? targetMood : Mth.lerp(delta / 4, moodRender, targetMood);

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
            int removedIndex = renderers.remove(toRemoveList.get(i)).index;
            for (TaskRenderer remaining : renderers.values()) {
                if (remaining.index > removedIndex) {
                    remaining.index--;
                }
            }
        }

        int widestTaskW = 0;
        TaskRenderer lastTask = null;
        for (TaskRenderer task : renderers.values()) {
            int alpha = (int) (task.alpha * 255);
            if (alpha >= 8) {
                context.pose().pushPose();
                context.pose().translate(0, TASK_SLIP_HEIGHT * task.offset, 0);
                context.drawString(textRenderer, task.text, 22, BASE_TOP_Y, (alpha << 24) | 0xFFFFFF, false);
                context.pose().popPose();
            }
            widestTaskW = Math.max(widestTaskW, textRenderer.width(task.text));
            if (lastTask == null || task.offset > lastTask.offset) {
                lastTask = task;
            }
        }
        activeGaugeWidth = computeActiveGaugeWidth(widestTaskW);
        float targetAlpha = lastTask == null ? 0f : 1f;
        moodAlpha = lowMotion ? targetAlpha : Mth.lerp(delta / 8, moodAlpha, targetAlpha);
        float targetOffset = lastTask == null ? 0f : lastTask.offset;
        moodOffset = lowMotion ? targetOffset : Mth.lerp(delta / 8, moodOffset, targetOffset);
        if (lastTask != null) {
            float width = textRenderer.width(lastTask.text);
            moodTextWidth = lowMotion ? width : Mth.lerp(delta / 8, moodTextWidth, width);
        }

        SRERole role = gameWorldComponent.getDisplayRole(player);
        boolean renderedGauge = false;
        if (role != null) {
            var displayType = role.getMoodType();
            int displayColor = role.getMoodColor();
            for (var rule : appearances) {
                displayType = rule.type(role, displayType);
                displayColor = rule.color(role, displayColor);
            }
            if (displayType == SRERole.MoodType.FAKE) {
                renderedGauge = true;
                renderKiller(textRenderer, context, displayColor, role);
            } else if (displayType == SRERole.MoodType.REAL) {
                renderedGauge = true;
                renderCivilian(textRenderer, context, oldMood, displayColor, role);
            }
        }
        gaugeVisibleThisTick = renderedGauge || !renderers.isEmpty();

        // Keep the next HUD below the last visible row while completed tasks slide out.
        int rows = lastTask == null ? 0 : 1 + Mth.ceil(Math.max(lastTask.offset, moodOffset));
        localTaskRailBottomY = computeBottomY(0, renderedGauge, rows, 0);
        arrowProgress = lowMotion ? 0f : Mth.lerp(delta / 8, arrowProgress, 0f);
    }

    private static void renderCivilian(@NotNull Font textRenderer, @NotNull FakeGuiGraphics context,
                                       float prevMood, int color, SRERole role) {
        ResourceLocation mood = MOOD_HAPPY;
        if (moodRender < GameConstants.DEPRESSIVE_MOOD_THRESHOLD) {
            mood = MOOD_DEPRESSIVE;
        } else if (moodRender < GameConstants.MID_MOOD_THRESHOLD) {
            mood = MOOD_MID;
        } else if (role.isVigilanteTeam()) {
            mood = MOOD_VIG;
        } else if (role.isNeutrals() && !role.isNeutralForKiller()) {
            mood = MOOD_NEU;
        }
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        if (arrowProgress < 0.1f && (prevMood >= GameConstants.DEPRESSIVE_MOOD_THRESHOLD && moodRender < GameConstants.DEPRESSIVE_MOOD_THRESHOLD
                || prevMood >= GameConstants.MID_MOOD_THRESHOLD && moodRender < GameConstants.MID_MOOD_THRESHOLD)) {
            arrowProgress = -1f;
        }
        context.pose().pushPose();
        context.pose().translate(0, 3 * moodOffset, 0);
        var sprite = ROLE_ICONS.getOrDefault(role.identifier(), mood);
        for (var rule : appearances) sprite = rule.icon(role, sprite);
        context.blitSprite(sprite, 5, BASE_TOP_Y, 14, GAUGE_HEIGHT);
        if (!lowMotion && Math.abs(arrowProgress) > 0.01f) {
            drawMoodArrow(context);
        }
        context.pose().popPose();
        drawMoodBar(textRenderer, context, color);
    }

    private static void drawMoodArrow(FakeGuiGraphics context) {
        boolean up = arrowProgress > 0;
        context.pose().translate(0, (up ? 0 : 4) + arrowProgress * 4, 0);
        context.setColor(1f, 1f, 1f, (float) Math.sin(Math.abs(arrowProgress) * Math.PI));
        context.blitSprite(up ? ARROW_UP : ARROW_DOWN, 7, BASE_TOP_Y, 10, 13);
        context.setColor(1f, 1f, 1f, 1f);
    }

    public static void renderDisguisedRoleMoodGauge(@NotNull Font textRenderer, @NotNull FakeGuiGraphics context,
                                                    int roleAccentRgb, @Nullable SRERole role) {
        ResourceLocation mood = role == ModRoles.GLITCH_ROBOT ? MOOD_HAPPY : MOOD_JESTER;
        context.pose().pushPose();
        context.pose().translate(0, 3 * moodOffset, 0);
        context.blitSprite(mood, 5, BASE_TOP_Y, 14, GAUGE_HEIGHT);
        context.pose().popPose();
        drawMoodBar(textRenderer, context, roleAccentRgb);
    }

    private static void renderKiller(@NotNull Font textRenderer, @NotNull FakeGuiGraphics context, int color, SRERole role) {
        var disguise = BuiltinRoleVisuals.disguisedMood();
        if (disguise != null) {
            renderDisguisedRoleMoodGauge(textRenderer, context, disguise.color(), role);
            return;
        }
        ResourceLocation mood = MOOD_KILLER;
        if (role.isNeutrals()) {
            mood = role.isNeutralForKiller() ? MOOD_JESTER : MOOD_NEU;
        } else if (role.isInnocent()) {
            mood = MOOD_HAPPY;
        }
        context.pose().pushPose();
        context.pose().translate(0, 3 * moodOffset, 0);
        var sprite = ROLE_ICONS.getOrDefault(role.identifier(), mood);
        for (var rule : appearances) sprite = rule.icon(role, sprite);
        context.blitSprite(sprite, 5, BASE_TOP_Y, 14, GAUGE_HEIGHT);
        context.pose().popPose();
        drawMoodBar(textRenderer, context, color != 0 ? color : KILLER_BAR_COLOR);
    }

    private static void drawMoodBar(Font font, FakeGuiGraphics context, int color) {
        int alpha = (int) (moodAlpha * 255);
        if (alpha < 8 || moodTextWidth <= 8 || moodRender <= 0) {
            return;
        }
        context.pose().pushPose();
        context.pose().translate(26, 8 + font.lineHeight + TASK_SLIP_HEIGHT * moodOffset, 0);
        context.pose().scale((moodTextWidth - 8) * moodRender, 1, 1);
        context.fill(0, 0, 1, 1, (color & 0xFFFFFF) | (alpha << 24));
        context.pose().popPose();
    }

    private static void renderPsycho(@NotNull Player player, @NotNull Font renderer, @NotNull FakeGuiGraphics context,
            SREPlayerPsychoComponent component) {
        Component text = Component.translatable("game.psycho_mode.text").withColor(PSYCHO_COLOR);
        int width = renderer.width(text);
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        long seed = player.tickCount * 31L;
        random.setSeed(seed);
        context.pose().pushPose();
        if (!lowMotion) {
            context.pose().translate(random.nextGaussian() / 3, random.nextGaussian() / 3, 0);
        }
        context.enableScissor(22, 6, 180, 23);
        float value = lowMotion ? 0f : 1 - (player.tickCount / 64f) % 1;
        int colorWithAlpha = PSYCHO_COLOR | (255 << 24);
        for (int i = -1; i <= 3; i++) {
            context.pose().pushPose();
            context.pose().translate(value * (width + 4), 6, 0);
            context.drawString(renderer, text, i * (width + 4), 0, colorWithAlpha, false);
            context.pose().popPose();
        }
        context.disableScissor();
        context.pose().popPose();
        context.pose().pushPose();
        if (!lowMotion) {
            context.pose().translate(random.nextGaussian() / 3, random.nextGaussian() / 3, 0);
        }
        context.pose().translate(26, 8 + renderer.lineHeight, 0);
        float duration = Mth.clamp(component.getPsychoTicks() / Math.max(1f, GameConstants.getPsychoTimer()), 0f, 1f);
        context.pose().scale(150 * duration, 1, 1);
        context.fill(0, 0, 1, 1, PSYCHO_COLOR | ((int) (0.9f * 255) << 24));
        context.pose().popPose();
        context.pose().pushPose();
        if (!lowMotion) {
            context.pose().translate(random.nextGaussian() / 3, random.nextGaussian() / 3, 0);
        }
        int psychoArmour = GameConstants.getPsychoModeArmour();
        ResourceLocation moodSprite = component.armour == psychoArmour ? MOOD_PSYCHO : MOOD_PSYCHO_HIT;
        if (lowMotion) {
            context.blitSprite(moodSprite, 5, BASE_TOP_Y, 14, GAUGE_HEIGHT);
            context.blitSprite(MOOD_PSYCHO_EYES, 5, BASE_TOP_Y, 14, GAUGE_HEIGHT);
            context.pose().popPose();
            return;
        }
        for (int i = 1; i <= 12; i++) {
            if ((player.tickCount - i) % 2 != 0)
                continue;
            int tick = (player.tickCount - i) * 40;
            random.setSeed(tick);
            float alpha = (12 - i) / 12f;
            context.pose().pushPose();
            float moodScale = 0.2f + (psychoArmour - component.armour) * 0.8f;
            float eyeScale = 0.8f;
            context.pose().translate((random.nextFloat() - random.nextFloat()) * moodScale * i,
                    (random.nextFloat() - random.nextFloat()) * moodScale * i, -i * 3);
            context.setColor(1f, 1f, 1f, alpha);
            context.blitSprite(moodSprite, 5, BASE_TOP_Y, 14, GAUGE_HEIGHT);
            context.pose().translate((random.nextFloat() - random.nextFloat()) * eyeScale * i,
                    (random.nextFloat() - random.nextFloat()) * eyeScale * i, 1);
            context.blitSprite(MOOD_PSYCHO_EYES, 5, BASE_TOP_Y, 14, GAUGE_HEIGHT);
            context.setColor(1f, 1f, 1f, 1f);
            context.pose().popPose();
        }
        context.pose().popPose();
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
                this.text = BuiltinRoleVisuals.taskText(ClientPresentation.active().taskLabel(present, this.text));
            }
            this.present = present != null;
            if (SleeperModalChrome.isLowMotion()) {
                this.alpha = present != null ? 1.0f : 0.0f;
                this.offset = this.index;
            } else {
                this.alpha = Mth.lerp(delta / 4.0f, this.alpha, present != null ? 1.0f : 0.0f);
                this.offset = Mth.lerp(delta / 8.0f, this.offset, this.index);
            }
            return this.alpha < 0.075f || (((int) (this.alpha * 255.0f) << 24) & -67108864) == 0;
        }
    }

    public interface Appearance {
        SRERole.MoodType type(SRERole role, SRERole.MoodType original);
        int color(SRERole role, int original);
        ResourceLocation icon(SRERole role, ResourceLocation original);
    }
    private static final java.util.List<Appearance> appearances = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerAppearance(Appearance appearance) { appearances.add(appearance); }
}
