// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.SREMonitorWorldComponent;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.content.block_entity.CameraBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
public class SecurityCameraHUD {
    private static final int HUD_WIDTH = 160;
    private static long lastBlinkSwitchTime = System.currentTimeMillis();
    private static boolean shouldBlink = false;
    public static void render(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        if (!SecurityMonitorBlock.isInSecurityMode() || !SREClientConfig.instance().enableSecurityCameraHUD) { return; }
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null) { return; }
        BlockPos cameraPos = SecurityMonitorBlock.getCurrentCameraPos();
        boolean isBroken = false;
        if (SREMonitorWorldComponent.KEY.get(minecraft.level).isBroken()) {
            renderRawColorBackground(guiGraphics, screenWidth, screenHeight, java.awt.Color.BLACK.getRGB());
            isBroken = true;
        } else {
            if (cameraPos == null)
                isBroken = true;
            if (!isBroken) {
                if (minecraft.level.getBlockEntity(cameraPos) instanceof CameraBlockEntity cbe) {
                    if (cbe.isBroken()) { isBroken = true; }
                }
            }
            if (isBroken) { renderRawColorBackground(guiGraphics, screenWidth, screenHeight, java.awt.Color.BLACK.getRGB()); }
        }
        updateBlinkEffect();
        renderCameraInfo(guiGraphics, screenWidth, screenHeight);
        renderExitHint(guiGraphics, screenWidth, screenHeight);
        renderStatusIndicator(guiGraphics, screenWidth, screenHeight, isBroken);
    }
    private static void renderRawColorBackground(GuiGraphics guiGraphics, int screenWidth, int screenHeight, int color) {
        guiGraphics.fill(0, 0, screenWidth, screenHeight, color);
    }
    private static void renderCameraInfo(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        BlockPos cameraPos = SecurityMonitorBlock.getCurrentCameraPos();
        if (cameraPos == null) { return; }
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        String cameraInfo = "CAM: X=" + cameraPos.getX() + " Y=" + cameraPos.getY() + " Z=" + cameraPos.getZ();
        int textWidth = font.width(cameraInfo);
        int x = (screenWidth - textWidth) / 2;
        int y = 18;
        guiGraphics.drawString(font, Component.literal(cameraInfo).withStyle(ChatFormatting.GOLD), x, y, 0xFFFFFFFF, false);
        renderCameraIcon(guiGraphics, screenWidth / 2 + HUD_WIDTH / 2 - 15, 15);
    }
    private static void renderCameraIcon(GuiGraphics guiGraphics, int x, int y) {
        guiGraphics.fill(x, y, x + 10, y + 6, 0xFF00FF00);
        guiGraphics.fill(x + 10, y + 1, x + 14, y + 5, 0xFF008800);
        guiGraphics.fill(x + 14, y + 2, x + 16, y + 4, shouldBlink ? 0xFFFF0000 : 0xFF00FF00);
    }
    private static void renderExitHint(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        MutableComponent exitHint = Component.translatable("screen.starrailexpress.security_monitor.exit",
                Component.keybind("key.sneak"));
        int textWidth = font.width(exitHint);
        int x = (screenWidth - textWidth) / 2;
        int y = screenHeight - 36;
        guiGraphics.drawString(font, exitHint.withStyle(ChatFormatting.GRAY), x, y, 0xFFFFFFFF, true);
    }
    public static void renderCameraFeed(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        if (!SecurityMonitorBlock.isInSecurityMode() || !SREClientConfig.instance().enableSecurityCameraHUD) { return; }
        int feedWidth = screenWidth / 4;
        int feedHeight = screenHeight / 4;
        int x = 10;
        int y = 10;
        int borderColor = shouldBlink ? 0xFFFF0000 : 0xFF00FF00;
        guiGraphics.fill(x, y, x + feedWidth, y + 2, borderColor);
        guiGraphics.fill(x, y, x + 2, y + feedHeight, borderColor);
        guiGraphics.fill(x, y + feedHeight - 2, x + feedWidth, y + feedHeight, borderColor);
        guiGraphics.fill(x + feedWidth - 2, y, x + feedWidth, y + feedHeight, borderColor);
        guiGraphics.fill(x + 2, y + 2, x + feedWidth - 2, y + feedHeight - 2, 0xFF111111);
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        String feedTitle = "SECURITY MONITOR";
        int titleWidth = font.width(feedTitle);
        int titleX = x + (feedWidth - titleWidth) / 2;
        int titleY = y + 8;
        guiGraphics.drawString(font, Component.literal(feedTitle).withStyle(ChatFormatting.GREEN), titleX, titleY,
                0xFFFFFFFF, false);
        String camId = "UNKNOWN";
        if (SecurityMonitorBlock.lastCameraId >= 0) { camId = String.valueOf(SecurityMonitorBlock.lastCameraId + 1); }
        String camNumber = "CAM " + camId;
        int numberWidth = font.width(camNumber);
        int numberX = x + (feedWidth - numberWidth) / 2;
        int numberY = y + 20;
        guiGraphics.drawString(font, Component.literal(camNumber).withStyle(ChatFormatting.AQUA), numberX, numberY,
                0xFFFFFFFF, false);
        String timeString = getCurrentTimeString();
        int timeWidth = font.width(timeString);
        int timeX = x + (feedWidth - timeWidth) / 2;
        int timeY = y + feedHeight - 15;
        guiGraphics.drawString(font, Component.literal(timeString).withStyle(ChatFormatting.GRAY), timeX, timeY,
                0xFFFFFFFF, false);
    }
    private static void renderStatusIndicator(GuiGraphics guiGraphics, int screenWidth, int screenHeight, boolean isBroken) {
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        String status = isBroken ? "BROKEN" : "STREAMING";
        int y = 35;
        Component indicatorTag = Component.literal(status).withStyle(isBroken ? ChatFormatting.RED : ChatFormatting.GREEN);
        int textWidth = font.width(indicatorTag);
        int x = (screenWidth - textWidth) / 2;
        guiGraphics.fill(x - 5, y - 2, x + textWidth + 5, y + font.lineHeight + 2, 0x88000000);
        guiGraphics.drawString(font, indicatorTag, x, y, 0xFFFFFFFF, false);
    }
    private static String getCurrentTimeString() {
        long gameTime = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0;
        long seconds = (gameTime / 20) % 60;
        long minutes = (gameTime / (20 * 60)) % 60;
        long hours = (gameTime / (20 * 60 * 60)) % 24;
        return String.format("%02d:%02d:%02d", (int) hours, (int) minutes, (int) seconds);
    }
    private static void updateBlinkEffect() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastBlinkSwitchTime > 500) {
            shouldBlink = !shouldBlink;
            lastBlinkSwitchTime = currentTime;
        }
    }
    public static void onCameraSwitch() {
        lastBlinkSwitchTime = System.currentTimeMillis();
        shouldBlink = true;
    }
}
