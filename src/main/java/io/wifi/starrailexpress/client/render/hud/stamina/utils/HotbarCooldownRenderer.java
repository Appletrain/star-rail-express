// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.render.hud.stamina.utils;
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
            } else { cooldownText = String.format("%.0f", remainingSeconds); }
            int slotCenterX = centerX + (slot - 4) * SLOT_WIDTH;
            int textY = screenHeight - 32;
            int textWidth = font.width(cooldownText);
            int textX = slotCenterX - textWidth / 2;
            context.pose().pushPose();
            context.pose().translate(0, 0, 200);
            context.drawString(font, cooldownText, textX + 1, textY + 1, 0x80000000, false);
            context.drawString(font, cooldownText, textX, textY, 0xFFFFD700, false);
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
            if (!ItemStack.isSameItemSameComponents(lastMainHandStack, mainHandStack)) { playedCooldownSound = false; }
            if (cooldown > 0) { playedCooldownSound = false; }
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
                textColor = 0xFFFF0000;
            } else if (cooldown > 0.3f) {
                textColor = 0xFFFFA500;
            } else { textColor = 0xFF00FF00; }
            context.drawCenteredString(Minecraft.getInstance().font, cooldownText, x, y, textColor);
        }
    }
}
