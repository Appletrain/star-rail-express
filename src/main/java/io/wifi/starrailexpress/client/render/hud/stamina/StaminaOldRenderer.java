// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.RedScreenRenderer;
import io.wifi.starrailexpress.util.ProgressProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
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
            } else if (itemChargeProvider.getPercent() < 1.0f) { knifeFullyCharged = false; }
            staminaPercent = itemChargeProvider.getPercent();
        } else {
            if (staminaProvider != null) { staminaPercent = staminaProvider.getPercent(); }
        }
        if (staminaPercent < 0)
            return;
        if (Math.abs(view.getTarget() - staminaPercent) > 0.1f) {
            offsetDelta = staminaPercent > view.getTarget() ? .6f : -.6f;
        }
        offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);
        view.setTarget(staminaPercent);
        int colour = new java.awt.Color(53, 188, 122).getRGB();
        if (isChargingWeapon) {
            if (staminaPercent < 0.2f) {
                colour = new java.awt.Color(53, 188, 122).getRGB();
            } else if (staminaPercent < 0.6f) {
                colour = Mth.color(1f, 0.85f, 0.1f) | 0xFF000000;
            } else { colour = Mth.color(1f, 0.2f, 0.2f) | 0xFF000000; }
        } else {
            if (staminaPercent < 0.2f) {
                colour = Mth.color(1f, 0.2f, 0.2f) | 0xFF000000;
            } else if (staminaPercent < 0.6f) { colour = Mth.color(1f, 0.85f, 0.1f) | 0xFF000000; }
        }
        context.pose().pushPose();
        context.pose().translate(context.guiWidth() / 2f, context.guiHeight() - 35, 0);
        if (isChargingWeapon) {
            float easedPercent = easeInCharge(staminaPercent);
            float displayValue;
            if (SREClientConfig.instance().disableStaminaBarSmoothing) {
                displayValue = easedPercent;
                chargeDisplayValue = easedPercent;
            } else {
                float lerpFactor = Mth.clamp(delta * 0.5f, 0f, 1f);
                chargeDisplayValue = Mth.lerp(lerpFactor, chargeDisplayValue, easedPercent);
                if (Math.abs(chargeDisplayValue - easedPercent) < 0.005f) { chargeDisplayValue = easedPercent; }
                displayValue = chargeDisplayValue;
            }
            if (ChargeableItemRegistry.hasSpecialVisualEffects(mainHandStack, player) && knifeFullyCharged && isFlashActive()) {
                int flashColour = getFlashColor();
                view.renderWithoutSmoothing(context, flashColour, displayValue);
            } else { view.renderWithoutSmoothing(context, colour, displayValue); }
        } else { view.render(context, colour, delta); }
        context.pose().popPose();
    }
    private static float easeInCharge(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t;
    }
    private static boolean isFlashActive() {
        if (flashStartTime == 0L) { return false; }
        long currentTime = System.currentTimeMillis();
        return (currentTime - flashStartTime) < FLASH_DURATION_MS;
    }
    private static int getFlashColor() {
        if (flashStartTime == 0L) { return 0xFFFFFFFF; }
        long currentTime = System.currentTimeMillis();
        long elapsed = currentTime - flashStartTime;
        long cycleDuration = 100L;
        long cyclePosition = elapsed % cycleDuration;
        return (cyclePosition < cycleDuration / 2) ? 0xFFFF0000 : 0xFFFFFFFF;
    }
    public static class StaminaBarRenderer {
        private float target;
        private float currentValue;
        private float lastValue;
        public void setTarget(float target) { this.target = Mth.clamp(target, 0f, 1f); }
        public void update() {
            this.lastValue = this.currentValue;
            this.currentValue = Mth.lerp(0.15f, this.currentValue, this.target);
            if (Math.abs(this.currentValue - this.target) < 0.01f) { this.currentValue = this.target; }
        }
        public void render(@NotNull GuiGraphics context, int colour, float delta) {
            float value = Mth.lerp(delta, this.lastValue, this.currentValue);
            int barWidth = 120;
            int barHeight = 2;
            int halfWidth = barWidth / 2;
            int backgroundColor = 0x66000000;
            context.fill(-halfWidth, -barHeight / 2, halfWidth, barHeight / 2, backgroundColor);
            int currentWidth = Math.round(barWidth * value);
            if (currentWidth > 0) { context.fill(-currentWidth / 2, -barHeight / 2, currentWidth / 2, barHeight / 2, colour); }
        }
        public void renderWithoutSmoothing(@NotNull GuiGraphics context, int colour, float value) {
            int barWidth = 120;
            int barHeight = 2;
            int halfWidth = barWidth / 2;
            int backgroundColor = 0x66000000;
            context.fill(-halfWidth, -barHeight / 2, halfWidth, barHeight / 2, backgroundColor);
            int currentWidth = Math.round(barWidth * value);
            if (currentWidth > 0) { context.fill(-currentWidth / 2, -barHeight / 2, currentWidth / 2, barHeight / 2, colour); }
        }
        public float getTarget() { return this.target; }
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
