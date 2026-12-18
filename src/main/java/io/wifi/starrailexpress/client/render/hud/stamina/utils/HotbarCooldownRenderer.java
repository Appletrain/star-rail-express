// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina.utils;

import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

/**
 * Hotbar slot cooldown overlay & main-hand cooldown micro-pill rendered at crisp {@code 1.0f} integer typography
 * using {@link TrainHudChrome} nocturnal brass tokens.
 */
public class HotbarCooldownRenderer {
    private static float lastCooldown = 0f;
    private static boolean playedCooldownSound = false;
    private static ItemStack lastMainHandStack;
    private static final int SLOT_WIDTH = 20;

    public static void render(GuiGraphics context, float delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        Font font = mc.font;
        ItemCooldowns cooldowns = player.getCooldowns();
        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        int centerX = screenWidth / 2;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            Item item = stack.getItem();
            if (!cooldowns.isOnCooldown(item)) {
                continue;
            }
            ItemCooldowns.CooldownInstance instance = cooldowns.cooldowns.get(item);
            if (instance == null) {
                continue;
            }
            int remainingTicks = instance.endTime - cooldowns.tickCount;
            if (remainingTicks <= 0) {
                continue;
            }
            float remainingSeconds = remainingTicks / 20.0f;
            // Compact 1.0f integer-pixel readout fitting cleanly inside an 18x18 hotbar well
            String cooldownText = remainingSeconds < 10.0f
                    ? String.format("%.1f", remainingSeconds)
                    : String.valueOf(Mth.ceil(remainingSeconds));

            int slotCenterX = centerX + (slot - 4) * SLOT_WIDTH;
            int slotCenterY = screenHeight - 11;
            int textW = font.width(cooldownText);
            int pillW = Math.min(18, textW + 4);
            int pillX = slotCenterX - pillW / 2;
            int pillY = slotCenterY - 5;

            context.pose().pushPose();
            context.pose().translate(0.0f, 0.0f, 300.0f);
            context.fill(pillX, pillY, pillX + pillW, pillY + 10, 0xCC060A14);
            context.fill(pillX, pillY, pillX + pillW, pillY + 1,
                    TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrassDim(), 0xAA));
            context.fill(pillX, pillY + 9, pillX + pillW, pillY + 10,
                    TrainHudChrome.withFixedAlpha(TrainHudChrome.activeBrassDark(), 0xBB));
            context.drawString(font, cooldownText, slotCenterX - textW / 2, slotCenterY - font.lineHeight / 2 + 1,
                    TrainHudChrome.activeBrassHi(), true);
            context.pose().popPose();
        }
    }

    public static void renderMainHandCooldown(GuiGraphics context, LocalPlayer player, float delta) {
        if (lastMainHandStack == null) lastMainHandStack = ItemStack.EMPTY;
        ItemStack mainHandStack = player.getMainHandItem();
        ItemCooldowns cooldowns = player.getCooldowns();
        float cooldown = cooldowns.getCooldownPercent(mainHandStack.getItem(), delta);
        if (lastCooldown > 0 && cooldown == 0 && !playedCooldownSound
                && ItemStack.isSameItemSameComponents(lastMainHandStack, mainHandStack)) {
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f, 1.0f));
            playedCooldownSound = true;
        } else if (cooldown > 0 || !ItemStack.isSameItemSameComponents(lastMainHandStack, mainHandStack)) {
            if (!ItemStack.isSameItemSameComponents(lastMainHandStack, mainHandStack)) {
                playedCooldownSound = false;
            }
            if (cooldown > 0) {
                playedCooldownSound = false;
            }
        }
        lastCooldown = cooldown;
        lastMainHandStack = mainHandStack.copy();
        if (cooldown > 0) {
            Font font = Minecraft.getInstance().font;
            int centerX = context.guiWidth() / 2;
            int y = context.guiHeight() - 56;
            String cooldownText = String.format("%d%%", Math.round(cooldown * 100.0f));
            int textColor = cooldown > 0.7f
                    ? TrainHudChrome.STATE_DANGER_TEXT
                    : (cooldown > 0.3f ? TrainHudChrome.STATE_WARN : TrainHudChrome.STATE_SAFE);
            int pillW = Math.max(28, font.width(cooldownText) + 10);
            int pillH = 13;
            int pillX = centerX - pillW / 2;
            TrainHudChrome.drawChamferPlaque(context, pillX, y, pillW, pillH,
                    TrainHudChrome.activeSurfaceSubTop(), TrainHudChrome.activeSurfaceSubBottom(),
                    TrainHudChrome.activeBrassDim(), 0);
            context.drawString(font, cooldownText, centerX - font.width(cooldownText) / 2, y + 3, textColor, true);
        }
    }
}
