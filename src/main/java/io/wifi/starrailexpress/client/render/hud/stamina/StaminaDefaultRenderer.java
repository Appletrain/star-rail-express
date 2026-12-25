// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.RedScreenRenderer;
import io.wifi.starrailexpress.util.ProgressProvider;
import io.wifi.starrailexpress.util.StaminaExhaustionRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class StaminaDefaultRenderer {
    private static float chargeDisplayValue = 0f;
    public static StaminaBarRenderer view = new StaminaBarRenderer();
    public static float offsetDelta = 0f;
    private static final ResourceLocation STAMINA_ICON = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_icon");
    private static final int BAR_WIDTH = 124;
    private static final long FLASH_DURATION_MS = 900L;
    private static boolean knifeFullyCharged = false;
    private static long flashStartTime = 0L;

    public static void render(LocalPlayer player, ItemStack mainHandStack, GuiGraphics context, float delta,
            ProgressProvider staminaProvider, ProgressProvider itemChargeProvider, boolean isChargingWeapon) {
        float staminaPercent = -1f;
        if (isChargingWeapon) {
            if (itemChargeProvider.getPercent() >= 1.0f && !knifeFullyCharged) {
                knifeFullyCharged = true;
                flashStartTime = System.currentTimeMillis();
                RedScreenRenderer.screenRedEffectStartTime = System.currentTimeMillis();
            } else if (itemChargeProvider.getPercent() < 1.0f) {
                knifeFullyCharged = false;
            }
            staminaPercent = itemChargeProvider.getPercent();
        } else {
            if (staminaProvider != null) {
                staminaPercent = staminaProvider.getPercent();
            }
        }
        if (staminaPercent < 0f) {
            return;
        }
        if (Math.abs(view.getTarget() - staminaPercent) > 0.1f) {
            offsetDelta = staminaPercent > view.getTarget() ? .6f : -.6f;
        }
        offsetDelta = Mth.lerp(delta / 16f, offsetDelta, 0f);
        view.setTarget(staminaPercent);

        int centerX = context.guiWidth() / 2;
        int centerY = context.guiHeight() - 35;

        if (isChargingWeapon) {
            float easedPercent = easeInCharge(staminaPercent);
            float displayValue;
            if (SREClientConfig.instance().disableStaminaBarSmoothing) {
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
            boolean hasSpecialPulse = ChargeableItemRegistry.hasSpecialVisualEffects(mainHandStack, player)
                    && knifeFullyCharged;
            float pulsePhase = hasSpecialPulse ? getSinePulsePhase() : 0.0f;
            TrainHudChrome.drawBrassStaminaGauge(
                    context, centerX, centerY, displayValue, true,
                    hasSpecialPulse, pulsePhase, STAMINA_ICON, false);
        } else {
            boolean staminaExhausted = StaminaExhaustionRules.isSprintBlockedByExhaustion(player);
            if (staminaExhausted && staminaPercent <= 0f && view.getSmoothedValue(delta) > StaminaExhaustionRules.EXHAUSTION_RECOVERY_RATIO + 0.05f) {
                view.snapTo(staminaPercent);
            }
            float displayValue = SREClientConfig.instance().disableStaminaBarSmoothing
                    ? staminaPercent
                    : view.getSmoothedValue(delta);
            TrainHudChrome.drawBrassStaminaGauge(
                    context, centerX, centerY, displayValue, false,
                    false, 0.0f, STAMINA_ICON, staminaExhausted);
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

    private static float easeInCharge(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t;
    }

    private static boolean isFlashActive() {
        if (flashStartTime == 0L) {
            return false;
        }
        long currentTime = System.currentTimeMillis();
        return (currentTime - flashStartTime) < FLASH_DURATION_MS;
    }

    /**
     * 平滑正弦脉冲相位 [0..1]：在满蓄力触发窗口（前 900ms）以高频正弦亮动提示就绪，
     * 持续按住满蓄力时转为优雅舒缓呼吸脉动，彻底取代原先刺眼的 100ms 纯红纯白硬切频闪。
     */
    private static float getSinePulsePhase() {
        if (flashStartTime == 0L) {
            return 0.0f;
        }
        long elapsed = Math.max(0L, System.currentTimeMillis() - flashStartTime);
        float periodMs = isFlashActive() ? 300.0f : 860.0f;
        float angle = ((elapsed % (long) periodMs) / periodMs) * Mth.TWO_PI;
        return 0.5f - 0.5f * Mth.cos(angle);
    }

    public static class StaminaBarRenderer {
        private float target;
        private float currentValue;
        private float lastValue;

        public void setTarget(float target) {
            this.target = Mth.clamp(target, 0f, 1f);
        }

        public void snapTo(float value) {
            float clamped = Mth.clamp(value, 0f, 1f);
            this.target = clamped;
            this.currentValue = clamped;
            this.lastValue = clamped;
        }

        public void update() {
            this.lastValue = this.currentValue;
            this.currentValue = Mth.lerp(0.15f, this.currentValue, this.target);
            if (Math.abs(this.currentValue - this.target) < 0.01f) {
                this.currentValue = this.target;
            }
        }

        public float getSmoothedValue(float delta) {
            return Mth.clamp(Mth.lerp(delta, this.lastValue, this.currentValue), 0f, 1f);
        }

        public void render(@NotNull GuiGraphics context, int colour, float delta) {
            float value = getSmoothedValue(delta);
            renderWithoutSmoothing(context, colour, value);
        }

        public void renderWithoutSmoothing(@NotNull GuiGraphics context, int colour, float value) {
            int barWidth = BAR_WIDTH - 2;
            int barHeight = 3;
            int halfWidth = barWidth / 2;
            context.fill(-halfWidth - 1, -barHeight / 2 - 1, halfWidth + 1, barHeight / 2 + 2, TrainHudChrome.BRASS_DIM);
            context.fill(-halfWidth, -barHeight / 2, halfWidth, barHeight / 2 + 1, TrainHudChrome.GROOVE_BG);
            int currentWidth = Math.round(barWidth * Mth.clamp(value, 0f, 1f));
            if (currentWidth > 0) {
                context.fill(-halfWidth, -barHeight / 2, -halfWidth + currentWidth, barHeight / 2 + 1, colour);
            }
        }

        public float getTarget() {
            return this.target;
        }
    }
}
