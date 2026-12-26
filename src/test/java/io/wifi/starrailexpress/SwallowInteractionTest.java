// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SwallowInteractionTest {
    private static final Path SRE = Path.of("src/main/java/io/wifi/starrailexpress");
    private static final Path ROLES = Path.of("src/main/java/org/agmas/noellesroles/game/roles");

    private static String method(Path file, String signature) throws IOException {
        String source = Files.readString(file);
        int start = source.indexOf(signature);
        assertTrue(start >= 0, signature);
        return source.substring(start, source.indexOf("\n    }", start));
    }

    private static void before(String source, String guard, String operation) {
        int index = source.indexOf(guard);
        assertTrue(index >= 0 && index < source.indexOf(operation), guard + " must precede " + operation);
    }

    @Test
    void pelicanSendsCaptivityBeforeSpectatingAndClearsItAfterRestoringPlay() throws IOException {
        Path file = ROLES.resolve("neutral/pelican/PelicanManager.java");
        before(method(file, "void stashPlayer("), "new PelicanStateS2CPacket(true", "setGameMode(GameType.SPECTATOR)");
        before(method(file, "void releasePlayer("), "setGameMode(", "SwallowPhase.RELEASE");
        before(method(file, "void onPelicanDeath("), "setGameMode(", "SwallowPhase.HOST_DEATH");
        assertTrue(method(file, "void finishCaptivity(").contains("PelicanStateS2CPacket.clear()"));
    }

    @Test
    void shopRevokesOldQuotesAndRejectsBothPurchaseRoutesBeforeAnyEffects() throws IOException {
        Path shop = SRE.resolve("cca/SREPlayerShopComponent.java");
        before(method(shop, "void onSwallowChanged("), "quotes.clear()", "sync()");
        before(method(shop, "boolean refreshQuote("), "SwallowEvents.isSwallowed", "quotes.refresh(");
        before(method(shop, "void tryBuy(int index)"), "SwallowEvents.isSwallowed", "account.enter()");
        String client = Files.readString(SRE.resolve("client/SREClient.java"));
        assertTrue(client.contains("BLOCK_SCREEN.register(SREClient::blockedInventory)"));
        assertTrue(client.contains("blockedInventory(client.screen)"));
    }

    @Test
    void neitherCaptivityNorFakeMoodCanGenerateWraithEnergy() throws IOException {
        Path wraith = ROLES.resolve("killer/wraith_assassin/WraithAssassinPlayerComponent.java");
        String tick = method(wraith, "void serverTick()");
        before(tick, "SwallowEvents.isSwallowed(sp)", "!GameUtils.isPlayerAliveAndSurvival(sp)");
        before(tick, "SwallowEvents.isSwallowed(sp)", "tickPassiveDrain(sp)");
        String active = method(wraith, "boolean buyDrain(");
        before(active, "SwallowEvents.isSwallowed(self)", "drainSan(p, DRAIN_SAN_AMOUNT)");
        assertTrue(method(wraith, "void tickPassiveDrain(").contains("drainSan(target, PASSIVE_DRAIN_AMOUNT)"));
        String drain = method(wraith, "int drainSan(");
        before(drain, "SwallowEvents.isSwallowed(target)", "addSan(target");
        before(drain, "addSan(target", "before - getSan(target)");
        Path mood = SRE.resolve("cca/SREPlayerMoodComponent.java");
        for (String name : new String[]{"clientTick", "serverTick", "setMood", "addMood"}) {
            assertTrue(method(mood, "void " + name + "(").contains("if (SwallowEvents.isSwallowed(player)) return;"));
        }
    }
}
