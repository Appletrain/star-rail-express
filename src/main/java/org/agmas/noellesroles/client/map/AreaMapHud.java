// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.map;

import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.TaskBlockOverlayRenderer;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.screen.AreaMapScreen;

import java.util.Map;

/**
 * Carriage blueprint mini-map HUD.
 *
 * <p>Eliminates legacy {@code 0xD81A1008} brown panel and {@code FakeGuiGraphics#renderOutline}
 * (which lacked matrix capture), framing the map inside {@link TrainHudChrome#drawChamferPlaque}
 * with an {@code 11px} antique-brass compass bezel and compact {@code 72px} sizing on {@code 480x270}.</p>
 */
public final class AreaMapHud {
    private static final int STANDARD_SIZE = 96;
    private static final int COMPACT_SIZE = 72;
    private static final int HEADER_H = 11;
    private static final int VIEW_BLOCKS = 72;

    private AreaMapHud() {
    }

    public static int resolveMapViewportSize(int guiHeight) {
        return guiHeight < 300 ? COMPACT_SIZE : STANDARD_SIZE;
    }

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> render(graphics));
    }

    private static void render(FakeGuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        if (mc.screen instanceof AreaMapScreen) {
            return;
        }
        if (!AreaMapManager.isHoldingMap(player)) {
            return;
        }

        int mapSize = resolveMapViewportSize(g.guiHeight());
        int outerW = mapSize + 6;
        int outerH = mapSize + HEADER_H + 5;
        int outerX = g.guiWidth() - outerW - 6;
        int outerY = Math.max(24, (g.guiHeight() - outerH) / 2);

        int mapX = outerX + 3;
        int mapY = outerY + HEADER_H + 2;

        TrainHudChrome.drawChamferPlaque(
                g, outerX, outerY, outerW, outerH,
                TrainHudChrome.activeSurfaceTop(),
                TrainHudChrome.activeSurfaceBottom(),
                TrainHudChrome.activeBrassDim(),
                TrainHudChrome.activeBrassHi());

        // Compass header divider + recessed blueprint well
        g.fill(outerX + 3, mapY - 1, outerX + outerW - 3, mapY, TrainHudChrome.activeBrassDark());
        g.fill(mapX, mapY, mapX + mapSize, mapY + mapSize, TrainHudChrome.GROOVE_BG);

        int headerCenterX = outerX + outerW / 2;
        TrainHudChrome.drawMicroDiamond(g, outerX + 7, outerY + 6, TrainHudChrome.activeBrass());
        TrainHudChrome.drawMicroDiamond(g, outerX + outerW - 8, outerY + 6, TrainHudChrome.activeBrass());
        int nWidth = mc.font.width("N");
        TrainHudChrome.drawSafeString(
                g, mc.font, "N", headerCenterX - nWidth / 2, outerY + 2, TrainHudChrome.activeBrassHi(), true);

        if (!AreaMapManager.hasData()) {
            String scanText = TrainHudChrome.cleanPlainText(Component.translatable("gui.noellesroles.area_map.scanning"));
            if (mc.font.width(scanText) > mapSize - 6) {
                scanText = mc.font.plainSubstrByWidth(scanText, Math.max(16, mapSize - 6));
            }
            TrainHudChrome.drawSafeString(
                    g, mc.font, scanText,
                    mapX + (mapSize - mc.font.width(scanText)) / 2,
                    mapY + (mapSize - mc.font.lineHeight) / 2,
                    TrainHudChrome.TEXT_MUTED, true);
            return;
        }

        int step = AreaMapManager.getStep();
        int texW = AreaMapManager.getSizeX();
        int texH = AreaMapManager.getSizeZ();
        double pcx = AreaMapManager.worldToCellX(player.getX());
        double pcz = AreaMapManager.worldToCellZ(player.getZ());
        double halfCells = VIEW_BLOCKS / 2.0 / step;
        double pxPerCell = mapSize / (halfCells * 2);
        double u0 = pcx - halfCells;
        double v0 = pcz - halfCells;
        double cu0 = Math.max(u0, 0);
        double cv0 = Math.max(v0, 0);
        double cu1 = Math.min(pcx + halfCells, texW);
        double cv1 = Math.min(pcz + halfCells, texH);
        if (cu1 > cu0 && cv1 > cv0) {
            int sx0 = mapX + (int) Math.round((cu0 - u0) * pxPerCell);
            int sy0 = mapY + (int) Math.round((cv0 - v0) * pxPerCell);
            int sx1 = mapX + (int) Math.round((cu1 - u0) * pxPerCell);
            int sy1 = mapY + (int) Math.round((cv1 - v0) * pxPerCell);
            g.innerBlit(
                    AreaMapManager.getBaseTexture(),
                    sx0, sx1, sy0, sy1, 0,
                    (float) (cu0 / texW), (float) (cu1 / texW),
                    (float) (cv0 / texH), (float) (cv1 / texH),
                    1f, 1f, 1f, 1f);
        }

        for (Map.Entry<BlockPos, Integer> entry : NoellesrolesClient.taskBlocks.entrySet()) {
            AreaMapPointCategory cat = AreaMapPointCategory.byTypeId(entry.getValue());
            if (cat == null || !AreaMapManager.visibleCategories.contains(cat)) {
                continue;
            }
            drawPoint(g, mapX, mapY, mapSize, pcx, pcz, halfCells, pxPerCell, entry.getKey(), cat.color | 0xFF000000);
        }
        if (AreaMapManager.visibleCategories.contains(AreaMapPointCategory.DOOR)) {
            for (BlockPos door : TaskBlockOverlayRenderer.RoomDoorPositions) {
                drawPoint(g, mapX, mapY, mapSize, pcx, pcz, halfCells, pxPerCell,
                        door, AreaMapPointCategory.DOOR.color | 0xFF000000);
            }
        }

        int cx = mapX + mapSize / 2;
        int cy = mapY + mapSize / 2;
        g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xE6050810);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, TrainHudChrome.TEXT_PRIMARY);
        double yawRad = Math.toRadians(player.getYRot());
        int nx = cx + (int) Math.round(-Math.sin(yawRad) * 4);
        int ny = cy + (int) Math.round(Math.cos(yawRad) * 4);
        g.fill(nx - 1, ny - 1, nx + 1, ny + 1, TrainHudChrome.activeBrassHi());
    }

    private static void drawPoint(
            FakeGuiGraphics g,
            int mapX,
            int mapY,
            int mapSize,
            double pcx,
            double pcz,
            double halfCells,
            double pxPerCell,
            BlockPos pos,
            int color) {
        double cellX = AreaMapManager.worldToCellX(pos.getX() + 0.5);
        double cellZ = AreaMapManager.worldToCellZ(pos.getZ() + 0.5);
        double dx = cellX - (pcx - halfCells);
        double dz = cellZ - (pcz - halfCells);
        if (dx < 0 || dz < 0 || dx > halfCells * 2 || dz > halfCells * 2) {
            return;
        }
        int sx = mapX + (int) Math.round(dx * pxPerCell);
        int sy = mapY + (int) Math.round(dz * pxPerCell);
        if (sx < mapX + 1 || sx > mapX + mapSize - 2 || sy < mapY + 1 || sy > mapY + mapSize - 2) {
            return;
        }
        g.fill(sx - 2, sy - 2, sx + 2, sy + 2, 0xAA000000);
        g.fill(sx - 1, sy - 1, sx + 1, sy + 1, color);
    }
}
