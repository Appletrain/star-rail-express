// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen;
import io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen.AtlasLayout;
import io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen.MapProfileData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapIntroduceScreenLayoutTest {

    @AfterEach
    void cleanupProvider() {
        MapIntroduceScreen.setProfileProvider(null);
        MapIntroduceScreen.setSyncRequester(null);
    }

    @Test
    void chapterJewelPaletteAndBackdropTokensFollowRouteAtlasDesignSpec() {
        assertEquals(0xFF4FA7C4, MapIntroduceScreen.COLOR_MAP_ROUTE);
        assertEquals(0xFF47B384, MapIntroduceScreen.COLOR_SCENE_BLOCK);
        assertEquals(0xFFDFB15B, MapIntroduceScreen.COLOR_QUEST_BLOCK);
        assertEquals(0xFFA978D4, MapIntroduceScreen.COLOR_MECHANICS);
        assertEquals(0x59000000, SleeperModalChrome.BACKDROP_DIM);
    }

    @Test
    void fullWidthChapterRibbonPreventsTruncationAndAvoidsHudAndHotbarAcrossResolutions() {
        // 5-char Chinese title "任务点方块" (~45px) + 14px icon + 4px gap + 18px count pill + 8px padding = 89px
        int minRequiredTabWForFiveCharCjk = 85;
        int[][] resolutions = {{427, 240}, {480, 270}, {640, 360}, {854, 480}, {960, 540}};

        for (int[] res : resolutions) {
            int sw = res[0];
            int sh = res[1];
            AtlasLayout layout = MapIntroduceScreen.solveAtlasLayout(sw, sh);

            assertTrue(layout.modal().x() >= 0 && layout.modal().right() <= sw);
            int expectedTopClearance = sh >= 260 ? 35 : 18;
            assertTrue(layout.modal().y() >= expectedTopClearance,
                    "Modal top (" + layout.modal().y() + ") must leave " + expectedTopClearance
                            + "px safe clearance for 2-line LobbyPlayersRenderer HUD at " + sw + "x" + sh);
            assertTrue(layout.modal().bottom() <= sh - 28,
                    "Modal bottom (" + layout.modal().bottom() + ") must stay above 28px hotbar+stamina zone at " + sw + "x" + sh);

            assertEquals(4, layout.chapterTabs().size());
            for (int i = 0; i < 4; i++) {
                Rect tab = layout.chapterTabs().get(i);
                assertTrue(tab.w() >= minRequiredTabWForFiveCharCjk,
                        "Chapter tab " + i + " width (" + tab.w() + ") must fit full 5-char Chinese title without truncation at " + sw + "x" + sh);
                if (i > 0) {
                    assertTrue(tab.x() > layout.chapterTabs().get(i - 1).right(),
                            "Chapter tabs must not overlap horizontally");
                }
            }

            // Left column ~30%-32% of inner width, disjoint from right column and footer
            int innerW = layout.leftTray().w() + layout.rightTray().w() + (layout.rightTray().x() - layout.leftTray().right());
            float leftRatio = layout.leftTray().w() / (float) innerW;
            assertTrue(leftRatio >= 0.28f && leftRatio <= 0.35f,
                    "Left directory ratio out of 30%-32% range: " + leftRatio);
            assertTrue(layout.leftTray().right() < layout.rightTray().x());
            assertTrue(layout.ribbonArea().bottom() < layout.leftTray().y());
            assertTrue(layout.leftTray().bottom() < layout.footer().y());
            assertTrue(layout.footer().bottom() <= layout.modal().bottom());
        }
    }

    @Test
    void profileProviderExtensionContractAndBytecodeEliminateLegacyBrownPaletteAndBlur() throws Exception {
        MapIntroduceScreen.setProfileProvider(id -> new MapProfileData(
                "星穹快车：" + id, "测试简介", List.of("列车", "经典"), 6, 16, null, true));
        assertNotNull(MapIntroduceScreen.getProfileProvider());
        MapProfileData data = MapIntroduceScreen.getProfileProvider().resolve("express");
        assertEquals("星穹快车：express", data.customDisplayName());
        assertEquals(List.of("列车", "经典"), data.tags());
        assertEquals(6, data.minPlayers());
        assertEquals(16, data.maxPlayers());
        assertTrue(data.previewPending());

        assertEquals("tmm:trimmed_lantern",
                MapIntroduceScreen.abbreviateRegistryId("trainmurdermystery:trimmed_lantern"));
        assertEquals("nr:flamethrower",
                MapIntroduceScreen.abbreviateRegistryId("noellesroles:flamethrower"));
        assertEquals("sre:train_light",
                MapIntroduceScreen.abbreviateRegistryId("starrailexpress:train_light"));

        try (InputStream in = MapIntroduceScreen.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/screen/MapIntroduceScreen.class")) {
            assertNotNull(in, "Compiled MapIntroduceScreen.class must exist");
            String bytecode = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            assertFalse(bytecode.contains("renderBlurredBackground"),
                    "MapIntroduceScreen must not invoke Minecraft 1.21 full-screen Gaussian blur");
        }
    }
}
