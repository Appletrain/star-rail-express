// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.map;
import com.mojang.blaze3d.platform.NativeImage;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.screen.AreaMapScreen;
import org.agmas.noellesroles.content.item.AreaMapItem;
import java.util.EnumSet;
import java.util.Objects;
public final class AreaMapManager {
    public static final int WALL_LAYERS = 4;
    private static final int MAX_CELLS = 512 * 512;
    private static final int SCAN_BUDGET_PER_TICK = 800;
    private static final long UPLOAD_INTERVAL_MS = 500;
    private static final ResourceLocation BASE_TEX = Noellesroles.id("area_map/base");
    private static final ResourceLocation[] WALL_TEX = new ResourceLocation[WALL_LAYERS];
    static {
        for (int i = 0; i < WALL_LAYERS; i++) { WALL_TEX[i] = Noellesroles.id("area_map/wall_" + i); }
    }
    public static boolean mode3d = false;
    public static final EnumSet<AreaMapPointCategory> visibleCategories =
            EnumSet.allOf(AreaMapPointCategory.class);
    private static DynamicTexture baseTexture;
    private static final DynamicTexture[] wallTextures = new DynamicTexture[WALL_LAYERS];
    private static boolean texturesRegistered = false;
    private static boolean dirty = false;
    private static long lastUploadMs = 0;
    private static AABB scannedArea = null;
    private static String scannedMap = null;
    private static int originX, originZ, minY, maxY;
    private static int sizeX, sizeZ, step = 1;
    private static int totalCells = 0;
    private static int cursor = 0;
    private static int sliceY = Integer.MIN_VALUE;
    private static boolean firstPassDone = false;
    private static boolean anyColumnScanned = false;
    private AreaMapManager() {
    }
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(AreaMapManager::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }
    public static boolean isHoldingMap(Player player) {
        return player.getMainHandItem().getItem() instanceof AreaMapItem
                || player.getOffhandItem().getItem() instanceof AreaMapItem;
    }
    public static boolean hasData() { return baseTexture != null && anyColumnScanned; }
    public static boolean isFirstPassDone() { return firstPassDone; }
    public static float scanProgress() {
        if (firstPassDone) return 1f;
        return totalCells <= 0 ? 0f : (float) cursor / totalCells;
    }
    public static int getSizeX() { return sizeX; }
    public static int getSizeZ() { return sizeZ; }
    public static int getStep() { return step; }
    public static double worldToCellX(double worldX) { return (worldX - originX) / step; }
    public static double worldToCellZ(double worldZ) { return (worldZ - originZ) / step; }
    public static ResourceLocation getBaseTexture() {
        uploadIfDirty();
        return BASE_TEX;
    }
    public static ResourceLocation getWallTexture(int layer) {
        uploadIfDirty();
        return WALL_TEX[layer];
    }
    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (scannedArea != null) reset();
            return;
        }
        if (!needsData(mc)) return;
        var areas = SREClient.areaComponent;
        if (areas == null) return;
        AABB area = areas.getPlayArea();
        if (area == null || area.getXsize() < 2 || area.getZsize() < 2) return;
        if (!area.equals(scannedArea) || !Objects.equals(areas.mapName, scannedMap)) { reinit(mc, area, areas.mapName); }
        if (baseTexture == null) return;
        int slice = Mth.clamp(mc.player.blockPosition().getY(), minY + 1, Math.max(minY + 1, maxY - 1));
        if (sliceY == Integer.MIN_VALUE || Math.abs(slice - sliceY) >= 2) {
            sliceY = slice;
            cursor = 0;
            firstPassDone = false;
        }
        scanSome(mc.level, SCAN_BUDGET_PER_TICK);
    }
    private static boolean needsData(Minecraft mc) { return mc.screen instanceof AreaMapScreen || isHoldingMap(mc.player); }
    private static void reinit(Minecraft mc, AABB area, String mapName) {
        releaseTextures(mc);
        originX = Mth.floor(area.minX);
        originZ = Mth.floor(area.minZ);
        minY = Mth.floor(area.minY);
        maxY = Mth.ceil(area.maxY);
        int wx = Math.max(1, Mth.ceil(area.maxX) - originX);
        int wz = Math.max(1, Mth.ceil(area.maxZ) - originZ);
        step = 1;
        while ((long) Mth.positiveCeilDiv(wx, step) * Mth.positiveCeilDiv(wz, step) > MAX_CELLS) { step++; }
        sizeX = Mth.positiveCeilDiv(wx, step);
        sizeZ = Mth.positiveCeilDiv(wz, step);
        totalCells = sizeX * sizeZ;
        baseTexture = new DynamicTexture(sizeX, sizeZ, true);
        mc.getTextureManager().register(BASE_TEX, baseTexture);
        for (int i = 0; i < WALL_LAYERS; i++) {
            wallTextures[i] = new DynamicTexture(sizeX, sizeZ, true);
            mc.getTextureManager().register(WALL_TEX[i], wallTextures[i]);
        }
        texturesRegistered = true;
        scannedArea = area;
        scannedMap = mapName;
        cursor = 0;
        sliceY = Integer.MIN_VALUE;
        firstPassDone = false;
        anyColumnScanned = false;
        dirty = false;
    }
    private static void reset() {
        releaseTextures(Minecraft.getInstance());
        scannedArea = null;
        scannedMap = null;
        totalCells = 0;
        cursor = 0;
        sliceY = Integer.MIN_VALUE;
        firstPassDone = false;
        anyColumnScanned = false;
        dirty = false;
    }
    private static void releaseTextures(Minecraft mc) {
        if (!texturesRegistered) return;
        mc.getTextureManager().release(BASE_TEX);
        for (ResourceLocation loc : WALL_TEX) { mc.getTextureManager().release(loc); }
        baseTexture = null;
        java.util.Arrays.fill(wallTextures, null);
        texturesRegistered = false;
    }
    private static void scanSome(ClientLevel level, int budget) {
        if (totalCells <= 0 || baseTexture == null) return;
        NativeImage base = baseTexture.getPixels();
        if (base == null) return;
        NativeImage[] walls = new NativeImage[WALL_LAYERS];
        for (int i = 0; i < WALL_LAYERS; i++) {
            walls[i] = wallTextures[i].getPixels();
            if (walls[i] == null) return;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int scanned = 0;
        while (scanned < budget) {
            int i = cursor % sizeX;
            int j = cursor / sizeX;
            if (scanColumn(level, i, j, pos, base, walls)) {
                if (!anyColumnScanned) dirty = true;
                anyColumnScanned = true;
            }
            scanned++;
            cursor++;
            if (cursor >= totalCells) {
                cursor = 0;
                firstPassDone = true;
                break;
            }
        }
    }
    private static boolean scanColumn(ClientLevel level, int i, int j, BlockPos.MutableBlockPos pos,
            NativeImage base, NativeImage[] walls) {
        int wx = originX + i * step;
        int wz = originZ + j * step;
        if (!level.hasChunk(wx >> 4, wz >> 4)) return false;
        boolean solidFeet = isSolid(level, pos.set(wx, sliceY, wz));
        boolean solidHead = isSolid(level, pos.set(wx, sliceY + 1, wz));
        if (solidFeet || solidHead) {
            pos.set(wx, solidFeet ? sliceY : sliceY + 1, wz);
            BlockState wallState = level.getBlockState(pos);
            MapColor color = wallState.getMapColor(level, pos);
            int baseColor = color == MapColor.NONE
                    ? 0xFF707070
                    : color.calculateRGBColor(MapColor.Brightness.NORMAL);
            int height = 0;
            for (int k = 0; k < WALL_LAYERS; k++) {
                if (isSolid(level, pos.set(wx, sliceY + k, wz))) height++;
                else break;
            }
            height = Math.max(1, height);
            updatePixel(base, i, j, scaleABGR(baseColor, 0.45f));
            for (int layer = 0; layer < WALL_LAYERS; layer++) {
                updatePixel(walls[layer], i, j, layer < height ? scaleABGR(baseColor, 0.62f + 0.13f * layer) : 0);
            }
        } else {
            int foundY = Integer.MIN_VALUE;
            MapColor color = null;
            for (int y = sliceY - 1; y >= minY; y--) {
                pos.set(wx, y, wz);
                BlockState state = level.getBlockState(pos);
                if (state.isAir()) continue;
                MapColor c = state.getMapColor(level, pos);
                if (c != MapColor.NONE) {
                    foundY = y;
                    color = c;
                    break;
                }
            }
            int pixel = 0;
            if (foundY != Integer.MIN_VALUE) {
                int depth = sliceY - foundY;
                MapColor.Brightness brightness;
                if (depth <= 2) brightness = MapColor.Brightness.HIGH;
                else if (depth <= 6) brightness = MapColor.Brightness.NORMAL;
                else if (depth <= 14) brightness = MapColor.Brightness.LOW;
                else brightness = MapColor.Brightness.LOWEST;
                pixel = color.calculateRGBColor(brightness);
            }
            updatePixel(base, i, j, pixel);
            for (int layer = 0; layer < WALL_LAYERS; layer++) { updatePixel(walls[layer], i, j, 0); }
        }
        return true;
    }
    private static boolean isSolid(ClientLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && !state.getCollisionShape(level, pos).isEmpty();
    }
    private static int scaleABGR(int abgr, float factor) {
        int a = abgr >>> 24;
        int b = Math.min(255, (int) (((abgr >> 16) & 0xFF) * factor));
        int g = Math.min(255, (int) (((abgr >> 8) & 0xFF) * factor));
        int r = Math.min(255, (int) ((abgr & 0xFF) * factor));
        return (a << 24) | (b << 16) | (g << 8) | r;
    }
    private static void updatePixel(NativeImage image, int x, int y, int abgr) {
        if (image.getPixelRGBA(x, y) == abgr) return;
        image.setPixelRGBA(x, y, abgr);
        dirty = true;
    }

    private static void uploadIfDirty() {
        if (!dirty || baseTexture == null) return;
        long now = System.currentTimeMillis();
        if (now - lastUploadMs < UPLOAD_INTERVAL_MS) return;
        lastUploadMs = now;
        dirty = false;
        baseTexture.upload();
        for (DynamicTexture tex : wallTextures) { if (tex != null) tex.upload(); }
    }
}
