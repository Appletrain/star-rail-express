// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina;

import com.mojang.blaze3d.systems.RenderSystem;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class StaminaSplitStyleRenderer {
    private static float chargeDisplayValue = 0f;
    public static StaminaBarRenderer view = new StaminaBarRenderer();
    public static float offsetDelta = 0f;
    private static final ResourceLocation STAMINA_ICON = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_icon");
    private static final int BAR_WIDTH = 120;
    private static final int ICON_SIZE = 9;
    private static final int ICON_GAP = 5;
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
            } else if (itemChargeProvider.getPercent() < 1.0f) {
                knifeFullyCharged = false;
            }
            itemPercent = itemChargeProvider.getPercent();
        }
        if (staminaProvider != null) {
            staminaPercent = staminaProvider.getPercent();
        }
        if (Math.abs(view.getTarget() - staminaPercent) > 0.1f) {
            offsetDelta = staminaPercent > view.getTarget() ? .6f : -.6f;
        }
        offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);
        view.setTarget(staminaPercent);

        boolean staminaExhausted = StaminaExhaustionRules.isSprintBlockedByExhaustion(player);
        int colour = staminaExhausted
                ? TrainHudChrome.STATE_DANGER
                : (staminaPercent < StaminaExhaustionRules.EXHAUSTION_RECOVERY_RATIO
                        ? TrainHudChrome.STATE_WARN
                        : (staminaPercent < 0.6f ? TrainHudChrome.STATE_WARN : TrainHudChrome.activeBrass()));
        if (staminaPercent >= 0) {
            context.pose().pushPose();
            context.pose().translate(context.guiWidth() / 2f, context.guiHeight() - 35, 0);
            view.renderStamina(context, colour, delta, staminaExhausted);
            context.pose().popPose();
        }
        if (isChargingWeapon) {
            context.pose().pushPose();
            context.pose().translate(context.guiWidth() / 2f, context.guiHeight() / 2 + 10, 0);
            int chargeColour = itemPercent < 0.2f
                    ? TrainHudChrome.activeBrass()
                    : (itemPercent < 0.6f ? TrainHudChrome.STATE_WARN : TrainHudChrome.STATE_DANGER);
            float easedPercent = easeInCharge(itemPercent);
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
                view.renderItemCharge(context, getFlashColor(), displayValue);
            } else {
                view.renderItemCharge(context, chargeColour, displayValue);
            }
            context.pose().popPose();
        }
        if (staminaPercent >= 0) {
            int barCenterY = context.guiHeight() - 35;
            int iconX = context.guiWidth() / 2 - BAR_WIDTH / 2 - ICON_SIZE - ICON_GAP;
            int iconY = barCenterY - ICON_SIZE / 2;
            TrainHudChrome.drawChamferPlaque(context, iconX - 1, iconY - 1, ICON_SIZE + 2, ICON_SIZE + 2,
                    TrainHudChrome.activeSurfaceSubTop(), TrainHudChrome.activeSurfaceSubBottom(),
                    staminaExhausted ? TrainHudChrome.STATE_DANGER : TrainHudChrome.activeBrassDark(), 0);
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

        public void renderStamina(@NotNull GuiGraphics context, int colour, float delta) {
            renderStamina(context, colour, delta, false);
        }

        public void renderStamina(@NotNull GuiGraphics context, int colour, float delta, boolean exhausted) {
            float value = SleeperModalChrome.isLowMotion()
                    ? this.target
                    : Mth.lerp(delta, this.lastValue, this.currentValue);
            int halfWidth = BAR_WIDTH / 2;
            int borderCol = exhausted ? TrainHudChrome.STATE_DANGER : TrainHudChrome.activeBrassDim();
            context.fill(-halfWidth - 1, -2, halfWidth + 1, 2, borderCol);
            context.fill(-halfWidth, -1, halfWidth, 1, TrainHudChrome.GROOVE_BG);
            int tick20W = Math.round(BAR_WIDTH * StaminaExhaustionRules.EXHAUSTION_RECOVERY_RATIO);
            if (exhausted) {
                context.fill(-halfWidth, -1, -halfWidth + tick20W, 1, TrainHudChrome.withFixedAlpha(TrainHudChrome.STATE_DANGER_BG, 0xB0));
            }
            int currentWidth = Math.round(BAR_WIDTH * Mth.clamp(value, 0f, 1f));
            if (currentWidth > 0) {
                context.fill(-halfWidth, -1, -halfWidth + currentWidth, 1, colour);
            }
            if (exhausted && currentWidth < tick20W) {
                context.fill(-halfWidth + tick20W, -2, -halfWidth + tick20W + 1, 2, TrainHudChrome.STATE_DANGER_TEXT);
            }
        }

        public void renderItemCharge(@NotNull GuiGraphics context, int colour, float value) {
            RenderSystem.enableBlend();
            int barWidth = 42;
            int barHeight = 5;
            int halfWidth = barWidth / 2;
            context.fill(-halfWidth - 1, -barHeight / 2 - 1, halfWidth + 1, barHeight / 2 + 1,
                    TrainHudChrome.activeBrassDim());
            context.fill(-halfWidth, -barHeight / 2, halfWidth, barHeight / 2, TrainHudChrome.GROOVE_BG);
            int currentWidth = Math.round(barWidth * Mth.clamp(value, 0f, 1f));
            if (currentWidth > 0) {
                context.fill(-halfWidth, -barHeight / 2, -halfWidth + currentWidth, barHeight / 2,
                        TrainHudChrome.withFixedAlpha(colour, 0xE6));
            }
            RenderSystem.disableBlend();
        }

        public float getTarget() {
            return this.target;
        }
    }
}
