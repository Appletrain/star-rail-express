package io.wifi.starrailexpress.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class LobbyPlayersPauseCreditsTest {

    @Test
    void layoutAnchorsAllCreditsToBottomLeftAcrossResolutions() {
        int[][] resolutions = {
                {960, 540},
                {854, 480},
                {640, 360},
                {480, 270},
                {427, 240}
        };
        for (int[] res : resolutions) {
            int w = res[0];
            int h = res[1];
            for (int bodyLines : new int[]{1, 8}) {
                LobbyPlayersRenderer.CreditsLayout layout =
                        LobbyPlayersRenderer.computeCreditsLayout(w, h, 9, bodyLines);
                assertTrue(layout.leftMargin() >= 8, "leftMargin must stay visible at " + w + "x" + h);
                assertTrue(layout.headerTopY() >= 4, "headerTopY must stay on screen at " + w + "x" + h);
                assertTrue(layout.bodyTopY() > layout.headerTopY(), "body must render below header at " + w + "x" + h);
                assertTrue(layout.bottomY() > layout.bodyTopY(), "bottomY must exceed bodyTopY at " + w + "x" + h);
                assertTrue(layout.bottomY() <= h - layout.bottomMargin(),
                        "credits must respect bottomMargin at " + w + "x" + h);
            }
        }

        // Concise 1-line attribution keeps crisp header scale and sits cleanly at the bottom-left
        LobbyPlayersRenderer.CreditsLayout concise640 = LobbyPlayersRenderer.computeCreditsLayout(640, 360, 9, 1);
        assertEquals(1.0f, concise640.headerScale(), 0.001f);
        assertEquals(1.0f, concise640.bodyScale(), 0.001f);
        assertTrue(concise640.headerTopY() >= 310, "640x360 concise pause credits must anchor near bottom-left");

        LobbyPlayersRenderer.CreditsLayout concise480 = LobbyPlayersRenderer.computeCreditsLayout(480, 270, 9, 1);
        assertEquals(0.75f, concise480.headerScale(), 0.001f);
        assertEquals(0.75f, concise480.bodyScale(), 0.001f);
        assertTrue(concise480.headerTopY() >= 230, "480x270 concise pause credits must sit cleanly below Disconnect button");

        // Multi-line fallback (e.g. resource pack override) still shrinks to clear center pause menu
        LobbyPlayersRenderer.CreditsLayout std640 = LobbyPlayersRenderer.computeCreditsLayout(640, 360, 9, 8);
        assertEquals(1.0f, std640.headerScale(), 0.001f);
        assertEquals(0.75f, std640.bodyScale(), 0.001f);
        assertTrue(std640.headerTopY() >= 255, "640x360 multi-line pause credits must sit cleanly below center pause menu");

        LobbyPlayersRenderer.CreditsLayout compact480 = LobbyPlayersRenderer.computeCreditsLayout(480, 270, 9, 8);
        assertEquals(0.75f, compact480.headerScale(), 0.001f);
        assertEquals(0.55f, compact480.bodyScale(), 0.001f);
        assertTrue(compact480.bodyTopY() >= 216, "480x270 multi-line body must sit below center pause menu");

        // Zero body lines defensive path
        LobbyPlayersRenderer.CreditsLayout zeroBody = LobbyPlayersRenderer.computeCreditsLayout(640, 360, 9, 0);
        assertEquals(zeroBody.bodyTopY(), zeroBody.bottomY());
        assertEquals(360 - zeroBody.bottomMargin(), zeroBody.bottomY());
    }

    @Test
    void lobbyHudRenderNoLongerDrawsCreditsText() throws Exception {
        try (InputStream in = LobbyPlayersPauseCreditsTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/LobbyPlayersRenderer.class")) {
            assertNotNull(in, "LobbyPlayersRenderer.class must exist on classpath");
            ClassNode cn = new ClassNode();
            new ClassReader(in).accept(cn, 0);

            MethodNode renderHud = cn.methods.stream()
                    .filter(m -> "renderHud".equals(m.name))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("LobbyPlayersRenderer#renderHud not found"));

            for (var insn = renderHud.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode min) {
                    assertNotEquals("drawCreditsText", min.name,
                            "renderHud must not draw credits directly in lobby HUD");
                    assertNotEquals("renderPauseScreenCredits", min.name,
                            "renderHud must not draw pause screen credits in lobby HUD");
                }
                if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof String s) {
                    assertFalse(s.startsWith("hud.lobby.hint.") || s.equals("credits.starrailexpress.thank_you"),
                            "renderHud must not reference lobby credits translation keys: " + s);
                }
            }
        }
    }

    @Test
    void languageFilesIncludeAppleTrainCreditsAndPreserveOriginalAttribution() throws Exception {
        JsonObject nrZhCn = readLangJson("assets/noellesroles/lang/zh_cn.json");
        JsonObject nrZhTw = readLangJson("assets/noellesroles/lang/zh_tw.json");
        JsonObject nrEnUs = readLangJson("assets/noellesroles/lang/en_us.json");

        assertEquals("《哈比快车谋杀案》DLC", nrZhCn.get("hud.lobby.hint.line4").getAsString());
        String zhCnTeam = nrZhCn.get("hud.lobby.hint.line3").getAsString();
        assertEquals("制作组：残月团队、苹果列车", zhCnTeam);
        assertFalse(zhCnTeam.startsWith(" "), "Left-aligned team label should not have stale leading spaces");

        assertEquals("《哈比快車謀殺案》DLC", nrZhTw.get("hud.lobby.hint.line4").getAsString());
        String zhTwTeam = nrZhTw.get("hud.lobby.hint.line3").getAsString();
        assertEquals("製作組：殘月團隊、蘋果列車", zhTwTeam);
        assertFalse(zhTwTeam.startsWith(" "));

        assertEquals("Harpy Express Murder Mystery DLC", nrEnUs.get("hud.lobby.hint.line4").getAsString());
        String enUsTeam = nrEnUs.get("hud.lobby.hint.line3").getAsString();
        assertEquals("Development Team: Canyue Team, Apple Train", enUsTeam);

        JsonObject sreZhCn = readLangJson("assets/starrailexpress/lang/zh_cn.json");
        JsonObject sreZhTw = readLangJson("assets/starrailexpress/lang/zh_tw.json");
        JsonObject sreEnUs = readLangJson("assets/starrailexpress/lang/en_us.json");

        String zhCnCredits = sreZhCn.get("credits.starrailexpress.thank_you").getAsString();
        assertEquals("原作者 - RAT / doctor4t", zhCnCredits);
        assertTrue(zhCnCredits.contains(" - RAT / doctor4t"), "zh_cn credits must keep RAT/doctor4t attribution check");

        String zhTwCredits = sreZhTw.get("credits.starrailexpress.thank_you").getAsString();
        assertEquals("原作者 - RAT / doctor4t", zhTwCredits);
        assertTrue(zhTwCredits.contains(" - RAT / doctor4t"), "zh_tw credits must keep RAT/doctor4t attribution check");

        String enUsCredits = sreEnUs.get("credits.starrailexpress.thank_you").getAsString();
        assertEquals("Original Author - RAT / doctor4t", enUsCredits);
        assertTrue(enUsCredits.contains(" - RAT / doctor4t"), "en_us credits must keep RAT/doctor4t attribution check");

        assertEquals("Original Author - RAT / doctor4t", LobbyPlayersRenderer.CREDITS_FALLBACK);
        assertTrue(LobbyPlayersRenderer.CREDITS_FALLBACK.contains(" - RAT / doctor4t"));
    }

    private static JsonObject readLangJson(String resourcePath) throws Exception {
        try (InputStream in = LobbyPlayersPauseCreditsTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Missing lang resource: " + resourcePath);
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
