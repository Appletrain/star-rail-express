// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.screen.WaypointHUD;
import io.wifi.starrailexpress.client.gui.screen.WaypointHUD.HudWaypointProjection;
import io.wifi.starrailexpress.client.gui.screen.WaypointManageScreen;
import io.wifi.starrailexpress.client.gui.screen.WaypointManageScreen.WaypointLedgerLayout;
import io.wifi.starrailexpress.client.util.TaskInstinctManager;
import io.wifi.starrailexpress.client.util.TaskInstinctManager.FacilityCategory;
import org.agmas.noellesroles.client.screen.FilterSelectionScreen;
import org.agmas.noellesroles.client.screen.FilterSelectionScreen.WayfinderLayout;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Round05WayfinderLayoutTest {

    private static final int[][] RESOLUTIONS = {
            {960, 540},
            {854, 480},
            {640, 360},
            {480, 270},
            {427, 240}
    };

    /** Rightmost pixel of the procedural magnifying glass handle relative to {@code searchWell.x()} (8.5 + 4.4 + 0.53). */
    private static final float MAGNIFIER_HANDLE_RIGHT_REL = 13.45f;

    @AfterEach
    void cleanupAuditState() {
        SleeperModalChrome.clearAuditSeek();
        SleeperModalChrome.setLowMotionSupplier(null);
        TaskInstinctManager.resetMandatoryDefaults();
        WaypointHUD.clearAuditOverrides();
        WaypointHUD.clearAllWaypoints();
        WaypointHUD.setWaypointsVisible(true);
    }

    @Test
    void filterSelectionWayfinderClearsHotbarMaintainsSearchMagnifierGapAndFitsActionButtons() {
        for (int[] res : RESOLUTIONS) {
            int sw = res[0];
            int sh = res[1];
            int minTop = sh <= 250 ? 10 : 18;

            WayfinderLayout wl = FilterSelectionScreen.solveWayfinderLayout(sw, sh, 4, true, true);
            Rect panel = wl.panel();

            assertTrue(panel.x() >= 8 && panel.right() <= sw - 8,
                    "Wayfinder panel horizontal bounds must fit inside " + sw + "x" + sh);
            assertTrue(panel.y() >= minTop && panel.bottom() <= sh - 28,
                    "Wayfinder panel [" + panel.y() + ".." + panel.bottom() + "] must clear top HUD and "
                            + "bottom 22px brass hotbar (<=" + (sh - 28) + ") at " + sw + "x" + sh);

            assertEquals(SleeperModalChrome.HEADER_HEIGHT, wl.header().h());
            assertNotNull(wl.noticeRibbon());
            assertTrue(wl.noticeRibbon().right() + 4 <= wl.counterBadge().x(),
                    "Mandatory notice ribbon and live counter badge must never overlap at " + sw + "x" + sh);
            assertTrue(wl.searchWell().y() > wl.noticeRibbon().bottom());

            // [R05-D4a] Search EditBox text start must maintain >= 6px breathing gap after magnifying glass handle
            float magnifierRight = wl.searchWell().x() + MAGNIFIER_HANDLE_RIGHT_REL;
            float gapPx = wl.searchEditBox().x() - magnifierRight;
            assertTrue(gapPx >= 6.0f,
                    "Search EditBox text start must keep >= 6px breathing gap after magnifier handle (got " + gapPx + "px)");
            assertTrue(wl.searchEditBox().right() <= wl.searchClearHit().x() - 2,
                    "Search EditBox right edge must not collide with clear [x] hit target");

            List<Rect> caps = wl.categoryCapsules();
            assertEquals(4, caps.size());
            for (int i = 0; i < caps.size(); i++) {
                Rect cap = caps.get(i);
                assertTrue(cap.w() >= 88, "Category capsule " + i + " must fit label + count at " + sw + "x" + sh);
                assertTrue(cap.y() > wl.searchWell().bottom() && cap.bottom() < wl.tray().y());
                if (i > 0) {
                    assertTrue(cap.x() >= caps.get(i - 1).right() + 4);
                }
            }

            int maxScroll = wl.maxScrollY(22);
            assertTrue(maxScroll > 0,
                    "22 default task facilities must scroll cleanly inside viewport at " + sw + "x" + sh);
            int scrolledRowRight = wl.viewport().x() + FilterSelectionScreen.computeWayfinderRowWidth(wl, maxScroll);
            assertTrue(wl.scrollbarRail().x() - scrolledRowRight >= 4,
                    "Scrolled facility rows must keep >= 4px dark velvet channel before scrollbar at " + sw + "x" + sh);

            // 5 bottom multi-select buttons: zero overlap and wide enough for zh_cn / zh_tw / en_us without ".."
            Rect bAll = wl.selectAllBtn();
            Rect bInv = wl.invertBtn();
            Rect bNone = wl.deselectAllBtn();
            Rect bCancel = wl.cancelBtn();
            Rect bConfirm = wl.confirmBtn();
            assertNotNull(bAll);
            assertNotNull(bInv);
            assertNotNull(bNone);

            assertTrue(bAll.y() > wl.tray().bottom() && bConfirm.bottom() < panel.bottom());
            assertTrue(bAll.right() + 4 <= bInv.x());
            assertTrue(bInv.right() + 4 <= bNone.x());
            assertTrue(bNone.right() + 5 <= bCancel.x());
            assertTrue(bCancel.right() + 4 <= bConfirm.x());
            assertTrue(bConfirm.right() <= panel.right() - 10);

            assertTrue(bAll.w() >= 64, "Select All button must fit 'Select All' / '全选' without '..' at " + sw + "x" + sh);
            assertTrue(bInv.w() >= 56, "Invert button must fit 'Invert' / '反选' without '..' at " + sw + "x" + sh);
            assertTrue(bNone.w() >= 74, "Deselect All button must fit 'Deselect All' / '全不选' without '..' at " + sw + "x" + sh);
            assertTrue(bCancel.w() >= 64, "Cancel button must fit 'Cancel' / '取消' without '..' at " + sw + "x" + sh);
            assertTrue(bConfirm.w() >= 88, "Primary Save & Apply button must fit 'Save & Apply' / '保存生效' + dual brass diamonds at " + sw + "x" + sh);

            // Single-select flat fallback without categories or notice
            WayfinderLayout single = FilterSelectionScreen.solveWayfinderLayout(sw, sh, 0, false, false);
            assertNull(single.noticeRibbon());
            assertTrue(single.categoryCapsules().isEmpty());
            assertNull(single.selectAllBtn());
            assertNull(single.invertBtn());
            assertNull(single.deselectAllBtn());
            assertTrue(single.searchWell().right() + 4 <= single.counterBadge().x());
            assertTrue(single.searchEditBox().x() - (single.searchWell().x() + MAGNIFIER_HANDLE_RIGHT_REL) >= 6.0f);
            assertTrue(single.cancelBtn().right() + 8 <= single.confirmBtn().x());
            assertTrue(single.panel().bottom() <= sh - 28);
        }
    }

    @Test
    void categoryCapsuleSlidingIndicatorSnapsOnFrameZeroNeverZeroZero() {
        for (int[] res : RESOLUTIONS) {
            WayfinderLayout wl = FilterSelectionScreen.solveWayfinderLayout(res[0], res[1], 4, true, true);
            Rect cap0 = wl.categoryCapsules().get(0);
            Rect cap2 = wl.categoryCapsules().get(2);

            Spring1D sx = new Spring1D(0.0f);
            Spring1D sw = new Spring1D(0.0f);
            assertTrue(FilterSelectionScreen.syncCategoryIndicatorSprings(wl, 0, sx, sw, false, 0.016f),
                    "Outside-rail (0, 0) springs must snap immediately onto capsule 0 on frame 0");
            assertEquals((float) cap0.x(), sx.pos(), 1.0e-4f);
            assertEquals((float) cap0.w(), sw.pos(), 1.0e-4f);

            // Switching to capsule 2 with snapImmediate = false glides smoothly inside capsule rail
            assertTrue(FilterSelectionScreen.syncCategoryIndicatorSprings(wl, 2, sx, sw, false, 0.016f));
            assertTrue(sx.pos() > cap0.x() && sx.pos() < cap2.x(),
                    "Live category switch must glide smoothly toward target capsule");

            // F6 low-motion / audit-frozen (snapImmediate = true) snaps immediately to target capsule
            assertTrue(FilterSelectionScreen.syncCategoryIndicatorSprings(wl, 2, sx, sw, true, 0.016f));
            assertEquals((float) cap2.x(), sx.pos(), 1.0e-4f);
            assertEquals((float) cap2.w(), sw.pos(), 1.0e-4f);
        }
    }

    @Test
    void taskInstinctMandatoryLocksSortFirstAndHslBeaconColorsPreserveHueAndSilverNeutrality() {
        // [R05-D4b] 22 entries including mandatory IDs 13 (Emergency Sabotage) and 24 (Emergency Bell)
        assertEquals(22, TaskInstinctManager.TASK_INSTINCTS.size());
        assertTrue(TaskInstinctManager.isTaskInstinctTypeMandatory(TaskInstinctManager.TYPE_EMERGENCY_SABOTAGE),
                "Emergency Sabotage Repair (ID 13) must be mandatory/locked by default");
        assertTrue(TaskInstinctManager.isTaskInstinctTypeMandatory(TaskInstinctManager.TYPE_EMERGENCY_BELL),
                "Emergency Assembly Bell (ID 24) must be mandatory/locked by default");
        assertTrue(TaskInstinctManager.isTaskInstinctTypeShowable(TaskInstinctManager.TYPE_EMERGENCY_SABOTAGE));
        assertTrue(TaskInstinctManager.isTaskInstinctTypeShowable(TaskInstinctManager.TYPE_EMERGENCY_BELL));
        assertFalse(TaskInstinctManager.isTaskInstinctTypeMandatory(1));

        // Verify mandatory locked entries sort to rows 0 and 1 ahead of unlocked entries (-1, 1, 2, ...)
        List<Integer> orderedIds = new ArrayList<>(TaskInstinctManager.TASK_INSTINCTS.keySet());
        orderedIds.sort(TaskInstinctManager::compareWayfinderEntryOrder);
        assertEquals(TaskInstinctManager.TYPE_EMERGENCY_SABOTAGE, orderedIds.get(0));
        assertEquals(TaskInstinctManager.TYPE_EMERGENCY_BELL, orderedIds.get(1));
        assertEquals(-1, orderedIds.get(2));

        assertEquals(FacilityCategory.FACILITIES, TaskInstinctManager.classifyFacilityCategory(-1));
        assertEquals(FacilityCategory.NEEDS, TaskInstinctManager.classifyFacilityCategory(1));
        assertEquals(FacilityCategory.NEEDS, TaskInstinctManager.classifyFacilityCategory(4));
        assertEquals(FacilityCategory.FACILITIES, TaskInstinctManager.classifyFacilityCategory(11));
        assertEquals(FacilityCategory.MAINTENANCE,
                TaskInstinctManager.classifyFacilityCategory(TaskInstinctManager.TYPE_EMERGENCY_SABOTAGE));
        assertEquals(FacilityCategory.FACILITIES,
                TaskInstinctManager.classifyFacilityCategory(TaskInstinctManager.TYPE_EMERGENCY_BELL));
        assertEquals(FacilityCategory.MAINTENANCE, TaskInstinctManager.classifyFacilityCategory(16));
        assertEquals(FacilityCategory.MAINTENANCE, TaskInstinctManager.classifyFacilityCategory(18));
        assertEquals(FacilityCategory.MAINTENANCE, TaskInstinctManager.classifyFacilityCategory(25));

        // Dark green Transport Start (0x009632) lifts to luminous emerald (>= 0.55 lightness) preserving green hue
        int transportStart = TaskInstinctManager.resolveFacilityBeaconColor(18);
        float[] greenHsl = NocturnalUiMotion.rgbToHsl(transportStart);
        assertTrue(greenHsl[2] >= 0.55f, "Dark transport-start green must lift to readable lightness on dark velvet");
        assertTrue(greenHsl[0] > 0.28f && greenHsl[0] < 0.44f, "Transport-start hue must remain green");

        // Dust (0xC0C0C0) must stay neutral silver without inventing chromatic saturation
        int dustSilver = TaskInstinctManager.resolveFacilityBeaconColor(17);
        float[] silverHsl = NocturnalUiMotion.rgbToHsl(dustSilver);
        assertTrue(silverHsl[1] < 0.05f, "Achromatic silver dust chip must not gain artificial saturation");
        assertTrue(silverHsl[2] >= 0.70f);
    }

    @Test
    void waypointManageLedgerLayoutClearsHotbarAndMaintainsScrollbarVelvetChannelAcrossResolutions() {
        for (int[] res : RESOLUTIONS) {
            int sw = res[0];
            int sh = res[1];
            int minTop = sh <= 250 ? 10 : 18;

            WaypointLedgerLayout ll = WaypointManageScreen.solveWaypointLedgerLayout(sw, sh);
            Rect panel = ll.panel();

            assertTrue(panel.x() >= 8 && panel.right() <= sw - 8);
            assertTrue(panel.y() >= minTop && panel.bottom() <= sh - 28,
                    "Waypoint ledger [" + panel.y() + ".." + panel.bottom() + "] must clear bottom 22px brass hotbar "
                            + "(<=" + (sh - 28) + ") at " + sw + "x" + sh);

            assertTrue(ll.subtitleBar().right() + 4 <= ll.summaryBadge().x(),
                    "Subtitle ribbon and route/beacon summary badge must never overlap at " + sw + "x" + sh);
            assertTrue(ll.tray().y() > ll.subtitleBar().bottom());
            assertTrue(ll.viewport().right() < ll.scrollbarRail().x());

            // [R05-D4c] When maxScroll > 0, row right edge must leave >= 4px (exact 6px) dark velvet channel to scrollbar
            int scrolledRowW = WaypointManageScreen.computeLedgerRowWidth(ll, 48);
            int scrolledRowRight = ll.viewport().x() + scrolledRowW;
            int scrollbarGap = ll.scrollbarRail().x() - scrolledRowRight;
            assertTrue(scrollbarGap >= 4,
                    "Scrolled waypoint group/item rows must maintain >= 4px channel to scrollbar (got "
                            + scrollbarGap + "px at " + sw + "x" + sh + ")");
            assertEquals(ll.viewport().w(), WaypointManageScreen.computeLedgerRowWidth(ll, 0),
                    "Unscrolled waypoint ledger rows use full viewport width");

            assertTrue(ll.groupDeleteBtnW() >= 74,
                    "Group delete button must fit 'Delete Group' / '删整组' without '..'");
            assertTrue(ll.pointDeleteBtnW() >= 52,
                    "Point delete button must fit 'Delete' / '删除' without '..'");
            assertTrue(ll.bottomCloseBtn().y() > ll.tray().bottom() && ll.bottomCloseBtn().bottom() < panel.bottom());
        }
    }

    @Test
    void waypointHudProjectionAndAuditVisibilityPreserveBehindCameraSignsAndSafeMargins() {
        // [R05-D1] Verify deterministic audit force-visible latch overrides prior setWaypointsVisible(false)
        WaypointHUD.setWaypointsVisible(false);
        assertFalse(WaypointHUD.areWaypointsVisible());
        WaypointHUD.setAuditForceHudVisible(true);
        assertTrue(WaypointHUD.areWaypointsVisible());
        assertTrue(WaypointHUD.isAuditForceHudVisible());
        WaypointHUD.clearAuditOverrides();
        assertFalse(WaypointHUD.isAuditForceHudVisible());

        for (int[] res : new int[][]{{640, 360}, {480, 270}}) {
            int sw = res[0];
            int sh = res[1];
            float cx = sw * 0.5f;
            float cy = sh * 0.5f;
            Matrix4f proj = new Matrix4f().setPerspective(
                    (float) Math.toRadians(70.0), (float) sw / (float) sh, 0.05f, 512.0f);
            // Identity camera looks along -Z (+X right, +Y up)
            Quaternionf camIdentity = new Quaternionf();

            // 1) Dead-ahead (-Z) in-view marker projects to exact screen center
            HudWaypointProjection center = WaypointHUD.projectWorldToHud(
                    0.0, 0.0, -20.0, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            assertTrue(center.inView());
            assertEquals(cx, center.screenX(), 0.05f);
            assertEquals(cy, center.screenY(), 0.05f);
            assertEquals(20.0, center.distanceMeters(), 1.0e-4);

            // 2) Far off-screen right (+X, -Z) clamps to right safe margin (sw - 22)
            HudWaypointProjection offRight = WaypointHUD.projectWorldToHud(
                    45.0, 0.0, -10.0, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            assertFalse(offRight.inView());
            assertEquals(sw - WaypointHUD.EDGE_MARGIN_X, offRight.screenX(), 0.25f);
            assertEquals(cy, offRight.screenY(), 0.25f);

            // 3) Behind-camera right (+X > 0, +Z > 0 where clip.w < 0): MUST stay on RIGHT half (zero sign inversion!)
            HudWaypointProjection behindRight = WaypointHUD.projectWorldToHud(
                    15.0, 0.0, 25.0, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            assertFalse(behindRight.inView());
            assertTrue(behindRight.screenX() > cx + 80.0f,
                    "Behind-camera right waypoint must NEVER invert to left edge! Got x=" + behindRight.screenX());
            assertEquals(sw - WaypointHUD.EDGE_MARGIN_X, behindRight.screenX(), 0.25f);

            // 4) Behind-camera left (-X < 0, +Z > 0 where clip.w < 0): MUST stay on LEFT half
            HudWaypointProjection behindLeft = WaypointHUD.projectWorldToHud(
                    -15.0, 0.0, 25.0, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            assertFalse(behindLeft.inView());
            assertEquals(WaypointHUD.EDGE_MARGIN_X, behindLeft.screenX(), 0.25f);

            // 5) Behind-camera above (+Y > 0, +Z > 0): MUST clamp to TOP safe margin (26px clearing top HUD plaques)
            HudWaypointProjection behindTop = WaypointHUD.projectWorldToHud(
                    0.0, 18.0, 22.0, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            assertFalse(behindTop.inView());
            assertEquals(WaypointHUD.EDGE_MARGIN_TOP, behindTop.screenY(), 0.25f);

            // 6) Dead-behind camera optical axis (0, 0, +30): deterministic bottom-center turn-around pointer, zero NaN
            HudWaypointProjection deadBehind = WaypointHUD.projectWorldToHud(
                    0.0, 0.0, 30.0, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            assertFalse(deadBehind.inView());
            assertFalse(Float.isNaN(deadBehind.screenX()) || Float.isNaN(deadBehind.screenY()));
            assertEquals(cx, deadBehind.screenX(), 0.25f);
            assertEquals(sh - WaypointHUD.EDGE_MARGIN_BOTTOM, deadBehind.screenY(), 0.25f);

            // 7) C0 continuity across clip.w = 0 lateral plane (z = -0.05 -> z = 0.0 -> z = +0.05 at x = +12, y = +5)
            HudWaypointProjection justFront = WaypointHUD.projectWorldToHud(
                    12.0, 5.0, -0.05, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            HudWaypointProjection exactPlane = WaypointHUD.projectWorldToHud(
                    12.0, 5.0, 0.0, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            HudWaypointProjection justBehind = WaypointHUD.projectWorldToHud(
                    12.0, 5.0, 0.05, 0.0, 0.0, 0.0, camIdentity, proj, sw, sh);
            assertEquals(justFront.screenX(), exactPlane.screenX(), 0.5f);
            assertEquals(exactPlane.screenX(), justBehind.screenX(), 0.5f);
            assertEquals(justFront.screenY(), exactPlane.screenY(), 0.5f);
            assertEquals(exactPlane.screenY(), justBehind.screenY(), 0.5f);
        }
    }

    @Test
    void bytecodeVerifiesZero2dCallsInRenderWorldMarkersZeroFractionalScalingAndZeroHardcodedWaypointCjk() throws Exception {
        ClassLoader cl = Round05WayfinderLayoutTest.class.getClassLoader();

        // 1) Inspect WaypointHUD: zero GuiGraphics usage reachable from renderWorldMarkers
        ClassNode hudClass = loadClassNode(cl, "io/wifi/starrailexpress/client/gui/screen/WaypointHUD.class");
        Map<String, MethodNode> hudMethods = new HashMap<>();
        for (MethodNode mn : hudClass.methods) {
            hudMethods.put(mn.name + mn.desc, mn);
        }

        Queue<MethodNode> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        for (MethodNode mn : hudClass.methods) {
            if ("renderWorldMarkers".equals(mn.name)) {
                queue.add(mn);
                visited.add(mn.name + mn.desc);
            }
        }
        assertFalse(queue.isEmpty(), "WaypointHUD#renderWorldMarkers must exist");

        while (!queue.isEmpty()) {
            MethodNode current = queue.poll();
            for (AbstractInsnNode insn : current.instructions) {
                if (insn instanceof TypeInsnNode typeInsn) {
                    assertFalse("net/minecraft/client/gui/GuiGraphics".equals(typeInsn.desc),
                            "WaypointHUD#" + current.name + " must NEVER instantiate GuiGraphics during 3D world pass");
                }
                if (insn instanceof MethodInsnNode call) {
                    assertFalse("net/minecraft/client/gui/GuiGraphics".equals(call.owner),
                            "WaypointHUD#" + current.name + " must NEVER call GuiGraphics." + call.name + " during 3D world pass");
                    assertFalse("net/minecraft/client/gui/Font".equals(call.owner),
                            "WaypointHUD#" + current.name + " must NEVER render 2D Font text during 3D world pass");
                    if (hudClass.name.equals(call.owner)) {
                        String key = call.name + call.desc;
                        MethodNode callee = hudMethods.get(key);
                        if (callee != null && visited.add(key)) {
                            queue.add(callee);
                        }
                    }
                }
            }
        }

        // 2) Zero PoseStack.scale, zero renderBlurredBackground, zero vanilla stone Button.builder across Round 05 screens
        String[] round05Classes = {
                "org/agmas/noellesroles/client/screen/FilterSelectionScreen.class",
                "io/wifi/starrailexpress/client/gui/screen/WaypointManageScreen.class",
                "io/wifi/starrailexpress/client/gui/screen/WaypointHUD.class"
        };
        for (String res : round05Classes) {
            byte[] rawBytes;
            try (InputStream in = cl.getResourceAsStream(res)) {
                assertNotNull(in, "Missing compiled class: " + res);
                rawBytes = in.readAllBytes();
            }
            ClassNode cn = new ClassNode();
            new ClassReader(rawBytes).accept(cn, 0);
            for (MethodNode mn : cn.methods) {
                for (AbstractInsnNode insn : mn.instructions) {
                    if (insn instanceof MethodInsnNode call) {
                        assertFalse("com/mojang/blaze3d/vertex/PoseStack".equals(call.owner)
                                        && "scale".equals(call.name),
                                res + "#" + mn.name + " must never invoke fractional PoseStack.scale");
                    }
                }
            }
            String latin1 = new String(rawBytes, StandardCharsets.ISO_8859_1);
            assertFalse(latin1.contains("Button$Builder"), res + " must not use vanilla stone Button.builder");
            assertFalse(latin1.contains("renderBlurredBackground"), res + " must not trigger 1.21 Gaussian blur");
        }

        // 3) WaypointManageScreen must contain zero hardcoded CJK string literals in bytecode
        ClassNode ledgerClass = loadClassNode(cl, "io/wifi/starrailexpress/client/gui/screen/WaypointManageScreen.class");
        for (MethodNode mn : ledgerClass.methods) {
            for (AbstractInsnNode insn : mn.instructions) {
                if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof String str) {
                    for (int i = 0; i < str.length(); i++) {
                        char ch = str.charAt(i);
                        assertFalse(ch >= '\u4E00' && ch <= '\u9FFF',
                                "WaypointManageScreen#" + mn.name + " contains hardcoded Chinese literal: " + str);
                    }
                }
            }
        }
    }

    @Test
    void round05TranslationsExistSymmetricallyAcrossAllLocales() throws Exception {
        String[] sreKeys = {
                "screen.limited_inventory.menu.task_instinct_choices",
                "screen.limited_inventory.menu.task_instinct_choices.tip",
                "screen.starrailexpress.wayfinder.cat.all",
                "screen.starrailexpress.wayfinder.cat.needs",
                "screen.starrailexpress.wayfinder.cat.facilities",
                "screen.starrailexpress.wayfinder.cat.maintenance",
                "screen.starrailexpress.wayfinder.counter",
                "screen.starrailexpress.wayfinder.locked_tag",
                "screen.starrailexpress.wayfinder.task.emergency_sabotage",
                "screen.starrailexpress.wayfinder.task.emergency_bell",
                "screen.starrailexpress.wayfinder.invert",
                "screen.starrailexpress.wayfinder.save_apply",
                "screen.starrailexpress.wayfinder.confirm",
                "screen.starrailexpress.wayfinder.empty",
                "screen.starrailexpress.waypoint_ledger.title",
                "screen.starrailexpress.waypoint_ledger.subtitle",
                "screen.starrailexpress.waypoint_ledger.summary",
                "screen.starrailexpress.waypoint_ledger.group_count",
                "screen.starrailexpress.waypoint_ledger.delete_group",
                "screen.starrailexpress.waypoint_ledger.delete_point",
                "screen.starrailexpress.waypoint_ledger.close",
                "screen.starrailexpress.waypoint_ledger.empty_title",
                "screen.starrailexpress.waypoint_ledger.empty_hint"
        };
        for (String loc : new String[]{"zh_cn", "zh_tw", "en_us"}) {
            String path = "assets/starrailexpress/lang/" + loc + ".json";
            JsonObject json = readLangJson(path);
            for (String key : sreKeys) {
                assertTrue(json.has(key) && !json.get(key).getAsString().isBlank(),
                        "Missing or blank key '" + key + "' in " + path);
            }
        }

        String[] nrKeys = {
                "screen.noellesroles.search.placeholder",
                "screen.filter_selection.select_all",
                "screen.filter_selection.deselect_all",
                "screen.filter_selection.invert",
                "screen.filter_selection.save_apply",
                "screen.filter_selection.counter",
                "screen.filter_selection.empty"
        };
        for (String loc : new String[]{"zh_cn", "zh_tw", "en_us"}) {
            String path = "assets/noellesroles/lang/" + loc + ".json";
            JsonObject json = readLangJson(path);
            for (String key : nrKeys) {
                assertTrue(json.has(key) && !json.get(key).getAsString().isBlank(),
                        "Missing or blank key '" + key + "' in " + path);
            }
        }
    }

    private static ClassNode loadClassNode(ClassLoader cl, String resource) throws Exception {
        try (InputStream in = cl.getResourceAsStream(resource)) {
            assertNotNull(in, "Missing compiled class: " + resource);
            ClassNode cn = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(cn, 0);
            return cn;
        }
    }

    private static JsonObject readLangJson(String resourcePath) throws Exception {
        try (InputStream in = Round05WayfinderLayoutTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Missing lang resource: " + resourcePath);
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
