// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Tuple;
import org.jetbrains.annotations.NotNull;

public class TimeRenderer {
    public static TimeNumberRenderer view = new TimeNumberRenderer();
    public static float offsetDelta = 0f;
    private static boolean cachedCanSeeTime = false;

    public static void renderHud(Font renderer, @NotNull LocalPlayer player, @NotNull FakeGuiGraphics context, float delta) {
        SREGameWorldComponent gameWorldComponent = SREClient.gameComponent;
        if (gameWorldComponent == null)
            return;
        SRERole role = gameWorldComponent.getRole(player);
        cachedCanSeeTime = gameWorldComponent.isRunning() &&
                (role != null && role.canSeeTime() || GameUtils.isPlayerSpectatingOrCreative(player)
                        || SREClient.cachedCanSeeTime);
        if (cachedCanSeeTime) {
            final var timeCCA = SREGameTimeComponent.KEY.get(player.level());
            int time = timeCCA.getTime();
            boolean isFrozen = timeCCA.isTimeFrozen();
            if (Math.abs(view.getTarget() - time) > 10)
                offsetDelta = time > view.getTarget() ? .6f : -.6f;
            if (time < GameConstants.getInTicks(1, 0)) {
                offsetDelta = -0.9f;
            } else {
                offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);
            }
            view.setTarget(time);
            view.setFrozen(isFrozen);

            int centerX = context.guiWidth() / 2;
            int plaqueWidth = 68;
            if (isFrozen) {
                String frozenStr = TrainHudChrome.cleanPlainText(Component.translatable("hud.time.frozen"));
                plaqueWidth = Math.max(76, 38 + 8 + renderer.width(frozenStr) + 22);
            }
            int plaqueHeight = 21;
            TrainHudChrome.drawHangingDepartureClock(context, centerX, plaqueWidth, plaqueHeight, isFrozen);
            TrainHudChrome.markTopClockRendered(plaqueHeight + 4);

            int colour = isFrozen ? TrainHudChrome.STATE_FROZEN : TrainHudChrome.TEXT_PRIMARY;
            int clipLeft = centerX - plaqueWidth / 2 + 4;
            int clipRight = centerX + plaqueWidth / 2 - 4;
            context.enableScissor(clipLeft, 3, clipRight, plaqueHeight - 3);
            context.pose().pushPose();
            context.pose().translate(context.guiWidth() / 2f - 3f, 6, 0);
            view.render(renderer, context, 0, 0, colour, delta);
            context.pose().popPose();
            context.disableScissor();
        }
    }

    public static void tick() {
        view.update();
    }

    public static class TimeNumberRenderer {
        private final Tuple<ScrollingDigit, ScrollingDigit> minutes = new Tuple<>(new ScrollingDigit(7200, false),
                new ScrollingDigit(720, false));
        private final Tuple<ScrollingDigit, ScrollingDigit> seconds = new Tuple<>(new ScrollingDigit(120, true),
                new ScrollingDigit(12, false));
        private float target;
        private boolean isFrozen = false;

        public void setTarget(float target) {
            this.target = target;
            float seconds = target / 20;
            float mins = seconds / 60;
            this.seconds.getA().setTarget(seconds / 10);
            this.seconds.getB().setTarget(seconds);
            this.minutes.getA().setTarget(mins / 10);
            this.minutes.getB().setTarget(mins);
        }

        public void setFrozen(boolean flag) {
            this.isFrozen = flag;
        }

        public void update() {
            this.minutes.getA().update();
            this.minutes.getB().update();
            this.seconds.getA().update();
            this.seconds.getB().update();
        }

        public void render(Font renderer, @NotNull FakeGuiGraphics context, int x, int y, int colour, float delta) {
            context.pose().pushPose();
            context.pose().translate(x, y, 0);
            if (isFrozen) {
                final int gap = 8;
                final int digitsWidth = 38;
                String frozenStr = TrainHudChrome.cleanPlainText(Component.translatable("hud.time.frozen"));
                int textWidth = renderer.width(frozenStr);
                int totalWidth = textWidth + gap + digitsWidth;
                // Base origin is already shifted by (centerX - 3), so centerX in local coords is +3
                int leftX = 3 - totalWidth / 2;
                context.drawString(renderer, frozenStr, leftX, 0, TrainHudChrome.STATE_FROZEN, true);
                int digitsOriginShift = (leftX + textWidth + gap + 19) - 3;
                context.pose().translate(digitsOriginShift, 0, 0);
            }
            context.pose().translate(16, 0, 0);
            this.seconds.getB().render(renderer, context, colour, delta, isFrozen);
            context.pose().translate(-8, 0, 0);
            this.seconds.getA().render(renderer, context, colour, delta, isFrozen);
            context.pose().translate(-8, 0, 0);
            int colonCol = isFrozen ? TrainHudChrome.STATE_FROZEN : TrainHudChrome.BRASS_HI;
            context.drawString(renderer, ":", 2, 0, colonCol, true);
            context.pose().translate(-8, 0, 0);
            this.minutes.getB().render(renderer, context, colour, delta, isFrozen);
            context.pose().translate(-8, 0, 0);
            this.minutes.getA().render(renderer, context, colour, delta, isFrozen);
            context.pose().popPose();
        }

        public float getTarget() {
            return this.target;
        }
    }

    public static class ScrollingDigit {
        private static final String[] DIGIT_STRINGS = { "0", "1", "2", "3", "4", "5", "6", "7", "8", "9" };
        private final int power;
        private final boolean cap6;
        private float target;
        private float value;
        private float lastValue;

        public ScrollingDigit(int power, boolean cap6) {
            this.power = power;
            this.cap6 = cap6;
        }

        public void update() {
            this.lastValue = this.value;
            this.value = Mth.lerp(0.15f, this.value, this.target);
            if (Math.abs(this.value - this.target) < 0.01f)
                this.value = this.target;
        }

        public void render(@NotNull Font renderer, @NotNull FakeGuiGraphics context, int colour, float delta, boolean isFrozen) {
            float value = Mth.lerp(delta, this.lastValue, this.value);
            int mod = this.cap6 ? 6 : 10;
            int digit = Mth.floor(value) % mod;
            int digitNext = (digit + 1) % mod;
            float base = value % 1;
            float offset = fastPow(base, this.power);
            if (isFrozen) {
                this.lastValue = this.target;
                this.value = this.target;
                value = this.value;
                offset = 0;
            }
            colour &= 0xFFFFFF;
            context.pose().pushPose();
            context.pose().translate(0, -offset * (renderer.lineHeight + 2), 0);
            float alpha = (1.0f - offset) * 255.0f;
            int baseColour = colour | (int) alpha << 24;
            int nextColour = colour | (int) (offset * 255.0f) << 24;
            if ((baseColour & -67108864) != 0)
                context.drawString(renderer, DIGIT_STRINGS[digit], 0, 0, baseColour);
            if ((nextColour & -67108864) != 0)
                context.drawString(renderer, DIGIT_STRINGS[digitNext], 0, renderer.lineHeight + 2, nextColour);
            context.pose().popPose();
        }

        private static float fastPow(float base, int exp) {
            float result = 1.0f;
            while (exp > 0) {
                if ((exp & 1) == 1)
                    result *= base;
                base *= base;
                exp >>= 1;
            }
            return result;
        }

        public void setTarget(float target) {
            this.target = target;
        }
    }
}
