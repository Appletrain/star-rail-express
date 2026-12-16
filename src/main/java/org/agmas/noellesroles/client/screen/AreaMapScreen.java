// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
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

import java.util.List;
import java.util.Map;

/**
 * 「车厢区域勘测舆图台 (Carriage Area Cartography Console)」
 *
 * <p>升级至 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革 + 双层 45° 拉丝黄铜切角外框与内凹天鹅绒勘测视口，
 * 保留 2D/3D 等轴测多层墙体投影、房间门与任务点标注、滚轮缩放与右键旋转逻辑。</p>
 */
public class AreaMapScreen extends Screen {
    private static final float ISO_SQUASH = 0.55f;
    private static final float MIN_ZOOM = 0.5f;
    private static final float MAX_ZOOM = 14.0f;

    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private float zoom = 3.0f;
    private double panCX, panCZ;
    private float rotYaw = 0.0f;
    private boolean viewInited = false;
    private boolean panning = false;
    private boolean rotating = false;
    private double catScroll = 0.0;

    private Rect panelRect;
    private Rect closeBtnRect;
    private int canvasX0, canvasY0, canvasX1, canvasY1;
    private int sideX0, sideY0, sideX1, sideY1;
    private int catListY0, catListY1;
    private boolean compactLayout;

    public AreaMapScreen() {
        super(Component.translatable("gui.noellesroles.area_map.title"));
    }

    private void computeLayout() {
        this.compactLayout = this.height <= 285 || this.width <= 500;
        int marginX = compactLayout ? 8 : 14;
        int safeTop = compactLayout ? 6 : 12;
        int safeBottom = Math.max(safeTop + 190, this.height - (compactLayout ? 24 : 28));
        int panelW = Math.max(300, this.width - marginX * 2);
        int panelH = Math.max(186, safeBottom - safeTop);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop;

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int innerPad = compactLayout ? 7 : 10;
        int sideW = compactLayout ? 124 : 138;
        int bodyTop = panelY + SleeperModalChrome.HEADER_HEIGHT + (compactLayout ? 5 : 6);
        int footerH = 14;
        int bodyBottom = panelY + panelH - innerPad - footerH;

        this.sideX1 = panelX + panelW - innerPad;
        this.sideX0 = this.sideX1 - sideW;
        this.sideY0 = bodyTop;
        this.sideY1 = bodyBottom;

        this.canvasX0 = panelX + innerPad;
        this.canvasY0 = bodyTop;
        this.canvasX1 = this.sideX0 - (compactLayout ? 6 : 8);
        this.canvasY1 = bodyBottom;

        this.catListY0 = this.sideY0 + (compactLayout ? 62 : 66);
        this.catListY1 = this.sideY1 - 5;
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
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

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Zero 1.21 double-blur: backdrop drawn cleanly in render()
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (panelRect == null) {
            computeLayout();
        }
        if (!viewInited && AreaMapManager.hasData()) {
            recenter();
            zoom = fitZoom();
            viewInited = true;
        }

        long nowMs = Util.getMillis();
        modalTransition.update(nowMs, SleeperModalChrome.isLowMotion());
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, panelRect, closeBtnRect, this.title, false, mouseX, mouseY
            );

            VectorBatch wells = VectorBatch.begin(g);
            int cw = Math.max(20, canvasX1 - canvasX0);
            int ch = Math.max(20, canvasY1 - canvasY0);
            wells.fillChamferGradientOctagon(canvasX0, canvasY0, cw, ch, 3.0f, 0xEE050913, 0xF4081020);
            wells.strokeChamferOctagonRing(canvasX0, canvasY0, cw, ch, 3.0f, 1.0f,
                    0x888A6A35, 0x668A6A35, SleeperModalChrome.BRASS_DARK);

            int sw = Math.max(20, sideX1 - sideX0);
            int sh = Math.max(20, sideY1 - sideY0);
            wells.fillChamferGradientOctagon(sideX0, sideY0, sw, sh, 3.0f, 0xE6070C18, 0xEE0A1224);
            wells.strokeChamferOctagonRing(sideX0, sideY0, sw, sh, 3.0f, 1.0f,
                    0x888A6A35, 0x668A6A35, SleeperModalChrome.BRASS_DARK);
            wells.end();

            renderCanvas(g, mouseX, mouseY);
            renderSidePanel(g, mouseX, mouseY);

            String hint = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(Component.translatable(
                            AreaMapManager.mode3d
                                    ? "gui.noellesroles.area_map.hint3d"
                                    : "gui.noellesroles.area_map.hint")),
                    panelRect.w() - 24
            );
            NocturnalUiMotion.drawSafeString(
                    g, this.font, hint,
                    canvasX0 + 2,
                    panelRect.bottom() - 14,
                    SleeperModalChrome.TEXT_MUTED, false
            );

            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void renderCanvas(GuiGraphics g, int mouseX, int mouseY) {
        if (!AreaMapManager.hasData()) {
            String text = TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.area_map.scanning"));
            NocturnalUiMotion.drawSafeString(
                    g, this.font, text,
                    (canvasX0 + canvasX1 - this.font.width(text)) / 2,
                    (canvasY0 + canvasY1) / 2 - 4,
                    SleeperModalChrome.TEXT_MUTED, false
            );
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
        SleeperModalChrome.enableModalScissor(g, canvasX0 + 2, canvasY0 + 2, canvasX1 - 2, canvasY1 - 2);
        try {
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
                if (cat == null || !AreaMapManager.visibleCategories.contains(cat)) {
                    continue;
                }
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
                String progress = TrainHudChrome.cleanPlainText(Component.translatable(
                        "gui.noellesroles.area_map.scan_progress",
                        (int) (AreaMapManager.scanProgress() * 100)));
                NocturnalUiMotion.drawSafeString(
                        g, this.font, progress,
                        canvasX0 + 6, canvasY0 + 6,
                        SleeperModalChrome.TEXT_SECONDARY, true
                );
            }
            if (hovered != null && isInRect(mouseX, mouseY, canvasX0, canvasY0, canvasX1 - canvasX0, canvasY1 - canvasY0)) {
                Component tip = hoveredCat.getName().copy().append(
                        Component.literal(" (" + hovered.getX() + ", " + hovered.getY() + ", " + hovered.getZ() + ")")
                                .withStyle(ChatFormatting.GRAY));
                g.renderTooltip(font, tip, mouseX, mouseY);
            }
        } catch (Throwable t) {
            g.disableScissor();
            throw t;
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
            return new double[]{ccx + dx, ccy + dz};
        }
        double rad = Math.toRadians(rotYaw);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        double rx = dx * cos - dz * sin;
        double ry = (dx * sin + dz * cos) * ISO_SQUASH;
        return new double[]{ccx + rx, ccy + ry - liftPx};
    }

    private double[] screenDeltaToCell(double dx, double dy) {
        if (!AreaMapManager.mode3d) {
            return new double[]{dx / zoom, dy / zoom};
        }
        double rad = Math.toRadians(rotYaw);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        double uy = dy / ISO_SQUASH;
        return new double[]{(dx * cos + uy * sin) / zoom, (-dx * sin + uy * cos) / zoom};
    }

    private boolean drawPoint(GuiGraphics g, int ccx, int ccy, BlockPos pos, int color, float lift, int mouseX, int mouseY) {
        double cellX = AreaMapManager.worldToCellX(pos.getX() + 0.5);
        double cellZ = AreaMapManager.worldToCellZ(pos.getZ() + 0.5);
        double[] s = cellToScreen(cellX, cellZ, ccx, ccy, lift);
        int sx = (int) Math.round(s[0]);
        int sy = (int) Math.round(s[1]);
        if (sx < canvasX0 - 4 || sx > canvasX1 + 4 || sy < canvasY0 - 4 || sy > canvasY1 + 4) {
            return false;
        }
        g.fill(sx - 2, sy - 2, sx + 2, sy + 2, 0xCC04070E);
        g.fill(sx - 1, sy - 1, sx + 1, sy + 1, color | 0xFF000000);
        return Math.abs(mouseX - sx) <= 3 && Math.abs(mouseY - sy) <= 3;
    }

    private void renderPlayerMarker(GuiGraphics g, int ccx, int ccy, float lift) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        double cellX = AreaMapManager.worldToCellX(player.getX());
        double cellZ = AreaMapManager.worldToCellZ(player.getZ());
        double[] s = cellToScreen(cellX, cellZ, ccx, ccy, lift);
        int sx = (int) Math.round(s[0]);
        int sy = (int) Math.round(s[1]);
        g.fill(sx - 3, sy - 3, sx + 3, sy + 3, 0xFF050811);
        g.fill(sx - 2, sy - 2, sx + 2, sy + 2, SleeperModalChrome.TEXT_CHAMPAGNE);
        double yawRad = Math.toRadians(player.getYRot());
        double dirX = -Math.sin(yawRad), dirZ = Math.cos(yawRad);
        double[] tip = cellToScreen(cellX + dirX * 5.0 / zoom, cellZ + dirZ * 5.0 / zoom, ccx, ccy, lift);
        int tx = (int) Math.round(tip[0]);
        int ty = (int) Math.round(tip[1]);
        g.fill(tx - 1, ty - 1, tx + 1, ty + 1, SleeperModalChrome.BRASS_HI);
    }

    private void renderSidePanel(GuiGraphics g, int mouseX, int mouseY) {
        int x = sideX0 + 6;
        int y = sideY0 + (compactLayout ? 5 : 6);
        String modeTitle = TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.area_map.mode"));
        NocturnalUiMotion.drawSafeString(g, this.font, modeTitle, x, y, SleeperModalChrome.BRASS_HI, false);
        y += 11;

        int innerW = sideX1 - sideX0 - 12;
        int btnW = (innerW - 4) / 2;
        drawToggleButton(g, x, y, btnW, 15,
                Component.translatable("gui.noellesroles.area_map.mode.2d"), !AreaMapManager.mode3d, mouseX, mouseY);
        drawToggleButton(g, x + btnW + 4, y, btnW, 15,
                Component.translatable("gui.noellesroles.area_map.mode.3d"), AreaMapManager.mode3d, mouseX, mouseY);
        y += 18;

        drawToggleButton(g, x, y, innerW, 14,
                Component.translatable("gui.noellesroles.area_map.recenter"), false, mouseX, mouseY);
        y += 18;

        String ptsTitle = TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.area_map.points"));
        NocturnalUiMotion.drawSafeString(g, this.font, ptsTitle, x, y, SleeperModalChrome.BRASS_HI, false);

        String all = TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.area_map.all"));
        String none = TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.area_map.none"));
        int noneX = sideX1 - 6 - font.width(none);
        int allX = noneX - 6 - font.width(all);
        boolean hoverAll = isInRect(mouseX, mouseY, allX - 1, y - 1, font.width(all) + 2, 10);
        boolean hoverNone = isInRect(mouseX, mouseY, noneX - 1, y - 1, font.width(none) + 2, 10);
        NocturnalUiMotion.drawSafeString(g, font, all, allX, y,
                hoverAll ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_SECONDARY, false);
        NocturnalUiMotion.drawSafeString(g, font, none, noneX, y,
                hoverNone ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_SECONDARY, false);

        AreaMapPointCategory[] cats = AreaMapPointCategory.values();
        int rowH = 13;
        int listH = Math.max(13, catListY1 - catListY0);
        int contentH = cats.length * rowH;
        double maxScroll = Math.max(0, contentH - listH);
        catScroll = Mth.clamp(catScroll, 0, maxScroll);

        SleeperModalChrome.enableModalScissor(g, sideX0 + 2, catListY0, sideX1 - 2, catListY1);
        try {
            int rowY = catListY0 - (int) catScroll;
            for (AreaMapPointCategory cat : cats) {
                boolean enabled = AreaMapManager.visibleCategories.contains(cat);
                boolean hover = isInRect(mouseX, mouseY, sideX0 + 2, rowY, sideX1 - sideX0 - 7, rowH)
                        && mouseY >= catListY0 && mouseY < catListY1;
                if (hover) {
                    g.fill(sideX0 + 3, rowY, sideX1 - 6, rowY + rowH, 0x26D0A658);
                }
                int boxX = x;
                int boxY = rowY + 2;
                int borderCol = enabled ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM;
                g.fill(boxX, boxY, boxX + 9, boxY + 9, 0xCC050811);
                g.fill(boxX, boxY, boxX + 9, boxY + 1, borderCol);
                g.fill(boxX, boxY + 8, boxX + 9, boxY + 9, borderCol);
                g.fill(boxX, boxY, boxX + 1, boxY + 9, borderCol);
                g.fill(boxX + 8, boxY, boxX + 9, boxY + 9, borderCol);
                if (enabled) {
                    g.fill(boxX + 2, boxY + 2, boxX + 7, boxY + 7, cat.color | 0xFF000000);
                }
                TrainHudChrome.drawMicroDiamond(g, x + 14, rowY + 6, cat.color | 0xFF000000);
                String catLabel = SleeperModalChrome.truncatePlain(
                        font, TrainHudChrome.cleanPlainText(cat.getName()), sideX1 - 8 - (x + 21));
                NocturnalUiMotion.drawSafeString(
                        g, font, catLabel, x + 21, rowY + 3,
                        enabled ? SleeperModalChrome.TEXT_CHAMPAGNE : SleeperModalChrome.TEXT_MUTED, false
                );
                rowY += rowH;
            }
        } finally {
            g.disableScissor();
        }

        if (maxScroll > 0) {
            int trackH = listH;
            int thumbH = Math.max(16, (int) (trackH * (listH / (double) contentH)));
            int thumbY = catListY0 + (int) ((trackH - thumbH) * (catScroll / maxScroll));
            g.fill(sideX1 - 4, catListY0, sideX1 - 2, catListY1, 0x338A6A35);
            g.fill(sideX1 - 4, thumbY, sideX1 - 2, thumbY + thumbH, SleeperModalChrome.BRASS);
        }
    }

    private void drawToggleButton(GuiGraphics g, int x, int y, int w, int h, Component label,
                                  boolean active, int mouseX, int mouseY) {
        boolean hover = isInRect(mouseX, mouseY, x, y, w, h);
        int topCol = active ? 0xEE24365D : (hover ? 0xE61B2A4B : 0xDC111B31);
        int botCol = active ? 0xF215213D : (hover ? 0xEC101930 : 0xE4090F1E);
        int borderHi = active ? SleeperModalChrome.BRASS_HI : (hover ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM);
        int borderLo = active ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DARK;

        VectorBatch btn = VectorBatch.begin(g);
        btn.fillChamferGradientOctagon(x, y, w, h, 2.0f, topCol, botCol);
        btn.strokeChamferOctagonRing(x, y, w, h, 2.0f, 0.85f, borderHi, borderHi, borderLo);
        btn.end();

        String str = SleeperModalChrome.truncatePlain(font, TrainHudChrome.cleanPlainText(label), w - 6);
        NocturnalUiMotion.drawSafeString(
                g, font, str,
                x + (w - font.width(str)) / 2,
                y + (h - 8) / 2,
                active ? SleeperModalChrome.BRASS_HI : (hover ? SleeperModalChrome.TEXT_CHAMPAGNE : SleeperModalChrome.TEXT_SECONDARY),
                active
        );
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && closeBtnRect != null && closeBtnRect.contains(mouseX, mouseY)) {
            playClick();
            onClose();
            return true;
        }
        int x = sideX0 + 6;
        int y = sideY0 + (compactLayout ? 5 : 6) + 11;
        int innerW = sideX1 - sideX0 - 12;
        int btnW = (innerW - 4) / 2;
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x, y, btnW, 15)) {
            AreaMapManager.mode3d = false;
            playClick();
            return true;
        }
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x + btnW + 4, y, btnW, 15)) {
            AreaMapManager.mode3d = true;
            playClick();
            return true;
        }
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x, y + 18, innerW, 14)) {
            recenter();
            rotYaw = 0f;
            playClick();
            return true;
        }
        int headY = y + 36;
        String all = TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.area_map.all"));
        String none = TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.area_map.none"));
        int noneX = sideX1 - 6 - font.width(none);
        int allX = noneX - 6 - font.width(all);
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, allX - 1, headY - 1, font.width(all) + 2, 10)) {
            AreaMapManager.visibleCategories.addAll(List.of(AreaMapPointCategory.values()));
            playClick();
            return true;
        }
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, noneX - 1, headY - 1, font.width(none) + 2, 10)) {
            AreaMapManager.visibleCategories.clear();
            playClick();
            return true;
        }
        if (button == 0 && mouseX >= sideX0 + 2 && mouseX <= sideX1 - 2 && mouseY >= catListY0 && mouseY < catListY1) {
            int idx = (int) ((mouseY - catListY0 + catScroll) / 13);
            AreaMapPointCategory[] cats = AreaMapPointCategory.values();
            if (idx >= 0 && idx < cats.length) {
                AreaMapPointCategory cat = cats[idx];
                if (!AreaMapManager.visibleCategories.remove(cat)) {
                    AreaMapManager.visibleCategories.add(cat);
                }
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

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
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

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            panning = false;
        }
        if (button == 1) {
            rotating = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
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

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static boolean isInRect(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void playClick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F));
        }
    }
}
