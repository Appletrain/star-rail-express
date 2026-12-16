// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.screen.BackpackScreen;
import io.wifi.starrailexpress.client.gui.screen.BackpackScreen.WalletLayout;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackpackWalletLayoutTest {

    @AfterEach
    void cleanupHooks() {
        BackpackScreen.clearAuditTicketCounts();
        SleeperModalChrome.clearAuditSeek();
    }

    @Test
    void walletLayoutClearsBottomBrassHotbarAndSeparatesFourPerforatedTicketsAcrossResolutions() {
        int[][] resolutions = {
                {960, 540},
                {854, 480},
                {640, 360},
                {480, 270},
                {427, 240}
        };

        for (int[] res : resolutions) {
            int sw = res[0];
            int sh = res[1];
            WalletLayout wl = BackpackScreen.solveWalletLayout(sw, sh);
            Rect panel = wl.panel();

            assertTrue(panel.x() >= 8 && panel.right() <= sw - 8,
                    "Wallet panel horizontal bounds must fit inside " + sw + "x" + sh);
            assertTrue(panel.y() >= 8 && panel.bottom() <= sh - 28,
                    "Wallet panel bottom (" + panel.bottom() + ") must stay <= screenH - 28 ("
                            + (sh - 28) + ") to clear 22px brass hotbar at " + sw + "x" + sh);

            // Top-to-bottom non-overlapping chrome hierarchy
            assertEquals(panel.y(), wl.header().y());
            assertEquals(SleeperModalChrome.HEADER_HEIGHT, wl.header().h());
            assertTrue(wl.closeBtn().x() > wl.header().x() && wl.closeBtn().right() < wl.header().right());
            assertTrue(wl.summaryRibbon().y() > wl.header().bottom());
            assertTrue(wl.tray().y() > wl.summaryRibbon().bottom());
            assertTrue(wl.footer().y() > wl.tray().bottom());
            assertTrue(wl.footer().bottom() < panel.bottom());

            // 4 perforated embossed privilege tickets strictly inside recessed tray
            assertEquals(4, wl.ticketCards().size());
            int prevBottom = wl.tray().y();
            for (int i = 0; i < wl.ticketCards().size(); i++) {
                Rect card = wl.ticketCards().get(i);
                assertTrue(card.w() >= 200 && card.h() >= 26,
                        "Ticket card " + i + " must have positive readable bounds at " + sw + "x" + sh);
                assertTrue(card.x() > wl.tray().x() && card.right() < wl.tray().right());
                assertTrue(card.y() > prevBottom, "Ticket cards must stack vertically without overlap");
                prevBottom = card.bottom();

                int seamX = wl.stubSeamX(card);
                int mainBodyW = seamX - card.x();
                int rightStubW = card.right() - seamX;
                assertEquals(Math.round(card.w() * BackpackScreen.TICKET_MAIN_RATIO), mainBodyW,
                        "Perforation seam must split ticket 76% main body / 24% validation stub");
                assertTrue(mainBodyW >= 160 && rightStubW >= 52,
                        "Main ticket body and right stub must remain generous at " + sw + "x" + sh);
            }
            assertTrue(prevBottom < wl.tray().bottom());
        }

        WalletLayout std640 = BackpackScreen.solveWalletLayout(640, 360);
        assertFalse(std640.compact());
        assertEquals(38, std640.ticketCards().get(0).h());

        WalletLayout cmp480 = BackpackScreen.solveWalletLayout(480, 270);
        assertTrue(cmp480.compact());
        assertEquals(31, cmp480.ticketCards().get(0).h());
        assertTrue(cmp480.panel().y() >= 12 && cmp480.panel().bottom() <= 242);

        // Verify left wax spine split clears outer radius (notchR + 0.50f) of brass punch ring at both scales
        assertTrue(std640.spineNotchHalfGap() >= std640.sideNotchRadius() + 0.85f);
        assertTrue(cmp480.spineNotchHalfGap() >= cmp480.sideNotchRadius() + 0.85f);
    }

    @Test
    void factionOrderQuestKeysAndHslSealingWaxAccentsRemainIntact() {
        assertEquals(4, BackpackScreen.DISPLAY_ORDER.length);
        assertEquals("killer", BackpackScreen.DISPLAY_ORDER[0].questKey);
        assertEquals("civilian", BackpackScreen.DISPLAY_ORDER[1].questKey);
        assertEquals("neutral", BackpackScreen.DISPLAY_ORDER[2].questKey);
        assertEquals("neutral_for_killer", BackpackScreen.DISPLAY_ORDER[3].questKey);

        for (FactionCardType type : BackpackScreen.DISPLAY_ORDER) {
            int wax = BackpackScreen.factionWaxColor(type);
            float[] hsl = NocturnalUiMotion.rgbToHsl(wax);
            assertTrue(hsl[2] >= 0.55f, "Faction wax seal for " + type + " must maintain readable lightness");
            assertTrue(hsl[1] >= 0.67f && hsl[1] <= 0.89f,
                    "Faction wax seal for " + type + " must maintain vivid chroma without pastel washout");
        }
    }

    @Test
    void spectatorQuickGameMenuAndBackpackEliminateNeonModernButtonAndStoneButtons() throws Exception {
        ClassLoader cl = BackpackScreen.class.getClassLoader();

        // 1. SpectatorQuickGameMenu mixin purity & zero neon ModernButton / java.awt.Color
        byte[] specBytes;
        try (InputStream in = cl.getResourceAsStream(
                "io/wifi/starrailexpress/mixin/client/ui/SpectatorQuickGameMenu.class")) {
            assertNotNull(in, "Missing SpectatorQuickGameMenu.class");
            specBytes = in.readAllBytes();
        }
        ClassNode specNode = new ClassNode();
        new ClassReader(specBytes).accept(specNode, 0);
        for (MethodNode mn : specNode.methods) {
            if ("<init>".equals(mn.name) || "<clinit>".equals(mn.name)) {
                continue;
            }
            assertTrue((mn.access & Opcodes.ACC_PRIVATE) != 0,
                    "SpectatorQuickGameMenu method must be private: " + mn.name + mn.desc);
        }
        String specLatin1 = new String(specBytes, StandardCharsets.ISO_8859_1);
        assertFalse(specLatin1.contains("ModernButton"),
                "SpectatorQuickGameMenu must replace neon-green ModernButton");
        assertFalse(specLatin1.contains("java/awt/Color"),
                "SpectatorQuickGameMenu must not instantiate java.awt.Color");

        // 2. GameMenuEntries & BackpackScreen use SleeperModalChrome and eliminate Button.builder / blur
        byte[] entriesBytes;
        try (InputStream in = cl.getResourceAsStream(
                "io/wifi/starrailexpress/client/gui/screen/ingame/GameMenuEntries.class")) {
            assertNotNull(in, "Missing GameMenuEntries.class");
            entriesBytes = in.readAllBytes();
        }
        String entriesLatin1 = new String(entriesBytes, StandardCharsets.ISO_8859_1);
        assertTrue(entriesLatin1.contains("SleeperModalChrome$SleeperButton"));
        assertFalse(entriesLatin1.contains("Button$Builder"));

        byte[] walletBytes;
        try (InputStream in = cl.getResourceAsStream(
                "io/wifi/starrailexpress/client/gui/screen/BackpackScreen.class")) {
            assertNotNull(in, "Missing BackpackScreen.class");
            walletBytes = in.readAllBytes();
        }
        String walletLatin1 = new String(walletBytes, StandardCharsets.ISO_8859_1);
        assertTrue(walletLatin1.contains("SleeperModalChrome"));
        assertTrue(walletLatin1.contains("fillTicketGradientDualNotch"),
                "BackpackScreen must use true dual-notched ticket polygon fill");
        assertTrue(walletLatin1.contains("fillRightStubWithNotch"),
                "BackpackScreen must carve right stub overlay around right punch notch");
        assertTrue(walletLatin1.contains("leftSpineSplitAroundNotch"),
                "BackpackScreen must split left faction wax spine around left punch notch");
        assertFalse(walletLatin1.contains("halfDiscRight"),
                "BackpackScreen must not paint cover-up halfDiscRight over left punch notch");
        assertFalse(walletLatin1.contains("halfDiscLeft"),
                "BackpackScreen must not paint cover-up halfDiscLeft over right punch notch");
        assertFalse(walletLatin1.contains("renderBlurredBackground"));
    }

    @Test
    void backpackWalletTranslationsExistSymmetricallyAcrossAllLocales() throws Exception {
        String[] keys = {
                "screen.starrailexpress.backpack.wallet_title",
                "screen.starrailexpress.backpack.summary_total",
                "screen.starrailexpress.backpack.summary_ready",
                "screen.starrailexpress.backpack.summary_empty",
                "screen.starrailexpress.backpack.ticket.killer",
                "screen.starrailexpress.backpack.ticket.civilian",
                "screen.starrailexpress.backpack.ticket.neutral",
                "screen.starrailexpress.backpack.ticket.neutral_for_killer",
                "screen.starrailexpress.backpack.action.activate",
                "screen.starrailexpress.backpack.action.activate_compact",
                "screen.starrailexpress.backpack.action.punching",
                "screen.starrailexpress.backpack.action.unissued",
                "screen.starrailexpress.backpack.stub.valid",
                "screen.starrailexpress.backpack.stub.void",
                "screen.starrailexpress.backpack.footer_hint"
        };
        String[] locales = {
                "assets/starrailexpress/lang/zh_cn.json",
                "assets/starrailexpress/lang/zh_tw.json",
                "assets/starrailexpress/lang/en_us.json"
        };
        for (String loc : locales) {
            JsonObject json = readLangJson(loc);
            for (String key : keys) {
                assertTrue(json.has(key) && !json.get(key).getAsString().isBlank(),
                        "Missing or blank key '" + key + "' in " + loc);
            }
        }
    }

    private static JsonObject readLangJson(String resourcePath) throws Exception {
        try (InputStream in = BackpackWalletLayoutTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Missing lang resource: " + resourcePath);
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
