// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina.utils;

import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

public class HotbarCooldownRenderer {
    private static float lastCooldown = 0f;
    private static boolean playedCooldownSound = false;
    private static ItemStack lastMainHandStack = ItemStack.EMPTY;
    private static final int SLOT_WIDTH = 20;

    public static void render(GuiGraphics context, float delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;
        Font font = mc.font;
        ItemCooldowns cooldowns = player.getCooldowns();
        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        int centerX = screenWidth / 2;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty()) continue;
            Item item = stack.getItem();
            if (!cooldowns.isOnCooldown(item)) continue;
            ItemCooldowns.CooldownInstance instance = cooldowns.cooldowns.get(item);
            if (instance == null) continue;
            int remainingTicks = instance.endTime - cooldowns.tickCount;
            if (remainingTicks <= 0) continue;
            float remainingSeconds = remainingTicks / 20.0f;
            String cooldownText;
            if (remainingSeconds < 10.0f) {
                cooldownText = String.format("%.1f", remainingSeconds);
            } else {
                cooldownText = String.format("%.0f", remainingSeconds);
            }
            int slotCenterX = centerX + (slot - 4) * SLOT_WIDTH;
            float scale = 0.75f;
            float scaledW = font.width(cooldownText) * scale;
            float scaledH = font.lineHeight * scale;
            int pillHalfW = Math.round(scaledW / 2.0f) + 2;
            int slotCenterY = screenHeight - 11;

            context.pose().pushPose();
            context.pose().translate(0.0f, 0.0f, 300.0f);
            context.fill(
                    slotCenterX - pillHalfW,
                    slotCenterY - 4,
                    slotCenterX + pillHalfW,
                    slotCenterY + 4,
                    0xB0080D1A
            );
            context.pose().translate(slotCenterX - scaledW / 2.0f, slotCenterY - scaledH / 2.0f + 0.5f, 0.0f);
            context.pose().scale(scale, scale, 1.0f);
            context.drawString(font, cooldownText, 0, 0, TrainHudChrome.BRASS_HI, true);
            context.pose().popPose();
        }
    }

    public static void renderMainHandCooldown(GuiGraphics context, LocalPlayer player, float delta) {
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
            int screenWidth = context.guiWidth();
            int screenHeight = context.guiHeight();
            int x = screenWidth / 2;
            int y = screenHeight - 48;
            String cooldownText = String.format("%d%%", (int) (cooldown * 100));
            int textColor;
            if (cooldown > 0.7f) {
                textColor = TrainHudChrome.STATE_DANGER;
            } else if (cooldown > 0.3f) {
                textColor = TrainHudChrome.STATE_WARN;
            } else {
                textColor = TrainHudChrome.STATE_SAFE;
            }
            context.drawCenteredString(Minecraft.getInstance().font, cooldownText, x, y, textColor);
        }
    }
}
