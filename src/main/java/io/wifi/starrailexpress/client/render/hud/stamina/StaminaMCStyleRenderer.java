// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.RedScreenRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.StaminaIconRenderer;
import io.wifi.starrailexpress.util.ProgressProvider;
import io.wifi.starrailexpress.util.StaminaExhaustionRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class StaminaMCStyleRenderer {
    private static float chargeDisplayValue = 0f;
    public static ChargeBarRenderer view = new ChargeBarRenderer();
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
        if (staminaPercent >= 0) {
            boolean staminaExhausted = StaminaExhaustionRules.isSprintBlockedByExhaustion(player);
            StaminaIconRenderer.update(staminaPercent);
            int heartX = context.guiWidth() / 2 - 91;
            int heartY = context.guiHeight() - 36;
            context.pose().pushPose();
            context.pose().translate(heartX, heartY, 0);
            StaminaIconRenderer.render(context, staminaPercent, staminaExhausted);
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
        final int ICON_SIZE = 9;
        private static final ResourceLocation STAMINA_EMPTY = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_empty_icon");
        private static final ResourceLocation STAMINA_1 = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_1_icon");
        private static final ResourceLocation STAMINA_2 = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_2_icon");
        private static final ResourceLocation STAMINA_3 = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_3_icon");
        private static final ResourceLocation STAMINA_4 = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_4_icon");
        private static final ResourceLocation STAMINA_5 = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_5_icon");
        private static final ResourceLocation STAMINA_FULL = ResourceLocation.fromNamespaceAndPath("noellesroles", "stamina/stamina_mc_icon");
        private float target;
        private float currentValue;
        private float lastValue;

        public void setTarget(float target) {
            this.target = Mth.clamp(target, 0f, 1f);
        }

        public void update() {
            this.lastValue = this.currentValue;
            this.currentValue = Mth.lerp(0.15f, this.currentValue, this.target);
            if (Math.abs(this.currentValue - this.target) < 0.01f) {
                this.currentValue = this.target;
            }
        }

        public void render(@NotNull GuiGraphics context, int colour, float delta) {
            float value = Mth.lerp(delta, this.lastValue, this.currentValue);
            renderBar(context, value);
        }

        public void renderWithoutSmoothing(@NotNull GuiGraphics context, int colour, float value) {
            renderBar(context, value);
        }

        private void renderBar(@NotNull GuiGraphics context, float value) {
            int level = Mth.clamp(Math.round(value * 6), 0, 6);
            ResourceLocation icon = switch (level) {
                case 0 -> STAMINA_EMPTY;
                case 1 -> STAMINA_1;
                case 2 -> STAMINA_2;
                case 3 -> STAMINA_3;
                case 4 -> STAMINA_4;
                case 5 -> STAMINA_5;
                default -> STAMINA_FULL;
            };
            int halfSize = ICON_SIZE / 2;
            context.blitSprite(icon, -halfSize, -halfSize, ICON_SIZE, ICON_SIZE);
        }

        public float getTarget() {
            return this.target;
        }
    }

    public static class ChargeBarRenderer {
        public void renderItemCharge(@NotNull GuiGraphics context, int colour, float value) {
            RenderSystem.enableBlend();
            int barWidth = 42;
            int barHeight = 5;
            int halfWidth = barWidth / 2;
            int borderCol = TrainHudChrome.activeBrassDim();
            context.fill(-halfWidth - 1, -barHeight / 2 - 1, halfWidth + 1, barHeight / 2 + 1, borderCol);
            context.fill(-halfWidth, -barHeight / 2, halfWidth, barHeight / 2, TrainHudChrome.GROOVE_BG);
            int currentWidth = Math.round(barWidth * Mth.clamp(value, 0f, 1f));
            if (currentWidth > 0) {
                context.fill(-halfWidth, -barHeight / 2, -halfWidth + currentWidth, barHeight / 2,
                        TrainHudChrome.withFixedAlpha(colour, 0xE6));
            }
            RenderSystem.disableBlend();
        }
    }

    public static void tick() {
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
