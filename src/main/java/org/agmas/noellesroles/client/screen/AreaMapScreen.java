// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.TaskBlockOverlayRenderer;
import org.agmas.noellesroles.client.map.AreaMapManager;
import org.agmas.noellesroles.client.map.AreaMapPointCategory;
import java.util.Map;
public class AreaMapScreen extends Screen {
    private static final int BG_TOP = 0xF018120A;
    private static final int BG_BOTTOM = 0xF0061018;
    private static final int PANEL_TOP = 0xD81A1008;
    private static final int PANEL_BOTTOM = 0xD820140A;
    private static final int BORDER = 0xFF8B6914;
    private static final int GOLD = 0xFFD4AF37;
    private static final int TEXT = 0xFFFFF4DC;
    private static final int MUTED = 0xFF9E8B6E;
    private static final float ISO_SQUASH = 0.55f;
    private static final float MIN_ZOOM = 0.5f;
    private static final float MAX_ZOOM = 14f;
    private static final int SIDE_W = 132;
    private static final int PAD = 8;
    private float zoom = 3f;
    private double panCX, panCZ;
    private float rotYaw = 0f;
    private boolean viewInited = false;
    private boolean panning = false;
    private boolean rotating = false;
    private double catScroll = 0;
    private int canvasX0, canvasY0, canvasX1, canvasY1;
    private int sideX0, sideY0, sideX1, sideY1;
    private int catListY0, catListY1;
    public AreaMapScreen() { super(Component.translatable("gui.noellesroles.area_map.title")); }
    @Override protected void init() {
        super.init();
        sideX1 = width - PAD;
        sideX0 = sideX1 - SIDE_W;
        sideY0 = 28;
        sideY1 = height - PAD;
        canvasX0 = PAD;
        canvasY0 = 28;
        canvasX1 = sideX0 - PAD;
        canvasY1 = height - PAD;
        catListY0 = sideY0 + 66;
        catListY1 = sideY1 - 6;
        if (!viewInited && AreaMapManager.hasData()) {
            recenter();
            zoom = fitZoom();
            viewInited = true;
        }
    }
    private float fitZoom() {
        int nx = Math.max(1, AreaMapManager.getSizeX());
        int nz = Math.max(1, AreaMapManager.getSizeZ());
        float fit = Math.min((canvasX1 - canvasX0 - 20) / (float) nx, (canvasY1 - canvasY0 - 20) / (float) nz);
        return Mth.clamp(fit, MIN_ZOOM, MAX_ZOOM);
    }
    private void recenter() {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            panCX = AreaMapManager.worldToCellX(player.getX());
            panCZ = AreaMapManager.worldToCellZ(player.getZ());
        } else {
            panCX = AreaMapManager.getSizeX() / 2.0;
            panCZ = AreaMapManager.getSizeZ() / 2.0;
        }
    }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
        g.fillGradient(canvasX0, canvasY0, canvasX1, canvasY1, PANEL_TOP, PANEL_BOTTOM);
        g.renderOutline(canvasX0, canvasY0, canvasX1 - canvasX0, canvasY1 - canvasY0, BORDER);
        g.fill(canvasX0 + 1, canvasY0 + 1, canvasX1 - 1, canvasY0 + 2, 0x33FFE8C0);
        g.fillGradient(sideX0, sideY0, sideX1, sideY1, PANEL_TOP, PANEL_BOTTOM);
        g.renderOutline(sideX0, sideY0, sideX1 - sideX0, sideY1 - sideY0, BORDER);
        g.fill(sideX0 + 1, sideY0 + 1, sideX1 - 1, sideY0 + 2, 0x33FFE8C0);
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (!viewInited && AreaMapManager.hasData()) {
            recenter();
            zoom = fitZoom();
            viewInited = true;
        }
        g.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), PAD + 2, 12, GOLD);
        renderCanvas(g, mouseX, mouseY);
        renderSidePanel(g, mouseX, mouseY);
        Component hint = Component.translatable(AreaMapManager.mode3d
                ? "gui.noellesroles.area_map.hint3d"
                : "gui.noellesroles.area_map.hint");
        g.drawString(font, hint, canvasX0 + 4, height - PAD - 12, MUTED, false);
    }
    private void renderCanvas(GuiGraphics g, int mouseX, int mouseY) {
        if (!AreaMapManager.hasData()) {
            Component text = Component.translatable("gui.noellesroles.area_map.scanning");
            g.drawCenteredString(font, text, (canvasX0 + canvasX1) / 2, (canvasY0 + canvasY1) / 2 - 4, MUTED);
            return;
        }
        int ccx = (canvasX0 + canvasX1) / 2;
        int ccy = (canvasY0 + canvasY1) / 2;
        int texW = AreaMapManager.getSizeX();
        int texH = AreaMapManager.getSizeZ();
        int mapW = Math.max(1, Math.round(texW * zoom));
        int mapH = Math.max(1, Math.round(texH * zoom));
        float layerPx = Math.max(2f, zoom * 0.6f);
        FakeGuiGraphics fake = new FakeGuiGraphics(g, true);
        g.enableScissor(canvasX0 + 1, canvasY0 + 1, canvasX1 - 1, canvasY1 - 1);
        blitMapLayer(g, fake, AreaMapManager.getBaseTexture(), ccx, ccy, mapW, mapH, 0f);
        if (AreaMapManager.mode3d) {
            for (int layer = 0; layer < AreaMapManager.WALL_LAYERS; layer++) {
                blitMapLayer(g, fake, AreaMapManager.getWallTexture(layer), ccx, ccy, mapW, mapH, (layer + 1) * layerPx);
            }
        }
        float lift = AreaMapManager.mode3d ? (AreaMapManager.WALL_LAYERS + 1) * layerPx : 0f;
        BlockPos hovered = null;
        AreaMapPointCategory hoveredCat = null;
        for (Map.Entry<BlockPos, Integer> entry : NoellesrolesClient.taskBlocks.entrySet()) {
            AreaMapPointCategory cat = AreaMapPointCategory.byTypeId(entry.getValue());
            if (cat == null || !AreaMapManager.visibleCategories.contains(cat)) continue;
            if (drawPoint(g, ccx, ccy, entry.getKey(), cat.color, lift, mouseX, mouseY)) {
                hovered = entry.getKey();
                hoveredCat = cat;
            }
        }
        if (AreaMapManager.visibleCategories.contains(AreaMapPointCategory.DOOR)) {
            for (BlockPos door : TaskBlockOverlayRenderer.RoomDoorPositions) {
                if (drawPoint(g, ccx, ccy, door, AreaMapPointCategory.DOOR.color, lift, mouseX, mouseY)) {
                    hovered = door;
                    hoveredCat = AreaMapPointCategory.DOOR;
                }
            }
        }
        renderPlayerMarker(g, ccx, ccy, lift);
        g.disableScissor();
        if (!AreaMapManager.isFirstPassDone()) {
            Component text = Component.translatable("gui.noellesroles.area_map.scan_progress",
                    (int) (AreaMapManager.scanProgress() * 100));
            g.drawString(font, text, canvasX0 + 4, canvasY0 + 4, MUTED, false);
        }
        if (hovered != null && isInRect(mouseX, mouseY, canvasX0, canvasY0, canvasX1 - canvasX0, canvasY1 - canvasY0)) {
            Component tip = hoveredCat.getName().copy().append(
                    Component.literal(" (" + hovered.getX() + ", " + hovered.getY() + ", " + hovered.getZ() + ")")
                            .withStyle(ChatFormatting.GRAY));
            g.renderTooltip(font, tip, mouseX, mouseY);
        }
    }
    private void blitMapLayer(GuiGraphics g, FakeGuiGraphics fake, net.minecraft.resources.ResourceLocation tex,
            int ccx, int ccy, int mapW, int mapH, float liftPx) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(ccx, ccy - liftPx, 0);
        if (AreaMapManager.mode3d) {
            pose.scale(1f, ISO_SQUASH, 1f);
            pose.mulPose(Axis.ZP.rotationDegrees(rotYaw));
        }
        pose.translate((float) (-panCX * zoom), (float) (-panCZ * zoom), 0);
        fake.innerBlit(tex, 0, mapW, 0, mapH, 0, 0f, 1f, 0f, 1f, 1f, 1f, 1f, 1f);
        pose.popPose();
    }
    private double[] cellToScreen(double cellX, double cellZ, int ccx, int ccy, float liftPx) {
        double dx = (cellX - panCX) * zoom;
        double dz = (cellZ - panCZ) * zoom;
        if (!AreaMapManager.mode3d) {
            return new double[] { ccx + dx, ccy + dz };
        }
        double rad = Math.toRadians(rotYaw);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        double rx = dx * cos - dz * sin;
        double ry = (dx * sin + dz * cos) * ISO_SQUASH;
        return new double[] { ccx + rx, ccy + ry - liftPx };
    }
    private double[] screenDeltaToCell(double dx, double dy) {
        if (!AreaMapManager.mode3d) {
            return new double[] { dx / zoom, dy / zoom };
        }
        double rad = Math.toRadians(rotYaw);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        double uy = dy / ISO_SQUASH;
        return new double[] { (dx * cos + uy * sin) / zoom, (-dx * sin + uy * cos) / zoom };
    }
    private boolean drawPoint(GuiGraphics g, int ccx, int ccy, BlockPos pos, int color, float lift, int mouseX, int mouseY) {
        double cellX = AreaMapManager.worldToCellX(pos.getX() + 0.5);
        double cellZ = AreaMapManager.worldToCellZ(pos.getZ() + 0.5);
        double[] s = cellToScreen(cellX, cellZ, ccx, ccy, lift);
        int sx = (int) Math.round(s[0]);
        int sy = (int) Math.round(s[1]);
        if (sx < canvasX0 - 4 || sx > canvasX1 + 4 || sy < canvasY0 - 4 || sy > canvasY1 + 4) return false;
        g.fill(sx - 2, sy - 2, sx + 2, sy + 2, 0xAA000000);
        g.fill(sx - 1, sy - 1, sx + 1, sy + 1, color);
        return Math.abs(mouseX - sx) <= 3 && Math.abs(mouseY - sy) <= 3;
    }
    private void renderPlayerMarker(GuiGraphics g, int ccx, int ccy, float lift) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        double cellX = AreaMapManager.worldToCellX(player.getX());
        double cellZ = AreaMapManager.worldToCellZ(player.getZ());
        double[] s = cellToScreen(cellX, cellZ, ccx, ccy, lift);
        int sx = (int) Math.round(s[0]);
        int sy = (int) Math.round(s[1]);
        g.fill(sx - 3, sy - 3, sx + 3, sy + 3, 0xFF000000);
        g.fill(sx - 2, sy - 2, sx + 2, sy + 2, 0xFFFFFFFF);
        double yawRad = Math.toRadians(player.getYRot());
        double dirX = -Math.sin(yawRad), dirZ = Math.cos(yawRad);
        double[] tip = cellToScreen(cellX + dirX * 5.0 / zoom, cellZ + dirZ * 5.0 / zoom, ccx, ccy, lift);
        int tx = (int) Math.round(tip[0]);
        int ty = (int) Math.round(tip[1]);
        g.fill(tx - 1, ty - 1, tx + 1, ty + 1, GOLD);
    }
    private void renderSidePanel(GuiGraphics g, int mouseX, int mouseY) {
        int x = sideX0 + 6;
        int y = sideY0 + 6;
        g.drawString(font, Component.translatable("gui.noellesroles.area_map.mode")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), x, y, GOLD, false);
        y += 12;
        int btnW = (sideX1 - sideX0 - 12 - 4) / 2;
        drawToggleButton(g, x, y, btnW, 16, Component.translatable("gui.noellesroles.area_map.mode.2d"),
                !AreaMapManager.mode3d, mouseX, mouseY);
        drawToggleButton(g, x + btnW + 4, y, btnW, 16, Component.translatable("gui.noellesroles.area_map.mode.3d"),
                AreaMapManager.mode3d, mouseX, mouseY);
        y += 20;
        drawToggleButton(g, x, y, sideX1 - sideX0 - 12, 14,
                Component.translatable("gui.noellesroles.area_map.recenter"), false, mouseX, mouseY);
        y += 18;
        g.drawString(font, Component.translatable("gui.noellesroles.area_map.points")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), x, y, GOLD, false);
        Component all = Component.translatable("gui.noellesroles.area_map.all");
        Component none = Component.translatable("gui.noellesroles.area_map.none");
        int noneX = sideX1 - 6 - font.width(none);
        int allX = noneX - 6 - font.width(all);
        boolean hoverAll = isInRect(mouseX, mouseY, allX - 1, y - 1, font.width(all) + 2, 10);
        boolean hoverNone = isInRect(mouseX, mouseY, noneX - 1, y - 1, font.width(none) + 2, 10);
        g.drawString(font, all, allX, y, hoverAll ? GOLD : MUTED, false);
        g.drawString(font, none, noneX, y, hoverNone ? GOLD : MUTED, false);
        AreaMapPointCategory[] cats = AreaMapPointCategory.values();
        int rowH = 13;
        int listH = catListY1 - catListY0;
        int contentH = cats.length * rowH;
        double maxScroll = Math.max(0, contentH - listH);
        catScroll = Mth.clamp(catScroll, 0, maxScroll);
        g.enableScissor(sideX0 + 1, catListY0, sideX1 - 1, catListY1);
        int rowY = catListY0 - (int) catScroll;
        for (AreaMapPointCategory cat : cats) {
            boolean enabled = AreaMapManager.visibleCategories.contains(cat);
            boolean hover = isInRect(mouseX, mouseY, sideX0 + 1, rowY, sideX1 - sideX0 - 2, rowH)
                    && mouseY >= catListY0 && mouseY < catListY1;
            if (hover) { g.fill(sideX0 + 1, rowY, sideX1 - 1, rowY + rowH, 0x22FFFFFF); }
            int boxX = x;
            int boxY = rowY + 2;
            g.renderOutline(boxX, boxY, 9, 9, enabled ? GOLD : 0xFF5A4530);
            if (enabled) { g.fill(boxX + 2, boxY + 2, boxX + 7, boxY + 7, cat.color); }
            g.fill(x + 13, rowY + 4, x + 18, rowY + 9, cat.color);
            g.drawString(font, cat.getName(), x + 22, rowY + 3, enabled ? TEXT : MUTED, false);
            rowY += rowH;
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int trackH = listH;
            int thumbH = Math.max(18, (int) (trackH * (listH / (double) contentH)));
            int thumbY = catListY0 + (int) ((trackH - thumbH) * (catScroll / maxScroll));
            g.fill(sideX1 - 4, catListY0, sideX1 - 2, catListY1, 0x22FFE8C0);
            g.fill(sideX1 - 4, thumbY, sideX1 - 2, thumbY + thumbH, GOLD);
        }
    }
    private void drawToggleButton(GuiGraphics g, int x, int y, int w, int h, Component label,
            boolean active, int mouseX, int mouseY) {
        boolean hover = isInRect(mouseX, mouseY, x, y, w, h);
        int bg = active ? blendColors(0xFF1A1008, 0xFFC9A84C, 0.32f)
                : hover ? 0x33FFFFFF : 0x22000000;
        g.fill(x, y, x + w, y + h, bg);
        g.renderOutline(x, y, w, h, active || hover ? GOLD : 0xFF5A4530);
        g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2, active ? TEXT : MUTED);
    }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = sideX0 + 6;
        int y = sideY0 + 18;
        int btnW = (sideX1 - sideX0 - 12 - 4) / 2;
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x, y, btnW, 16)) {
            AreaMapManager.mode3d = false;
            playClick();
            return true;
        }
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x + btnW + 4, y, btnW, 16)) {
            AreaMapManager.mode3d = true;
            playClick();
            return true;
        }
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x, y + 20, sideX1 - sideX0 - 12, 14)) {
            recenter();
            rotYaw = 0f;
            playClick();
            return true;
        }
        int headY = y + 38;
        Component all = Component.translatable("gui.noellesroles.area_map.all");
        Component none = Component.translatable("gui.noellesroles.area_map.none");
        int noneX = sideX1 - 6 - font.width(none);
        int allX = noneX - 6 - font.width(all);
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, allX - 1, headY - 1, font.width(all) + 2, 10)) {
            AreaMapManager.visibleCategories.addAll(java.util.List.of(AreaMapPointCategory.values()));
            playClick();
            return true;
        }
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, noneX - 1, headY - 1, font.width(none) + 2, 10)) {
            AreaMapManager.visibleCategories.clear();
            playClick();
            return true;
        }
        if (button == 0 && mouseX >= sideX0 + 1 && mouseX <= sideX1 - 1 && mouseY >= catListY0 && mouseY < catListY1) {
            int idx = (int) ((mouseY - catListY0 + catScroll) / 13);
            AreaMapPointCategory[] cats = AreaMapPointCategory.values();
            if (idx >= 0 && idx < cats.length) {
                AreaMapPointCategory cat = cats[idx];
                if (!AreaMapManager.visibleCategories.remove(cat)) { AreaMapManager.visibleCategories.add(cat); }
                playClick();
                return true;
            }
        }
        if (isInRect((int) mouseX, (int) mouseY, canvasX0, canvasY0, canvasX1 - canvasX0, canvasY1 - canvasY0)) {
            if (button == 0) {
                panning = true;
                return true;
            }
            if (button == 1 && AreaMapManager.mode3d) {
                rotating = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (panning && button == 0) {
            double[] d = screenDeltaToCell(dragX, dragY);
            panCX -= d[0];
            panCZ -= d[1];
            return true;
        }
        if (rotating && button == 1) {
            rotYaw += (float) dragX * 0.5f;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }
    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) panning = false;
        if (button == 1) rotating = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }
    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mouseX >= sideX0 && mouseX <= sideX1 && mouseY >= catListY0 && mouseY <= catListY1) {
            catScroll -= verticalAmount * 13;
            return true;
        }
        if (isInRect((int) mouseX, (int) mouseY, canvasX0, canvasY0, canvasX1 - canvasX0, canvasY1 - canvasY0)) {
            float oldZoom = zoom;
            zoom = Mth.clamp(zoom * (float) Math.pow(1.2, verticalAmount), MIN_ZOOM, MAX_ZOOM);
            if (!AreaMapManager.mode3d && zoom != oldZoom) {
                int ccx = (canvasX0 + canvasX1) / 2;
                int ccy = (canvasY0 + canvasY1) / 2;
                double cellUnderX = panCX + (mouseX - ccx) / oldZoom;
                double cellUnderZ = panCZ + (mouseY - ccy) / oldZoom;
                panCX = cellUnderX - (mouseX - ccx) / zoom;
                panCZ = cellUnderZ - (mouseY - ccy) / zoom;
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }
    @Override public boolean isPauseScreen() { return false; }
    private static boolean isInRect(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private static int blendColors(int c1, int c2, float t) {
        int a1 = c1 >>> 24, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = c2 >>> 24, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        return ((int) (a1 + (a2 - a1) * t) << 24) | ((int) (r1 + (r2 - r1) * t) << 16)
                | ((int) (g1 + (g2 - g1) * t) << 8) | (int) (b1 + (b2 - b1) * t);
    }
    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F));
    }
}
