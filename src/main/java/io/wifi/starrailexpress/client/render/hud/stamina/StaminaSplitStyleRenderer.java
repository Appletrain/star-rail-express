// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.NotNull;
import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.RedScreenRenderer;
import io.wifi.starrailexpress.util.ProgressProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
public class StaminaSplitStyleRenderer {
    private static float chargeDisplayValue = 0f;
    public static StaminaBarRenderer view = new StaminaBarRenderer();
    public static float offsetDelta = 0f;
    private static final ResourceLocation STAMINA_ICON = Noellesroles.id("stamina/stamina_icon");
    private static final int BAR_WIDTH = 120;
    private static final int ICON_SIZE = 9;
    private static final int ICON_GAP = 4;
    private static final long FLASH_DURATION_MS = 250L;
    private static boolean knifeFullyCharged = false;
    private static long flashStartTime = 0L;
    public static void render(LocalPlayer player, ItemStack mainHandStack, GuiGraphics context, float delta,
            ProgressProvider staminaProvider, ProgressProvider itemChargeProvider, boolean isChargingWeapon) {
        float staminaPercent = -1;
        float itemPercent = -1;
        if (isChargingWeapon) {
            if (itemChargeProvider.getPercent() >= 1.0f && !knifeFullyCharged) {
                knifeFullyCharged = true;
                flashStartTime = System.currentTimeMillis();
                RedScreenRenderer.screenRedEffectStartTime = System.currentTimeMillis();
            } else if (itemChargeProvider.getPercent() < 1.0f) { knifeFullyCharged = false; }
            itemPercent = itemChargeProvider.getPercent();
        }
        if (staminaProvider != null) { staminaPercent = staminaProvider.getPercent(); }
        if (Math.abs(view.getTarget() - staminaPercent) > 0.1f) {
            offsetDelta = staminaPercent > view.getTarget() ? .6f : -.6f;
        }
        offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);
        view.setTarget(staminaPercent);
        int colour = new java.awt.Color(53, 188, 122).getRGB();
        if (staminaPercent < 0.2f) {
            colour = Mth.color(1f, 0.2f, 0.2f) | 0xFF000000;
        } else if (staminaPercent < 0.6f) { colour = Mth.color(1f, 0.85f, 0.1f) | 0xFF000000; }
        if (staminaPercent >= 0) {
            context.pose().pushPose();
            context.pose().translate(context.guiWidth() / 2f, context.guiHeight() - 35, 0);
            {
                view.renderStamina(context, colour, delta);
            }
            context.pose().popPose();
        }
        {
            context.pose().pushPose();
            context.pose().translate(context.guiWidth() / 2f, context.guiHeight() / 2 + 10, 0);
            int chargeColour = Mth.color(1f, 0.2f, 0.2f) | 0xFF000000;
            if (itemPercent < 0.2f) {
                chargeColour = new java.awt.Color(53, 188, 122).getRGB();
            } else if (itemPercent < 0.6f) { chargeColour = Mth.color(1f, 0.85f, 0.1f) | 0xFF000000; }
            if (isChargingWeapon) {
                float easedPercent = easeInCharge(itemPercent);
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
                if (ChargeableItemRegistry.hasSpecialVisualEffects(mainHandStack, player) && knifeFullyCharged
                        && isFlashActive()) {
                    int flashColour = getFlashColor();
                    view.renderItemCharge(context, flashColour, displayValue);
                } else { view.renderItemCharge(context, chargeColour, displayValue); }
            }
            context.pose().popPose();
        }
        if (staminaPercent >= 0) {
            int barCenterY = context.guiHeight() - 35;
            int iconX = context.guiWidth() / 2 - BAR_WIDTH / 2 - ICON_SIZE - ICON_GAP;
            int iconY = barCenterY - ICON_SIZE / 2;
            context.blitSprite(STAMINA_ICON, iconX, iconY, ICON_SIZE, ICON_SIZE);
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
        public void renderStamina(@NotNull GuiGraphics context, int colour, float delta) {
            float value = Mth.lerp(delta, this.lastValue, this.currentValue);
            int barWidth = 120;
            int barHeight = 2;
            int halfWidth = barWidth / 2;
            int backgroundColor = 0x66000000;
            context.fill(-halfWidth, -barHeight / 2, halfWidth, barHeight / 2, backgroundColor);
            int currentWidth = Math.round(barWidth * value);
            if (currentWidth > 0) {
                context.fill(-halfWidth, -barHeight / 2, -halfWidth + currentWidth, barHeight / 2, colour);
            }
        }
        private void renderOutline(GuiGraphics context, int x1, int y1, int x2, int y2, int width, int backgroundColor) {
            if (width <= 0)
                return;
            int left = Math.min(x1, x2);
            int right = Math.max(x1, x2);
            int top = Math.min(y1, y2);
            int bottom = Math.max(y1, y2);
            context.fill(left, top, right, top + width, backgroundColor);
            context.fill(left, bottom - width, right, bottom, backgroundColor);
            context.fill(left, top + width, left + width, bottom - width, backgroundColor);
            context.fill(right - width, top + width, right, bottom - width, backgroundColor);
        }
        public void renderItemCharge(@NotNull GuiGraphics context, int colour, float value) {
            RenderSystem.enableBlend();
            int barWidth = 40;
            int barHeight = 6;
            int barBorder = 2;
            int halfWidth = barWidth / 2;
            colour = colour & 0x88FFFFFF;
            int backgroundColor = 0x55000000;
            if (value <= 0) {
                renderOutline(context, -halfWidth - barBorder, -barHeight / 2 - barBorder, halfWidth + barBorder,
                        barHeight / 2 + barBorder, 1, backgroundColor);
            } else {
                context.fill(-halfWidth - barBorder, -barHeight / 2 - barBorder, halfWidth + barBorder,
                        barHeight / 2 + barBorder, backgroundColor);
            }
            int currentWidth = Math.round(barWidth * value);
            if (currentWidth > 0) {
                context.fill(-halfWidth, -barHeight / 2, -halfWidth + currentWidth, barHeight / 2, colour);
            }
            RenderSystem.disableBlend();
        }
        public float getTarget() { return this.target; }
    }
}
