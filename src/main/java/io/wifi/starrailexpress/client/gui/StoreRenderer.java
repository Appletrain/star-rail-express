// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;

public class StoreRenderer {
    public static MoneyNumberRenderer view = new MoneyNumberRenderer(TrainHudChrome.SHARED_COIN_BALANCE);
    public static float offsetDelta = 0f;

    public static void renderHud(Font renderer, @NotNull LocalPlayer player, @NotNull GuiGraphics context, float delta) {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        boolean gameRunning = gameWorldComponent.isRunning();
        SRERole role = gameWorldComponent.getRole(player);
        if (role == null && !gameRunning) {
            return;
        }
        boolean showCoin = role != null && role.canSeeCoin();
        int balance = showCoin ? SREPlayerShopComponent.KEY.get(player).balance : 0;
        if (showCoin && view.getTarget() != balance) {
            offsetDelta = balance > view.getTarget() ? .6f : -.6f;
            view.setTarget(balance);
        }
        offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);
        String modeHeader = gameRunning ? TrainHudChrome.resolveActiveMatchHeader(gameWorldComponent) : null;
        TrainHudChrome.renderInventoryTopRightPlaque(renderer, player, context, modeHeader, view.model(), showCoin, balance, delta);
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

        public void render(Font renderer, @NotNull GuiGraphics context, int x, int y, int colour, float delta) {
            int iconW = renderer.width("\uE781");
            this.model.renderReal(renderer, context, x + iconW, y, colour, TrainHudChrome.BRASS, delta);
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

        public void render(@NotNull Font renderer, @NotNull GuiGraphics context, int colour, float delta) {
            this.delegate.renderReal(renderer, context, 0, 0, colour, delta);
        }

        public void setTarget(float target) {
            this.delegate.setTarget(target);
        }
    }
}
