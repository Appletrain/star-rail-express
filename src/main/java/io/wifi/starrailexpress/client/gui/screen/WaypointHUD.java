// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static net.minecraft.client.renderer.blockentity.BeaconRenderer.BEAM_LOCATION;

/**
 * 3D world beacon beam renderer and 2D Nocturnal Sleeper Express HUD wayfinder overlay.
 *
 * <p>Architectural Separation:
 * <ul>
 *   <li>{@link #renderWorldMarkers} renders <b>strictly 3D world geometry</b> (zero {@link GuiGraphics}
 *       allocations or 2D draw calls during the 3D world pass).</li>
 *   <li>{@link #renderHUD} projects world markers via exact camera-conjugate + perspective clip math
 *       ({@link #projectWorldToHud}) with sign-preserving behind-camera ({@code clip.w <= 0}) continuous
 *       edge clamping and draws true rotated {@link VectorBatch} Antique-Brass &amp; Jewel-Core indicators
 *       across survival, creative, and spectator modes whenever {@link #areWaypointsVisible()} is true
 *       and {@code mc.screen == null} (or {@link ChatScreen}).</li>
 * </ul>
 */
public class WaypointHUD {

    public static final float EDGE_MARGIN_X = 22.0f;
    public static final float EDGE_MARGIN_TOP = 26.0f;
    public static final float EDGE_MARGIN_BOTTOM = 38.0f;
    public static final double HUD_BEACON_Y_OFFSET = 0.85;

    private static final List<WaypointMarker> waypoints = new ArrayList<>();
    private static boolean waypointsVisible = true;
    private static volatile boolean auditForceHudVisible = false;
    private static final Set<String> hiddenWaypoints = new HashSet<>();

    public record HudWaypointProjection(
            boolean inView,
            float screenX,
            float screenY,
            float edgeAngleRad,
            double distanceMeters,
            float centerNormalizedOffset
    ) {
    }

    public static class WaypointMarker {
        public BlockPos pos;
        public String name;
        public String path;
        public Color color;
        public boolean visible = true;
        public boolean showBeam = true;
        public boolean showDistance = true;
        public boolean showLabel = true;
        public boolean showGroundMarker = true;
        public boolean showBlockHighlight = false;
        public float beamHeight = 64.0f;
        public float beamThickness = 0.2f;

        public WaypointMarker(BlockPos pos, String name, String path, Color color) {
            this.pos = pos;
            this.name = name;
            this.path = path;
            this.color = color;
        }
    }

    private record ProjectedHudEntry(
            WaypointMarker marker,
            HudWaypointProjection projection,
            int liftedJewelArgb
    ) {
    }

    // ==================== 1. Public Waypoint Registry & Audit Visibility API ====================

    public static void addWaypoint(BlockPos pos, String name, Color color) {
        waypoints.add(new WaypointMarker(pos, name, "default", color));
    }

    public static void addWaypoint(BlockPos pos, String name, String path, Color color) {
        waypoints.add(new WaypointMarker(pos, name, path, color));
    }

    public static void addWaypoint(BlockPos pos, String name, Color color, float beamHeight) {
        WaypointMarker marker = new WaypointMarker(pos, name, "default", color);
        marker.beamHeight = beamHeight;
        waypoints.add(marker);
    }

    public static void removeWaypoint(String path, String name) {
        waypoints.removeIf(marker -> marker.path.equals(path) && marker.name.equals(name));
    }

    public static void removePath(String path) {
        waypoints.removeIf(marker -> marker.path.equals(path));
    }

    public static void clearAllWaypoints() {
        waypoints.clear();
    }

    /**
     * Deterministic audit helper: enables {@link #waypointsVisible} and bypasses user config
     * {@code SREClientConfig.instance().disableWaypoints} during automated HUD captures.
     */
    public static void setAuditForceHudVisible(boolean forceVisible) {
        auditForceHudVisible = forceVisible;
        if (forceVisible) {
            waypointsVisible = true;
        }
    }

    public static boolean isAuditForceHudVisible() {
        return auditForceHudVisible;
    }

    public static void clearAuditOverrides() {
        auditForceHudVisible = false;
    }

    public static WaypointMarker getLookedAtWaypoint() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            return null;
        }
        Vec3 eye = mc.player.getEyePosition(1.0f);
        Vec3 look = mc.player.getLookAngle().normalize();
        WaypointMarker best = null;
        double bestDot = 0.99;
        for (WaypointMarker marker : waypoints) {
            if (!marker.visible) {
                continue;
            }
            Vec3 toMarker = Vec3.atCenterOf(marker.pos).subtract(eye);
            double distance = toMarker.length();
            if (distance < 1.0e-4 || distance > 128.0) {
                continue;
            }
            double dot = toMarker.normalize().dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = marker;
            }
        }
        return best;
    }

    public static List<WaypointMarker> getWaypoints() {
        return Collections.unmodifiableList(waypoints);
    }

    public static void setWaypointsVisible(boolean visible) {
        waypointsVisible = visible;
    }

    public static boolean areWaypointsVisible() {
        return waypointsVisible;
    }

    public static void showWaypoints() {
        waypointsVisible = true;
    }

    public static void hideWaypoints() {
        waypointsVisible = false;
    }

    public static void showSpecificWaypoint(String path, String name) {
        waypointsVisible = true;
        String fullPath = path + "/" + name;
        hiddenWaypoints.remove(fullPath);
        for (WaypointMarker marker : waypoints) {
            if (marker.path.equals(path) && marker.name.equals(name)) {
                marker.visible = true;
            }
        }
    }

    public static void hideSpecificWaypoint(String path, String name) {
        String fullPath = path + "/" + name;
        hiddenWaypoints.add(fullPath);
        for (WaypointMarker marker : waypoints) {
            if (marker.path.equals(path) && marker.name.equals(name)) {
                marker.visible = false;
            }
        }
    }

    public static void addRedWaypoint(BlockPos pos, String name) {
        addWaypoint(pos, name, Color.RED, 32.0f);
    }

    public static void addGreenWaypoint(BlockPos pos, String name) {
        addWaypoint(pos, name, Color.GREEN, 32.0f);
    }

    public static void addBlueWaypoint(BlockPos pos, String name) {
        addWaypoint(pos, name, Color.BLUE, 32.0f);
    }

    public static void addYellowWaypoint(BlockPos pos, String name) {
        addWaypoint(pos, name, Color.YELLOW, 32.0f);
    }

    public static void addTemporaryWaypoint(BlockPos pos, String name, Color color, int durationTicks) {
        WaypointMarker marker = new WaypointMarker(pos, name, "default", color);
        waypoints.add(marker);
    }

    // ==================== 2. Pure 3D-to-2D Camera Projection & Edge Clamping ====================

    /**
     * Deterministically projects a 3D world position onto the 2D HUD viewport using camera-conjugate
     * transformation and the active perspective projection matrix.
     *
     * <p>When the target lies outside the safe HUD frame ({@code [22..sw-22] x [26..sh-38]}) or behind
     * the camera plane ({@code clip.w <= 0}), computes a sign-preserving continuous directional ray
     * without dividing by negative {@code clip.w} (zero left/right or up/down inversion!) and clamps
     * onto a smooth {@code p = 4} asymmetric superellipse perimeter.</p>
     */
    public static HudWaypointProjection projectWorldToHud(
            double worldX,
            double worldY,
            double worldZ,
            double camX,
            double camY,
            double camZ,
            Quaternionf cameraRotation,
            Matrix4f projectionMatrix,
            int screenW,
            int screenH
    ) {
        int safeW = Math.max(120, screenW);
        int safeH = Math.max(90, screenH);
        float cx = safeW * 0.5f;
        float cy = safeH * 0.5f;

        float left = Math.min(EDGE_MARGIN_X, cx - 8.0f);
        float right = Math.max(cx + 8.0f, safeW - EDGE_MARGIN_X);
        float top = Math.min(EDGE_MARGIN_TOP, cy - 8.0f);
        float bottom = Math.max(cy + 8.0f, safeH - EDGE_MARGIN_BOTTOM);

        double dx = worldX - camX;
        double dy = worldY - camY;
        double dz = worldZ - camZ;
        double distMeters = Math.sqrt(dx * dx + dy * dy + dz * dz);

        Quaternionf invCam = new Quaternionf(cameraRotation).conjugate();
        Vector3f local = invCam.transform(new Vector3f((float) dx, (float) dy, (float) dz));
        Vector4f clip = new Vector4f(local.x, local.y, local.z, 1.0f).mul(projectionMatrix);

        if (clip.w > 1.0e-3f) {
            float invW = 1.0f / clip.w;
            float ndcX = clip.x * invW;
            float ndcY = clip.y * invW;
            float sx = (ndcX * 0.5f + 0.5f) * safeW;
            float sy = (-ndcY * 0.5f + 0.5f) * safeH;

            if (sx >= left && sx <= right && sy >= top && sy <= bottom) {
                float normDx = (sx - cx) / Math.max(1.0f, cx - left);
                float normDy = (sy - cy) / Math.max(1.0f, cy - top);
                float centerNorm = Mth.clamp(Mth.sqrt(normDx * normDx + normDy * normDy), 0.0f, 1.4f);
                float angle = (float) Math.atan2(sy - cy, sx - cx);
                return new HudWaypointProjection(true, sx, sy, angle, distMeters, centerNorm);
            }
        }

        // Sign-preserving screen-space directional ray (C0 continuous across clip.w = 0, never divides by negative w)
        float rayX = clip.x * (0.5f * safeW);
        float rayY = -clip.y * (0.5f * safeH);
        float rayLen = Mth.sqrt(rayX * rayX + rayY * rayY);
        if (rayLen < 1.0e-4f) {
            rayX = 0.0f;
            rayY = 1.0f;
            rayLen = 1.0f;
        }
        float ux = rayX / rayLen;
        float uy = rayY / rayLen;
        float angleRad = (float) Math.atan2(uy, ux);

        float rx = ux >= 0.0f ? (right - cx) : (cx - left);
        float ry = uy >= 0.0f ? (bottom - cy) : (cy - top);
        double ax = Math.abs(ux) / Math.max(1.0f, rx);
        double ay = Math.abs(uy) / Math.max(1.0f, ry);
        double denom4 = Math.pow(ax, 4.0) + Math.pow(ay, 4.0);
        float t = denom4 > 1.0e-12 ? (float) Math.pow(denom4, -0.25) : Math.min(rx, ry);

        float edgeX = Mth.clamp(cx + ux * t, left, right);
        float edgeY = Mth.clamp(cy + uy * t, top, bottom);
        return new HudWaypointProjection(false, edgeX, edgeY, angleRad, distMeters, 1.0f);
    }

    // ==================== 3. 3D World Marker Pass (Strictly Zero 2D / Zero GuiGraphics) ====================

    public static void renderWorldMarkers(
            PoseStack poseStack, MultiBufferSource bufferSource, float partialTick) {
        renderWorldMarkersInternal(poseStack, bufferSource, partialTick);
    }

    public static void renderWorldMarkers(
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            float partialTick,
            GuiGraphics unusedLegacyGuiGraphics
    ) {
        renderWorldMarkersInternal(poseStack, bufferSource, partialTick);
    }

    private static void renderWorldMarkersInternal(
            PoseStack poseStack, MultiBufferSource bufferSource, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if ((!waypointsVisible && !auditForceHudVisible) || mc == null || mc.player == null || mc.level == null) {
            return;
        }
        if (!auditForceHudVisible && SREClientConfig.instance().disableWaypoints) {
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cameraPos = camera.getPosition();
        List<WaypointMarker> sortedWaypoints = new ArrayList<>(waypoints);
        sortedWaypoints.sort((a, b) -> Double.compare(
                b.pos.distSqr(mc.player.blockPosition()),
                a.pos.distSqr(mc.player.blockPosition())
        ));
        for (WaypointMarker marker : sortedWaypoints) {
            if (marker.visible && shouldRenderMarker(marker, cameraPos)) {
                renderMarkerInWorld(mc, poseStack, bufferSource, marker, cameraPos, partialTick);
            }
        }
    }

    private static void renderBeaconBeam(
            PoseStack poseStack, MultiBufferSource multiBufferSource, float f, long l, int i, int j, int k) {
        BeaconRenderer.renderBeaconBeam(poseStack, multiBufferSource, BEAM_LOCATION, f, 1.0F, l, i, j, k, 0.2F, 0.25F);
    }

    private static boolean shouldRenderMarker(WaypointMarker marker, Vec3 cameraPos) {
        double distance = cameraPos.distanceTo(Vec3.atCenterOf(marker.pos));
        return distance < 256.0;
    }

    private static void renderMarkerInWorld(
            Minecraft mc,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            WaypointMarker marker,
            Vec3 cameraPos,
            float partialTick
    ) {
        poseStack.pushPose();
        Vec3 markerPos = Vec3.atCenterOf(marker.pos);
        double renderX = markerPos.x - cameraPos.x;
        double renderY = markerPos.y - cameraPos.y;
        double renderZ = markerPos.z - cameraPos.z;
        poseStack.translate(renderX, renderY, renderZ);
        renderBeaconBeam(
                poseStack, bufferSource, partialTick,
                mc.level.getGameTime(), 0, (int) marker.beamHeight, marker.color.getRGB()
        );
        if (marker.showBeam) {
            renderBeam(poseStack, bufferSource, marker);
        }
        if (marker.showGroundMarker) {
            renderGroundMarker(mc, poseStack, bufferSource, marker);
        }
        if (marker.showBlockHighlight) {
            renderBlockHighlight(mc, poseStack, bufferSource, marker);
        }
        poseStack.popPose();
    }

    private static void renderBeam(
            PoseStack poseStack, MultiBufferSource bufferSource, WaypointMarker marker) {
        float[] rgb = marker.color.getRGBColorComponents(null);
        float red = rgb[0];
        float green = rgb[1];
        float blue = rgb[2];
        float alpha = 0.7f;
        VertexConsumer vertexConsumer = bufferSource.getBuffer(RenderType.beaconBeam(BEAM_LOCATION, true));
        Matrix4f matrix = poseStack.last().pose();
        float height = marker.beamHeight;
        float thickness = marker.beamThickness;
        float halfThickness = thickness / 2.0f;
        boolean lowMotion = SleeperModalChrome.isLowMotion();
        float pulse = lowMotion ? 0.5f : (0.5f + 0.5f * Mth.sin(Util.getMillis() * 0.001f));
        float animatedHeight = height * (0.8f + 0.2f * pulse);
        for (int layer = 0; layer < 3; layer++) {
            float layerOffset = layer * 0.05f;
            float layerAlpha = alpha * (0.6f - layer * 0.15f);
            float layerThickness = halfThickness + layerOffset;
            for (int i = 0; i < 4; i++) {
                float angle = (float) i * Mth.PI / 2.0f;
                float dx = Mth.cos(angle) * layerThickness;
                float dz = Mth.sin(angle) * layerThickness;
                vertexConsumer.addVertex(matrix, -dx, 0, -dz).setColor(red, green, blue, layerAlpha).setUv(0, 1)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880);
                vertexConsumer.addVertex(matrix, -dx, animatedHeight, -dz).setColor(red, green, blue, layerAlpha * 0.3f)
                        .setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880);
                vertexConsumer.addVertex(matrix, dx, animatedHeight, dz).setColor(red, green, blue, layerAlpha * 0.3f)
                        .setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880);
                vertexConsumer.addVertex(matrix, dx, 0, dz).setColor(red, green, blue, layerAlpha).setUv(0, 0)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880);
            }
        }
        renderBeamTopGlow(poseStack, bufferSource, marker, animatedHeight);
    }

    private static void renderBeamTopGlow(
            PoseStack poseStack, MultiBufferSource bufferSource, WaypointMarker marker, float height) {
        poseStack.pushPose();
        poseStack.translate(0, height, 0);
        float[] rgb = marker.color.getRGBColorComponents(null);
        float red = rgb[0];
        float green = rgb[1];
        float blue = rgb[2];
        float alpha = 0.4f;
        VertexConsumer vertexConsumer = bufferSource.getBuffer(RenderType.lightning());
        Matrix4f matrix = poseStack.last().pose();
        int segments = 32;
        float radius = 0.8f;
        for (int i = 0; i < segments; i++) {
            float angle1 = (float) i * 2 * Mth.PI / segments;
            float angle2 = (float) (i + 1) * 2 * Mth.PI / segments;
            float x1 = Mth.cos(angle1) * radius;
            float z1 = Mth.sin(angle1) * radius;
            float x2 = Mth.cos(angle2) * radius;
            float z2 = Mth.sin(angle2) * radius;
            vertexConsumer.addVertex(matrix, 0, 0.01f, 0).setColor(red, green, blue, alpha).setNormal(0, 1, 0);
            vertexConsumer.addVertex(matrix, x1, 0.01f, z1).setColor(red, green, blue, alpha * 0.5f).setNormal(0, 1, 0);
            vertexConsumer.addVertex(matrix, x2, 0.01f, z2).setColor(red, green, blue, alpha * 0.5f).setNormal(0, 1, 0);
        }
        float innerRadius = 0.5f;
        for (int i = 0; i < segments; i++) {
            float angle1 = (float) i * 2 * Mth.PI / segments;
            float angle2 = (float) (i + 1) * 2 * Mth.PI / segments;
            float x1 = Mth.cos(angle1) * innerRadius;
            float z1 = Mth.sin(angle1) * innerRadius;
            float x2 = Mth.cos(angle2) * innerRadius;
            float z2 = Mth.sin(angle2) * innerRadius;
            vertexConsumer.addVertex(matrix, 0, 0.02f, 0).setColor(red, green, blue, alpha * 0.7f).setNormal(0, 1, 0);
            vertexConsumer.addVertex(matrix, x1, 0.02f, z1).setColor(red, green, blue, alpha * 0.3f).setNormal(0, 1, 0);
            vertexConsumer.addVertex(matrix, x2, 0.02f, z2).setColor(red, green, blue, alpha * 0.3f).setNormal(0, 1, 0);
        }
        poseStack.popPose();
    }

    private static void renderBlockHighlight(
            Minecraft mc, PoseStack poseStack, MultiBufferSource bufferSource, WaypointMarker marker) {
        float[] rgb = marker.color.getRGBColorComponents(null);
        float red = rgb[0];
        float green = rgb[1];
        float blue = rgb[2];
        float alpha = 0.4f;
        if (mc.level != null) {
            var blockState = mc.level.getBlockState(marker.pos);
            var shape = blockState.getShape(mc.level, marker.pos);
            if (!shape.isEmpty()) {
                var bounds = shape.bounds();
                VertexConsumer vertexConsumer = bufferSource.getBuffer(RenderType.lines());
                Matrix4f matrix = poseStack.last().pose();
                float offset = SleeperModalChrome.isLowMotion()
                        ? 0.2f
                        : (0.2f + 0.1f * Mth.sin(Util.getMillis() * 0.002f));
                float minX = (float) bounds.minX - offset;
                float minY = (float) bounds.minY - offset;
                float minZ = (float) bounds.minZ - offset;
                float maxX = (float) bounds.maxX + offset;
                float maxY = (float) bounds.maxY + offset;
                float maxZ = (float) bounds.maxZ + offset;

                addBoxLine(vertexConsumer, matrix, minX, minY, minZ, maxX, minY, minZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, maxX, minY, minZ, maxX, minY, maxZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, maxX, minY, maxZ, minX, minY, maxZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, minX, minY, maxZ, minX, minY, minZ, red, green, blue, alpha);

                addBoxLine(vertexConsumer, matrix, minX, maxY, minZ, maxX, maxY, minZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, maxX, maxY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, maxX, maxY, maxZ, minX, maxY, maxZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, minX, maxY, maxZ, minX, maxY, minZ, red, green, blue, alpha);

                addBoxLine(vertexConsumer, matrix, minX, minY, minZ, minX, maxY, minZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, maxX, minY, minZ, maxX, maxY, minZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, maxX, minY, maxZ, maxX, maxY, maxZ, red, green, blue, alpha);
                addBoxLine(vertexConsumer, matrix, minX, minY, maxZ, minX, maxY, maxZ, red, green, blue, alpha);
            }
        }
    }

    private static void addBoxLine(
            VertexConsumer vc,
            Matrix4f matrix,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float r, float g, float b, float a
    ) {
        vc.addVertex(matrix, x0, y0, z0).setColor(r, g, b, a).setNormal(0, 1, 0);
        vc.addVertex(matrix, x1, y1, z1).setColor(r, g, b, a).setNormal(0, 1, 0);
    }

    private static void renderGroundMarker(
            Minecraft mc, PoseStack poseStack, MultiBufferSource bufferSource, WaypointMarker marker) {
        float[] rgb = marker.color.getRGBColorComponents(null);
        float red = rgb[0];
        float green = rgb[1];
        float blue = rgb[2];
        VertexConsumer vertexConsumer = bufferSource.getBuffer(RenderType.LINES);
        Matrix4f matrix = poseStack.last().pose();
        int circleSegments = 32;
        float circleRadius = 1.0f;
        float yOffset = 0.02f;
        for (int i = 0; i < circleSegments; i++) {
            float angle1 = (float) i * 2 * Mth.PI / circleSegments;
            float angle2 = (float) (i + 1) * 2 * Mth.PI / circleSegments;
            float x1 = Mth.cos(angle1) * circleRadius;
            float z1 = Mth.sin(angle1) * circleRadius;
            float x2 = Mth.cos(angle2) * circleRadius;
            float z2 = Mth.sin(angle2) * circleRadius;
            vertexConsumer.addVertex(matrix, x1, yOffset, z1).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
            vertexConsumer.addVertex(matrix, x2, yOffset, z2).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        }
        float innerRadius = 0.8f;
        for (int i = 0; i < circleSegments; i++) {
            float angle1 = (float) i * 2 * Mth.PI / circleSegments;
            float angle2 = (float) (i + 1) * 2 * Mth.PI / circleSegments;
            float x1 = Mth.cos(angle1) * innerRadius;
            float z1 = Mth.sin(angle1) * innerRadius;
            float x2 = Mth.cos(angle2) * innerRadius;
            float z2 = Mth.sin(angle2) * innerRadius;
            vertexConsumer.addVertex(matrix, x1, yOffset, z1).setColor(red, green, blue, 0.6f).setNormal(0, 1, 0);
            vertexConsumer.addVertex(matrix, x2, yOffset, z2).setColor(red, green, blue, 0.6f).setNormal(0, 1, 0);
        }
        float crossSize = 0.9f;
        float borderWidth = 0.08f;
        vertexConsumer.addVertex(matrix, -crossSize, yOffset, -borderWidth).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, crossSize, yOffset, -borderWidth).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, crossSize, yOffset, borderWidth).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, -crossSize, yOffset, borderWidth).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, -borderWidth, yOffset, -crossSize).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, borderWidth, yOffset, -crossSize).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, borderWidth, yOffset, crossSize).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, -borderWidth, yOffset, crossSize).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        renderDirectionIndicator(mc, poseStack, bufferSource, marker);
    }

    private static void renderDirectionIndicator(
            Minecraft mc, PoseStack poseStack, MultiBufferSource bufferSource, WaypointMarker marker) {
        if (mc.player == null) {
            return;
        }
        Vec3 playerPos = mc.player.position();
        Vec3 markerPos = Vec3.atCenterOf(marker.pos);
        Vec3 diff = markerPos.subtract(playerPos);
        if (diff.lengthSqr() < 1.0e-6) {
            return;
        }
        Vec3 direction = diff.normalize();
        float angle = (float) Math.atan2(direction.z, direction.x);
        poseStack.pushPose();
        poseStack.translate(0, 0.05f, 0);
        poseStack.mulPose(new Quaternionf().rotateY(-angle));
        float[] rgb = marker.color.getRGBColorComponents(null);
        float red = rgb[0];
        float green = rgb[1];
        float blue = rgb[2];
        VertexConsumer vertexConsumer = bufferSource.getBuffer(RenderType.LINES);
        Matrix4f matrix = poseStack.last().pose();
        float arrowSize = 0.4f;
        float headSize = 0.15f;
        vertexConsumer.addVertex(matrix, 0, 0, 0).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, arrowSize, 0, 0).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, arrowSize - headSize, -headSize, 0).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, arrowSize, 0, 0).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, arrowSize, 0, 0).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        vertexConsumer.addVertex(matrix, arrowSize - headSize, headSize, 0).setColor(red, green, blue, 1.0f).setNormal(0, 1, 0);
        poseStack.popPose();
    }

    // ==================== 4. 2D Nocturnal HUD Wayfinder Pass ====================

    public static void renderHUD(GuiGraphics g, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if ((!waypointsVisible && !auditForceHudVisible)
                || mc == null || mc.player == null || mc.level == null || mc.font == null) {
            return;
        }
        if (mc.options != null && mc.options.hideGui && !auditForceHudVisible) {
            return;
        }
        if (mc.screen != null && !(mc.screen instanceof ChatScreen)) {
            return;
        }
        if ((!auditForceHudVisible && SREClientConfig.instance().disableWaypoints) || waypoints.isEmpty()) {
            return;
        }

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = camera.getPosition();
        Quaternionf camRot = camera.rotation();
        double fov = mc.options != null ? mc.options.fov().get() : 70.0;
        Matrix4f projMatrix = mc.gameRenderer.getProjectionMatrix(fov);

        List<ProjectedHudEntry> inViewList = new ArrayList<>();
        List<ProjectedHudEntry> offScreenList = new ArrayList<>();

        for (WaypointMarker marker : waypoints) {
            if (!marker.visible || marker.pos == null) {
                continue;
            }
            Vec3 anchor = Vec3.atCenterOf(marker.pos).add(0.0, HUD_BEACON_Y_OFFSET, 0.0);
            HudWaypointProjection proj = projectWorldToHud(
                    anchor.x, anchor.y, anchor.z,
                    camPos.x, camPos.y, camPos.z,
                    camRot, projMatrix, screenW, screenH
            );
            int rawRgb = marker.color != null ? marker.color.getRGB() : 0xFFE0A445;
            int liftedJewel = NocturnalUiMotion.liftColorHsl(rawRgb, 0.56f, 0.60f, 0.88f);
            ProjectedHudEntry entry = new ProjectedHudEntry(marker, proj, liftedJewel);
            if (proj.inView()) {
                inViewList.add(entry);
            } else {
                offScreenList.add(entry);
            }
        }

        boolean lowMotion = SleeperModalChrome.isLowMotion();
        float pulse = lowMotion ? 1.0f : (0.86f + 0.14f * Mth.sin(Util.getMillis() * 0.0042f));

        // 1) Off-screen directional edge chevrons + 1.0f monospace distance micro-pills
        offScreenList.sort(Comparator.comparingDouble((ProjectedHudEntry e) -> e.projection().distanceMeters()).reversed());
        for (ProjectedHudEntry entry : offScreenList) {
            drawOffscreenEdgeBeacon(g, mc.font, entry, screenW, screenH);
        }

        // 2) In-view diamond reticles + clutter-attenuated 1.0f name & distance micro-tags
        inViewList.sort(Comparator.comparingDouble(e -> e.projection().centerNormalizedOffset()));
        List<ProjectedHudEntry> labelWinners = new ArrayList<>(inViewList.size());
        for (ProjectedHudEntry candidate : inViewList) {
            boolean crowded = false;
            for (ProjectedHudEntry accepted : labelWinners) {
                float dx = candidate.projection().screenX() - accepted.projection().screenX();
                float dy = candidate.projection().screenY() - accepted.projection().screenY();
                if (dx * dx + dy * dy < 38.0f * 38.0f) {
                    crowded = true;
                    break;
                }
            }
            if (!crowded) {
                labelWinners.add(candidate);
            }
        }

        inViewList.sort(Comparator.comparingDouble((ProjectedHudEntry e) -> e.projection().distanceMeters()).reversed());
        for (ProjectedHudEntry entry : inViewList) {
            boolean primaryInCluster = labelWinners.contains(entry);
            drawInViewReticleAndTag(g, mc.font, entry, primaryInCluster, pulse, screenW, screenH);
        }
    }

    private static void drawInViewReticleAndTag(
            GuiGraphics g,
            Font font,
            ProjectedHudEntry entry,
            boolean primaryInCluster,
            float pulse,
            int screenW,
            int screenH
    ) {
        WaypointMarker marker = entry.marker();
        HudWaypointProjection proj = entry.projection();
        int jewel = entry.liftedJewelArgb();

        float sx = proj.screenX();
        float sy = proj.screenY();
        float alphaWeight = primaryInCluster ? 1.0f : 0.56f;

        NocturnalUiMotion.pushUiAlpha(alphaWeight);
        try {
            VectorBatch geo = VectorBatch.begin(g);
            int halo = TrainHudChrome.withFixedAlpha(jewel, Math.round(0x36 * pulse));
            geo.diamond(sx, sy, 7.6f, 7.6f, halo);
            geo.diamond(sx, sy + 0.75f, 5.9f, 5.9f, 0x72000000);
            geo.diamond(sx, sy, 5.6f, 5.6f, 0xF0080D1B);
            geo.hollowDiamond(sx, sy, 5.6f, 5.6f, 0.95f, NocturnalUiMotion.BRASS_HI);
            // 4 delicate cardinal brass reticle ticks
            geo.line(sx - 8.4f, sy, sx - 6.3f, sy, 0.85f, NocturnalUiMotion.BRASS);
            geo.line(sx + 6.3f, sy, sx + 8.4f, sy, 0.85f, NocturnalUiMotion.BRASS);
            geo.line(sx, sy - 8.4f, sx, sy - 6.3f, 0.85f, NocturnalUiMotion.BRASS_HI);
            geo.line(sx, sy + 6.3f, sx, sy + 8.4f, 0.85f, NocturnalUiMotion.BRASS_DIM);
            // Faceted jewel core
            geo.diamond(sx, sy, 2.7f, 2.7f, jewel);
            geo.diamond(sx - 0.55f, sy - 0.55f, 0.95f, 0.95f, 0xD8FFFFFF);
            geo.end();

            if (!primaryInCluster || (!marker.showLabel && !marker.showDistance)) {
                return;
            }

            String cleanName = (marker.showLabel && marker.name != null && !marker.name.isBlank())
                    ? SleeperModalChrome.truncatePlain(font, TrainHudChrome.cleanPlainText(Component.literal(marker.name)), 108)
                    : "";
            String distStr = marker.showDistance
                    ? (Math.round(proj.distanceMeters()) + "m")
                    : "";

            int nameW = cleanName.isEmpty() ? 0 : font.width(cleanName);
            int distW = distStr.isEmpty() ? 0 : NocturnalUiMotion.monospaceWidth(font, distStr);
            String dotSep = "\u00B7";
            int dotW = (!cleanName.isEmpty() && !distStr.isEmpty()) ? (font.width(dotSep) + 6) : 0;
            int contentW = nameW + dotW + distW;
            if (contentW <= 0) {
                return;
            }

            int pillW = contentW + 14;
            int pillH = 14;
            int pillX = Mth.clamp(Math.round(sx - pillW * 0.5f), 6, Math.max(6, screenW - pillW - 6));
            int pillY = Mth.clamp(Math.round(sy + 9.0f), 22, Math.max(22, screenH - 36 - pillH));

            VectorBatch pillGeo = VectorBatch.begin(g);
            pillGeo.fillChamferGradientOctagon(pillX, pillY, pillW, pillH, 2.2f, 0xEE121C32, 0xF6090F1D);
            pillGeo.rect(
                    pillX + 2.6f, pillY + 0.85f,
                    pillX + pillW - 2.6f, pillY + 1.55f,
                    TrainHudChrome.withFixedAlpha(jewel, 0x38)
            );
            pillGeo.strokeChamferOctagonRing(
                    pillX, pillY, pillW, pillH,
                    2.2f, 0.85f,
                    NocturnalUiMotion.BRASS_HI,
                    TrainHudChrome.lerpColor(NocturnalUiMotion.BRASS, jewel, 0.35f),
                    NocturnalUiMotion.BRASS_DIM
            );
            pillGeo.diamond(pillX + 5.2f, pillY + pillH * 0.5f, 1.7f, 1.7f, jewel);
            pillGeo.end();

            int textX = pillX + 9;
            int textY = pillY + (pillH - 8) / 2;
            if (!cleanName.isEmpty()) {
                NocturnalUiMotion.drawSafeString(
                        g, font, cleanName,
                        textX, textY,
                        SleeperModalChrome.TEXT_CHAMPAGNE,
                        true
                );
                textX += nameW;
                if (!distStr.isEmpty()) {
                    NocturnalUiMotion.drawSafeString(
                            g, font, dotSep,
                            textX + 3, textY,
                            SleeperModalChrome.BRASS,
                            false
                    );
                    textX += dotW;
                }
            }
            if (!distStr.isEmpty()) {
                NocturnalUiMotion.drawMonospaceString(
                        g, font, distStr,
                        textX, textY,
                        jewel,
                        false
                );
            }
        } finally {
            NocturnalUiMotion.popUiAlpha();
        }
    }

    private static void drawOffscreenEdgeBeacon(
            GuiGraphics g,
            Font font,
            ProjectedHudEntry entry,
            int screenW,
            int screenH
    ) {
        WaypointMarker marker = entry.marker();
        HudWaypointProjection proj = entry.projection();
        int jewel = entry.liftedJewelArgb();

        float ex = proj.screenX();
        float ey = proj.screenY();
        float angle = proj.edgeAngleRad();
        float ux = Mth.cos(angle);
        float uy = Mth.sin(angle);
        float px = -uy;
        float py = ux;

        // Outer dark obsidian silhouette plate so antique-brass wings pop cleanly on bright oak planks or dark sky
        float bTipX = ex + ux * 10.6f;
        float bTipY = ey + uy * 10.6f;
        float bLeftX = ex - ux * 4.8f + px * 7.0f;
        float bLeftY = ey - uy * 4.8f + py * 7.0f;
        float bRightX = ex - ux * 4.8f - px * 7.0f;
        float bRightY = ey - uy * 4.8f - py * 7.0f;
        float bNotchX = ex - ux * 2.1f;
        float bNotchY = ey - uy * 2.1f;

        float tipX = ex + ux * 9.3f;
        float tipY = ey + uy * 9.3f;
        float leftWingX = ex - ux * 3.9f + px * 5.8f;
        float leftWingY = ey - uy * 3.9f + py * 5.8f;
        float rightWingX = ex - ux * 3.9f - px * 5.8f;
        float rightWingY = ey - uy * 3.9f - py * 5.8f;
        float notchX = ex - ux * 1.2f;
        float notchY = ey - uy * 1.2f;

        VectorBatch geo = VectorBatch.begin(g);
        geo.tri(bTipX, bTipY, 0xD8050811, bLeftX, bLeftY, 0xD8050811, bNotchX, bNotchY, 0xD8050811);
        geo.tri(bTipX, bTipY, 0xD8050811, bNotchX, bNotchY, 0xD8050811, bRightX, bRightY, 0xD8050811);

        // Articulated dual-wing antique-brass housing
        geo.tri(
                tipX, tipY, NocturnalUiMotion.BRASS_HI,
                leftWingX, leftWingY, NocturnalUiMotion.BRASS_HI,
                notchX, notchY, NocturnalUiMotion.BRASS
        );
        geo.tri(
                tipX, tipY, NocturnalUiMotion.BRASS,
                notchX, notchY, NocturnalUiMotion.BRASS_DIM,
                rightWingX, rightWingY, NocturnalUiMotion.BRASS_DIM
        );

        // HSL-lifted jewel core arrowhead
        float iTipX = ex + ux * 6.8f;
        float iTipY = ey + uy * 6.8f;
        float iLeftX = ex - ux * 2.4f + px * 3.6f;
        float iLeftY = ey - uy * 2.4f + py * 3.6f;
        float iRightX = ex - ux * 2.4f - px * 3.6f;
        float iRightY = ey - uy * 2.4f - py * 3.6f;
        float iNotchX = ex - ux * 0.35f;
        float iNotchY = ey - uy * 0.35f;
        int jewelShade = TrainHudChrome.lerpColor(jewel, 0xFF070B16, 0.32f);

        geo.tri(iTipX, iTipY, jewel, iLeftX, iLeftY, jewel, iNotchX, iNotchY, jewel);
        geo.tri(iTipX, iTipY, jewel, iNotchX, iNotchY, jewelShade, iRightX, iRightY, jewelShade);
        geo.diamond(ex + ux * 2.2f, ey + uy * 2.2f, 1.25f, 1.25f, 0xD8FFFFFF);
        geo.end();

        if (!marker.showDistance) {
            return;
        }

        String distText = Math.round(proj.distanceMeters()) + "m";
        int monoW = NocturnalUiMotion.monospaceWidth(font, distText);
        int pillW = monoW + 13;
        int pillH = 13;

        float pillCx = ex - ux * (11.5f + pillW * 0.44f);
        float pillCy = ey - uy * 13.5f;
        int pillX = Mth.clamp(Math.round(pillCx - pillW * 0.5f), 6, Math.max(6, screenW - pillW - 6));
        int pillY = Mth.clamp(Math.round(pillCy - pillH * 0.5f), 22, Math.max(22, screenH - 36 - pillH));

        VectorBatch pillGeo = VectorBatch.begin(g);
        pillGeo.fillChamferGradientOctagon(pillX, pillY, pillW, pillH, 2.0f, 0xEE121C32, 0xF6090F1D);
        pillGeo.strokeChamferOctagonRing(
                pillX, pillY, pillW, pillH,
                2.0f, 0.80f,
                NocturnalUiMotion.BRASS_HI,
                TrainHudChrome.withFixedAlpha(jewel, 0xB8),
                NocturnalUiMotion.BRASS_DIM
        );
        pillGeo.diamond(pillX + 4.5f, pillY + pillH * 0.5f, 1.45f, 1.45f, jewel);
        pillGeo.end();

        NocturnalUiMotion.drawMonospaceString(
                g, font, distText,
                pillX + 8,
                pillY + (pillH - 8) / 2,
                jewel,
                false
        );
    }
}
