// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.RedScreenRenderer;
import io.wifi.starrailexpress.util.ProgressProvider;
import io.wifi.starrailexpress.util.StaminaExhaustionRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class StaminaOldRenderer {
    private static float chargeDisplayValue = 0f;
    public static StaminaBarRenderer view = new StaminaBarRenderer();
    public static float offsetDelta = 0f;
    private static final long FLASH_DURATION_MS = 250L;
    private static boolean knifeFullyCharged = false;
    private static long flashStartTime = 0L;

    public static void render(LocalPlayer player, ItemStack mainHandStack, GuiGraphics context, float delta,
                              ProgressProvider staminaProvider, ProgressProvider itemChargeProvider, boolean isChargingWeapon) {
        float staminaPercent = -1;
        if (isChargingWeapon) {
            if (itemChargeProvider.getPercent() >= 1.0f && !knifeFullyCharged) {
                knifeFullyCharged = true;
                flashStartTime = System.currentTimeMillis();
                RedScreenRenderer.screenRedEffectStartTime = System.currentTimeMillis();
            } else if (itemChargeProvider.getPercent() < 1.0f) {
                knifeFullyCharged = false;
            }
            staminaPercent = itemChargeProvider.getPercent();
        } else if (staminaProvider != null) {
            staminaPercent = staminaProvider.getPercent();
        }
        if (staminaPercent < 0) {
            return;
        }
        if (Math.abs(view.getTarget() - staminaPercent) > 0.1f) {
            offsetDelta = staminaPercent > view.getTarget() ? .6f : -.6f;
        }
        offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);
        view.setTarget(staminaPercent);

        boolean staminaExhausted = !isChargingWeapon && StaminaExhaustionRules.isSprintBlockedByExhaustion(player);
        int colour = resolveBarColor(staminaPercent, isChargingWeapon, staminaExhausted);
        context.pose().pushPose();
        context.pose().translate(context.guiWidth() / 2f, context.guiHeight() - 35, 0);
        if (isChargingWeapon) {
            float easedPercent = easeInCharge(staminaPercent);
            float displayValue;
            if (SREClientConfig.instance().disableStaminaBarSmoothing || SleeperModalChrome.isLowMotion()) {
                displayValue = easedPercent;
                chargeDisplayValue = easedPercent;
            } else {
                float lerpFactor = Mth.clamp(delta * 0.5f, 0f, 1f);
                chargeDisplayValue = Mth.lerp(lerpFactor, chargeDisplayValue, easedPercent);
                if (Math.abs(chargeDisplayValue - easedPercent) < 0.005f) {
                    chargeDisplayValue = easedPercent;
                }
                displayValue = chargeDisplayValue;
            }
            if (!SleeperModalChrome.isLowMotion()
                    && ChargeableItemRegistry.hasSpecialVisualEffects(mainHandStack, player)
                    && knifeFullyCharged && isFlashActive()) {
                view.renderWithoutSmoothing(context, getFlashColor(), displayValue);
            } else {
                view.renderWithoutSmoothing(context, colour, displayValue);
            }
        } else {
            view.render(context, colour, delta);
        }
        context.pose().popPose();
    }

    private static int resolveBarColor(float ratio, boolean isChargingWeapon, boolean staminaExhausted) {
        if (isChargingWeapon) {
            if (ratio < 0.2f) {
                return TrainHudChrome.activeBrass();
            }
            if (ratio < 0.6f) {
                return TrainHudChrome.STATE_WARN;
            }
            return TrainHudChrome.STATE_DANGER;
        }
        if (staminaExhausted) {
            return TrainHudChrome.STATE_DANGER;
        }
        if (ratio < 0.6f) {
            return TrainHudChrome.STATE_WARN;
        }
        return TrainHudChrome.activeBrass();
    }

    private static float easeInCharge(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t;
    }

    private static boolean isFlashActive() {
        return flashStartTime != 0L && (System.currentTimeMillis() - flashStartTime) < FLASH_DURATION_MS;
    }

    private static int getFlashColor() {
        if (flashStartTime == 0L) {
            return TrainHudChrome.activeBrassHi();
        }
        long elapsed = System.currentTimeMillis() - flashStartTime;
        return ((elapsed % 120L) < 60L) ? TrainHudChrome.STATE_DANGER : TrainHudChrome.activeBrassHi();
    }

    public static class StaminaBarRenderer {
        private float target;
        private float currentValue;
        private float lastValue;

        public void setTarget(float target) {
            this.target = Mth.clamp(target, 0f, 1f);
            if (SleeperModalChrome.isLowMotion()) {
                this.currentValue = this.target;
                this.lastValue = this.target;
            }
        }

        public void update() {
            if (SleeperModalChrome.isLowMotion()) {
                this.currentValue = this.target;
                this.lastValue = this.target;
                return;
            }
            this.lastValue = this.currentValue;
            this.currentValue = Mth.lerp(0.15f, this.currentValue, this.target);
            if (Math.abs(this.currentValue - this.target) < 0.01f) {
                this.currentValue = this.target;
            }
        }

        public void render(@NotNull GuiGraphics context, int colour, float delta) {
            float value = SleeperModalChrome.isLowMotion()
                    ? this.target
                    : Mth.lerp(delta, this.lastValue, this.currentValue);
            renderWithoutSmoothing(context, colour, value);
        }

        public void renderWithoutSmoothing(@NotNull GuiGraphics context, int colour, float value) {
            int barWidth = 120;
            int halfWidth = barWidth / 2;
            int borderCol = TrainHudChrome.activeBrassDim();
            context.fill(-halfWidth - 1, -2, halfWidth + 1, 2, borderCol);
            context.fill(-halfWidth, -1, halfWidth, 1, TrainHudChrome.GROOVE_BG);
            int currentWidth = Math.round(barWidth * Mth.clamp(value, 0f, 1f));
            if (currentWidth > 0) {
                context.fill(-currentWidth / 2, -1, currentWidth / 2, 1, colour);
            }
        }

        public float getTarget() {
            return this.target;
        }
    }

    public static void tick() {
        view.update();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            ItemStack mainHandStack = minecraft.player.getMainHandItem();
            if (!ChargeableItemRegistry.isChargeableStack(mainHandStack)) {
                knifeFullyCharged = false;
                flashStartTime = 0L;
                RedScreenRenderer.screenRedEffectStartTime = 0L;
                chargeDisplayValue = 0f;
            }
        }
    }
}
