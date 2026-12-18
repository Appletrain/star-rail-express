// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;

public class HudStoreRenderer {
    public static MoneyNumberRenderer view = new MoneyNumberRenderer(TrainHudChrome.SHARED_COIN_BALANCE);
    public static float offsetDelta = 0f;

    public static void renderHud(Font renderer, @NotNull LocalPlayer player, @NotNull FakeGuiGraphics context, float delta) {
        if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.COINS)) return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        SRERole role = gameWorldComponent.getRole(player);
        if (role == null) {
            TrainHudChrome.clearStagedHudBalance();
            TrainHudChrome.topRightMoneyBottomY = 6;
            return;
        }
        boolean showCoin = role.canSeeCoin();
        int balance = showCoin ? TrainHudChrome.walletBalance(player) : 0;
        if (showCoin && view.getTarget() != balance) {
            offsetDelta = balance > view.getTarget() ? .6f : -.6f;
            view.setTarget(balance);
        }
        offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);
        TrainHudChrome.stageTopRightHudBalance(player, view.model(), showCoin, balance, delta);
    }

    public static void tick() {
        view.model().tickOncePerClientTick();
    }

    public static class MoneyNumberRenderer {
        private final TrainHudChrome.RollingBalanceModel model;

        public MoneyNumberRenderer() {
            this(new TrainHudChrome.RollingBalanceModel());
        }

        MoneyNumberRenderer(TrainHudChrome.RollingBalanceModel model) {
            this.model = model;
        }

        TrainHudChrome.RollingBalanceModel model() {
            return this.model;
        }

        public void setTarget(float target) {
            this.model.setTarget(target);
        }

        public void update() {
            this.model.update();
        }

        public void render(Font renderer, @NotNull FakeGuiGraphics context, int x, int y, int colour, float delta) {
            int iconW = renderer.width("\uE781");
            this.model.renderFake(renderer, context, x + iconW, y, colour, TrainHudChrome.BRASS, delta);
        }

        public float getTarget() {
            return this.model.getTarget();
        }

        public int getWidth(Font renderer) {
            return this.model.getWidth(renderer);
        }
    }

    public static class ScrollingDigit {
        private final TrainHudChrome.DigitRoller delegate;

        public ScrollingDigit(boolean force) {
            this.delegate = new TrainHudChrome.DigitRoller(force);
        }

        public void update() {
            this.delegate.update();
        }

        public void render(@NotNull Font renderer, @NotNull FakeGuiGraphics context, int colour, float delta) {
            this.delegate.renderFake(renderer, context, 0, 0, colour, delta);
        }

        public void setTarget(float target) {
            this.delegate.setTarget(target);
        }
    }
}
