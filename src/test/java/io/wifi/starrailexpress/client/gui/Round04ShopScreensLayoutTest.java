// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.Spring1D;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.screen.TicketOfficeShopScreen;
import io.wifi.starrailexpress.client.gui.screen.TicketOfficeShopScreen.TicketWindowLayout;
import org.agmas.noellesroles.client.screen.SupplyCrateGui;
import org.agmas.noellesroles.client.screen.SupplyCrateGui.LedgerLayout;
import org.agmas.noellesroles.client.screen.SupplyCrateGui.RowSlotLayout;
import org.agmas.noellesroles.client.screen.VendingMachinesGui;
import org.agmas.noellesroles.client.screen.VendingMachinesGui.AutomatLayout;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Round04ShopScreensLayoutTest {

    private static final int[][] RESOLUTIONS = {
            {960, 540},
            {854, 480},
            {640, 360},
            {480, 270},
            {427, 240}
    };

    @AfterEach
    void cleanupAuditHooks() {
        TicketOfficeShopScreen.clearAuditOverrides();
        SleeperModalChrome.clearAuditSeek();
        SleeperModalChrome.setLowMotionSupplier(null);
    }

    @Test
    void rollingBalanceModelAndDigitRollerSnapImmediatelyUnderF6LowMotion() {
        TrainHudChrome.RollingBalanceModel model = new TrainHudChrome.RollingBalanceModel();
        SleeperModalChrome.setLowMotionSupplier(() -> false);
        model.setTarget(260f);
        for (int i = 0; i < 40; i++) {
            model.update();
        }
        assertEquals(260.0f, model.digitInterpolatedValue(0, 0.5f), 1.0e-3f);

        // Start a mid-roll transition 260 -> 320 with normal motion
        model.setTarget(320f);
        model.update();
        float midRoll = model.digitInterpolatedValue(0, 0.5f);
        assertTrue(midRoll > 260.5f && midRoll < 319.5f,
                "With F6 low-motion off, coin odometer should smoothly roll between 260 and 320");

        // Toggle F6 low-motion ON mid-roll: must immediately snap to exact integer 320 with zero vertical frac!
        SleeperModalChrome.setLowMotionSupplier(() -> true);
        assertEquals(3, model.activeDigitCount());
        assertEquals(320.0f, model.digitInterpolatedValue(0, 0.45f), 1.0e-5f);
        assertEquals(32.0f, model.digitInterpolatedValue(1, 0.45f), 1.0e-5f);
        assertEquals(3.0f, model.digitInterpolatedValue(2, 0.45f), 1.0e-5f);
        assertEquals(0.0f, model.digitInterpolatedValue(0, 0.45f) % 1.0f, 1.0e-5f,
                "F6 low-motion must produce zero fractional digit scroll");

        // Subsequent target changes (e.g. 1000 -> 85) under F6 also snap and trim higher digits on frame 0
        model.setTarget(1000f);
        assertEquals(4, model.activeDigitCount());
        assertEquals(1000.0f, model.digitInterpolatedValue(0, 0.3f), 1.0e-5f);

        model.setTarget(85f);
        assertEquals(2, model.activeDigitCount(), "F6 low-motion must immediately trim settled leading digits");
        assertEquals(85.0f, model.digitInterpolatedValue(0, 0.7f), 1.0e-5f);
        assertEquals(8.0f, model.digitInterpolatedValue(1, 0.7f), 1.0e-5f);
    }

    @Test
    void vendingSelectionFrameSnapsToSelectedShelfCellOnFrameZeroNeverZeroZero() {
        for (int[] res : RESOLUTIONS) {
            int sw = res[0];
            int sh = res[1];
            AutomatLayout al = VendingMachinesGui.solveAutomatLayout(sw, sh, 10);
            Rect slot0 = al.shelfCells().get(0);
            assertTrue(slot0.x() > 50 && slot0.y() > 28,
                    "Slot 0 shelf coordinates must sit inside cabinet (> 50px from origin) at " + sw + "x" + sh);

            // Case 1: Audit-frozen / initial open frame 0 (snapImmediate = true)
            Spring1D sxFrozen = new Spring1D(0.0f);
            Spring1D syFrozen = new Spring1D(0.0f);
            boolean readyFrozen = VendingMachinesGui.syncSelectionSpringsToShelf(
                    al, 0, 10, 0, sxFrozen, syFrozen, true, 0.016f);
            assertTrue(readyFrozen);
            assertEquals((float) slot0.x(), sxFrozen.pos(), 1.0e-4f);
            assertEquals((float) slot0.y(), syFrozen.pos(), 1.0e-4f);
            assertTrue(sxFrozen.pos() > 50.0f && syFrozen.pos() > 28.0f);

            // Case 2: Even if snapImmediate = false while springs sit at uninitialized (0, 0), outsideShowcase guard snaps!
            Spring1D sxOutside = new Spring1D(0.0f);
            Spring1D syOutside = new Spring1D(0.0f);
            boolean readyOutside = VendingMachinesGui.syncSelectionSpringsToShelf(
                    al, 0, 10, 0, sxOutside, syOutside, false, 0.016f);
            assertTrue(readyOutside);
            assertEquals((float) slot0.x(), sxOutside.pos(), 1.0e-4f);
            assertEquals((float) slot0.y(), syOutside.pos(), 1.0e-4f);

            // Case 3: Subsequent selection move from slot 0 -> slot 2 interpolates smoothly inside showcaseWell
            Rect slot2 = al.shelfCells().get(2);
            boolean readyMove = VendingMachinesGui.syncSelectionSpringsToShelf(
                    al, 2, 10, 0, sxOutside, syOutside, false, 0.016f);
            assertTrue(readyMove);
            assertTrue(sxOutside.pos() > slot0.x() && sxOutside.pos() <= slot2.x());
            assertEquals((float) slot0.y(), syOutside.pos(), 1.0e-4f);

            // Case 4: Empty machine or off-screen scrolled selection suppresses selection frame
            assertFalse(VendingMachinesGui.syncSelectionSpringsToShelf(
                    al, -1, 0, 0, sxFrozen, syFrozen, true, 0.016f));
            assertFalse(VendingMachinesGui.syncSelectionSpringsToShelf(
                    al, 0, 22, 1, sxFrozen, syFrozen, true, 0.016f));
        }
    }

    @Test
    void ticketOfficeWindowClearsBalancePlaqueAndHotbarWithDualNotchedPassGeometry() {
        for (int[] res : RESOLUTIONS) {
            int sw = res[0];
            int sh = res[1];
            TicketWindowLayout tl = TicketOfficeShopScreen.solveTicketWindowLayout(sw, sh);
            Rect panel = tl.panel();

            assertTrue(panel.x() >= 8 && panel.right() <= sw - 8,
                    "Ticket window horizontal bounds must fit inside " + sw + "x" + sh);
            assertTrue(panel.y() >= 21 && panel.bottom() <= sh - 28,
                    "Ticket window [" + panel.y() + ".." + panel.bottom() + "] must clear top-right plaque (<=21) "
                            + "and bottom 22px brass hotbar (<=" + (sh - 28) + ") at " + sw + "x" + sh);

            assertEquals(SleeperModalChrome.HEADER_HEIGHT, tl.header().h());
            assertTrue(tl.archGrille().y() > tl.header().bottom());
            assertTrue(tl.counterWell().y() > tl.archGrille().bottom());
            assertTrue(tl.boardingPass().x() > tl.counterWell().x()
                    && tl.boardingPass().right() < tl.counterWell().right());
            assertTrue(tl.boardingPass().y() > tl.counterWell().y()
                    && tl.boardingPass().bottom() < tl.counterWell().bottom());
            assertTrue(tl.buyBtn().y() > tl.counterWell().bottom());
            assertTrue(tl.footer().y() > tl.buyBtn().bottom());
            assertTrue(tl.footer().bottom() < panel.bottom());

            int seamX = tl.stubSeamX();
            int mainBodyW = seamX - tl.boardingPass().x();
            int rightStubW = tl.boardingPass().right() - seamX;
            assertTrue(mainBodyW >= 150 && rightStubW >= 62,
                    "Boarding pass main body and right stub must fit 1.0f title & price at " + sw + "x" + sh);
            assertTrue(tl.spineNotchHalfGap() >= tl.sideNotchRadius() + 0.90f,
                    "Left spine notch split must clear semicircular punch ring at " + sw + "x" + sh);
        }

        assertEquals(0.0f, TicketOfficeShopScreen.computeDenyShakeOffsetPx(0.05f, true), 1.0e-5f,
                "F6 low-motion must suppress horizontal denial shake displacement");
        float peak = TicketOfficeShopScreen.computeDenyShakeOffsetPx(0.045f, false);
        assertTrue(Math.abs(peak) > 1.0f && Math.abs(peak) <= TicketOfficeShopScreen.DENY_SHAKE_AMPLITUDE_PX);
        assertEquals(0.0f, TicketOfficeShopScreen.computeDenyShakeOffsetPx(0.31f, false), 1.0e-5f);
    }

    @Test
    void vendingAutomatFitsFiveCrispShelfColumnsAndThreeStageControlColumnAcrossResolutions() {
        for (int[] res : RESOLUTIONS) {
            int sw = res[0];
            int sh = res[1];
            AutomatLayout al = VendingMachinesGui.solveAutomatLayout(sw, sh, 22);
            Rect panel = al.panel();

            assertTrue(panel.x() >= 4 && panel.right() <= sw - 4,
                    "Automat panel horizontal bounds must fit inside " + sw + "x" + sh);
            assertTrue(panel.y() >= 20 && panel.bottom() <= sh - 28,
                    "Automat panel [" + panel.y() + ".." + panel.bottom() + "] must clear top-right plaque and "
                            + "bottom 22px brass hotbar (<=" + (sh - 28) + ") at " + sw + "x" + sh);

            assertEquals(VendingMachinesGui.GRID_COLUMNS * VendingMachinesGui.VISIBLE_ROWS, al.shelfCells().size());
            assertTrue(al.cellW() >= 33 && al.cellH() >= 36,
                    "Shelf cells must fit 1.0f integer-pixel monospace prices + micro coin emblem at " + sw + "x" + sh);
            assertTrue(al.maxScrollRows() == 2, "22 items across 5 cols (5 rows - 3 visible) must yield 2 scroll rows");

            // Verify zero neighbor overlap across all 15 visible shelf cells & fine scrollbar
            for (int r = 0; r < VendingMachinesGui.VISIBLE_ROWS; r++) {
                for (int c = 0; c < VendingMachinesGui.GRID_COLUMNS; c++) {
                    Rect cell = al.shelfCells().get(r * VendingMachinesGui.GRID_COLUMNS + c);
                    assertTrue(cell.x() > al.showcaseWell().x());
                    assertTrue(cell.right() < al.scrollbarRail().x(),
                            "Shelf cell must not overlap fine brass scrollbar at " + sw + "x" + sh);
                    if (c > 0) {
                        Rect leftNeighbor = al.shelfCells().get(r * VendingMachinesGui.GRID_COLUMNS + (c - 1));
                        assertTrue(cell.x() >= leftNeighbor.right() + 3, "Horizontal shelf cells must not overlap");
                    }
                    if (r > 0) {
                        Rect topNeighbor = al.shelfCells().get((r - 1) * VendingMachinesGui.GRID_COLUMNS + c);
                        assertTrue(cell.y() >= topNeighbor.bottom() + 3, "Vertical shelf rows must not overlap");
                    }
                }
            }

            // Right control column separation & non-overlap
            assertTrue(al.pedestal().x() >= al.showcaseWell().right() + 6);
            assertTrue(al.knobBay().y() >= al.pedestal().bottom() + 3);
            assertTrue(al.pickupChute().y() >= al.knobBay().bottom() + 3);
            assertEquals(al.showcaseWell().bottom(), al.pickupChute().bottom(),
                    "Left showcase and right control stack must align cleanly at bottom");
            assertTrue(al.knobPlate().x() > al.knobCenterX() + al.knobRadius(),
                    "Rotary brass knob must never overlap actuation plate");
            assertTrue(al.footer().y() > al.showcaseWell().bottom() && al.footer().bottom() < panel.bottom());
        }

        // Verify two-bounce gravity trajectory invariants
        assertEquals(0.0f, VendingMachinesGui.computeTwoBounceDropNorm(0.0f), 1.0e-5f);
        assertEquals(1.0f, VendingMachinesGui.computeTwoBounceDropNorm(0.52f), 1.0e-4f);
        assertTrue(VendingMachinesGui.computeTwoBounceDropNorm(0.65f) < 0.75f, "First bounce peak");
        assertEquals(1.0f, VendingMachinesGui.computeTwoBounceDropNorm(0.78f), 1.0e-4f);
        assertTrue(VendingMachinesGui.computeTwoBounceDropNorm(0.86f) < 0.93f, "Second micro-bounce peak");
        assertEquals(1.0f, VendingMachinesGui.computeTwoBounceDropNorm(1.0f), 1.0e-5f);
    }

    @Test
    void supplyCrateLedgerEliminatesColumnAndUnitCollisionsAcross640x360And480x270() {
        for (int[] res : RESOLUTIONS) {
            int sw = res[0];
            int sh = res[1];
            LedgerLayout ll = SupplyCrateGui.solveLedgerLayout(sw, sh);
            Rect panel = ll.panel();

            assertTrue(panel.x() >= 8 && panel.right() <= sw - 8,
                    "Supply ledger horizontal bounds must fit inside " + sw + "x" + sh);
            assertTrue(panel.y() >= 10 && panel.bottom() <= sh - 28,
                    "Supply ledger bottom (" + panel.bottom() + ") must stay <= screenH - 28 ("
                            + (sh - 28) + ") at " + sw + "x" + sh);

            assertEquals(SupplyCrateGui.VISIBLE_ROWS, ll.visibleRows().size());
            int prevRowBottom = ll.listTray().y();
            for (RowSlotLayout slot : ll.visibleRows()) {
                assertTrue(slot.rowBounds().y() > prevRowBottom);
                prevRowBottom = slot.rowBounds().bottom();

                // Strict left-to-right non-overlap: icon -> idWell -> qtyWell -> probWell -> deleteBtn -> scrollbar
                assertTrue(slot.iconSlot().right() < slot.idWell().x());
                assertTrue(slot.idWell().right() < slot.qtyWell().x());
                assertTrue(slot.qtyWell().right() < slot.probWell().x());
                assertTrue(slot.probWell().right() < slot.deleteBtn().x());
                assertTrue(slot.deleteBtn().right() < ll.scrollbarRail().x());
            }

            // Right inspector pane: zero collision between interval EditBox and unit-suffix badge ("秒" / "s")
            assertTrue(ll.rightPane().x() >= ll.listTray().right() + 8);
            assertTrue(ll.intervalEdit().x() > ll.intervalWell().x());
            assertTrue(ll.intervalEdit().right() <= ll.intervalUnitBadge().x() - 4,
                    "Interval EditBox must never collide with right unit-suffix badge at " + sw + "x" + sh);
            assertTrue(ll.intervalUnitBadge().right() < ll.intervalWell().right()
                    && ll.intervalUnitBadge().y() > ll.intervalWell().y()
                    && ll.intervalUnitBadge().bottom() < ll.intervalWell().bottom());

            assertTrue(ll.refreshAllRow().y() > ll.intervalWell().bottom());
            assertTrue(ll.sharedRow().y() > ll.refreshAllRow().bottom());
            assertTrue(ll.saveBtn().y() > ll.sharedRow().bottom());
            assertTrue(ll.saveBtn().bottom() < ll.rightPane().bottom());
        }

        // At both 640x360 and 480x270, borderless ID EditBox must fit full "minecraft:golden_apple" (116px)
        LedgerLayout std640 = SupplyCrateGui.solveLedgerLayout(640, 360);
        LedgerLayout cmp480 = SupplyCrateGui.solveLedgerLayout(480, 270);
        assertTrue(std640.visibleRows().get(0).idEdit().w() >= 136);
        assertTrue(cmp480.visibleRows().get(0).idEdit().w() >= 120);
    }

    @Test
    void bytecodeEnforcesZeroFractionalPoseScalingZeroMissingTextureProbesAndZeroLegacyWidgets() throws Exception {
        String[] targets = {
                "io/wifi/starrailexpress/client/gui/screen/TicketOfficeShopScreen.class",
                "org/agmas/noellesroles/client/screen/VendingMachinesGui.class",
                "org/agmas/noellesroles/client/screen/SupplyCrateGui.class"
        };
        ClassLoader cl = Round04ShopScreensLayoutTest.class.getClassLoader();

        for (String resource : targets) {
            byte[] bytes;
            try (InputStream in = cl.getResourceAsStream(resource)) {
                assertNotNull(in, "Missing compiled class: " + resource);
                bytes = in.readAllBytes();
            }
            ClassNode cn = new ClassNode();
            new ClassReader(bytes).accept(cn, 0);
            for (MethodNode mn : cn.methods) {
                for (AbstractInsnNode insn : mn.instructions) {
                    if (insn instanceof MethodInsnNode call) {
                        assertFalse("com/mojang/blaze3d/vertex/PoseStack".equals(call.owner)
                                        && "scale".equals(call.name),
                                resource + "#" + mn.name + " must never invoke PoseStack.scale (100% 1.0f integer typography)");
                    }
                }
            }
            String latin1 = new String(bytes, StandardCharsets.ISO_8859_1);
            assertFalse(latin1.contains("Button$Builder"), resource + " must not use vanilla stone Button.builder");
            assertFalse(latin1.contains("renderBlurredBackground"), resource + " must not trigger 1.21 Gaussian blur");
            assertFalse(latin1.contains("java/awt/Color"), resource + " must not use java.awt.Color");
        }

        try (InputStream in = cl.getResourceAsStream("org/agmas/noellesroles/client/screen/VendingMachinesGui.class")) {
            assertNotNull(in);
            String vendLatin1 = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            assertFalse(vendLatin1.contains("textures/gui/vending_machine/"),
                    "VendingMachinesGui must eradicate all 5 missing-texture PNG probes");
            assertTrue(vendLatin1.contains("renderInventoryTopRightPlaque"));
        }

        try (InputStream in = cl.getResourceAsStream("org/agmas/noellesroles/client/screen/SupplyCrateGui.class")) {
            assertNotNull(in);
            String crateLatin1 = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            assertFalse(crateLatin1.contains("net/minecraft/client/gui/components/Checkbox"),
                    "SupplyCrateGui must replace black vanilla Checkbox with chamfered brass toggle switches");
            assertTrue(crateLatin1.contains("drawFineBrassScrollbar"));
        }
    }

    @Test
    void round04TranslationsExistSymmetricallyAcrossAllLocales() throws Exception {
        String[] sreKeys = {
                "screen.starrailexpress.ticket_office.window_title",
                "screen.starrailexpress.ticket_office.class_tag",
                "screen.starrailexpress.ticket_office.seal_valid",
                "screen.starrailexpress.ticket_office.seal_insufficient",
                "screen.starrailexpress.ticket_office.punch_buy",
                "screen.starrailexpress.ticket_office.punching_btn",
                "screen.starrailexpress.ticket_office.punching_status",
                "screen.starrailexpress.ticket_office.footer_hint"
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
                "screen.noellesroles.vending.title",
                "screen.noellesroles.vending.turn_dispense",
                "screen.noellesroles.vending.chute_label",
                "screen.noellesroles.vending.click_pickup_short",
                "screen.noellesroles.vending.collect_before_close",
                "screen.noellesroles.vending.empty",
                "screen.noellesroles.vending.footer_hint",
                "gui.noellesroles.supply_crate.title",
                "gui.noellesroles.supply_crate.col.id",
                "gui.noellesroles.supply_crate.col.qty",
                "gui.noellesroles.supply_crate.col.prob",
                "gui.noellesroles.supply_crate.add_row",
                "gui.noellesroles.supply_crate.inspector_header",
                "gui.noellesroles.supply_crate.interval",
                "gui.noellesroles.supply_crate.seconds",
                "gui.noellesroles.supply_crate.refresh_all",
                "gui.noellesroles.supply_crate.shared",
                "gui.noellesroles.supply_crate.save"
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

    private static JsonObject readLangJson(String resourcePath) throws Exception {
        try (InputStream in = Round04ShopScreensLayoutTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Missing lang resource: " + resourcePath);
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
