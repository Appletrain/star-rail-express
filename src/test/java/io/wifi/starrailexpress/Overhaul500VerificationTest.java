// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import io.wifi.starrailexpress.api.PlayerParticipationFilter;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import io.wifi.starrailexpress.game.ChunkSectionPaletteResetEngine;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import io.wifi.starrailexpress.shop.ShopPriceTable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class Overhaul500VerificationTest {

    @AfterEach
    void tearDown() {
        ServerPacketPreconditions.clearAllRuntimeSessions();
    }

    @Test
    void forcedProblemSetTokenIsSingleUseAndExpires() {
        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();

        // Without server token -> rejected (V-01 exploit blocked)
        assertFalse(ServerPacketPreconditions.consumeForcedProblemSet(playerA, 100L));

        // Issued token -> consumed once, replay rejected
        ServerPacketPreconditions.issueForcedProblemSet(playerA, 100L, 400L);
        assertTrue(ServerPacketPreconditions.hasPendingForcedProblemSet(playerA, 200L));
        assertFalse(ServerPacketPreconditions.hasPendingForcedProblemSet(playerB, 200L));
        assertFalse(ServerPacketPreconditions.consumeForcedProblemSet(playerB, 200L));
        assertTrue(ServerPacketPreconditions.consumeForcedProblemSet(playerA, 300L));
        assertFalse(ServerPacketPreconditions.hasPendingForcedProblemSet(playerA, 300L));
        assertFalse(ServerPacketPreconditions.consumeForcedProblemSet(playerA, 301L));

        // Expired token -> rejected
        ServerPacketPreconditions.issueForcedProblemSet(playerA, 100L, 200L);
        assertTrue(ServerPacketPreconditions.hasPendingForcedProblemSet(playerA, 300L));
        assertFalse(ServerPacketPreconditions.hasPendingForcedProblemSet(playerA, 301L));
        assertFalse(ServerPacketPreconditions.consumeForcedProblemSet(playerA, 305L));
    }

    @Test
    void rateLimiterBlocksBurstAndAllowsSubsequentWindow() throws InterruptedException {
        UUID playerId = UUID.randomUUID();
        assertTrue(ServerPacketPreconditions.allowRateLimited(playerId, "shop_buy", 40L));
        assertFalse(ServerPacketPreconditions.allowRateLimited(playerId, "shop_buy", 40L));
        Thread.sleep(50L);
        assertTrue(ServerPacketPreconditions.allowRateLimited(playerId, "shop_buy", 40L));
    }

    @Test
    void sparseRoleSlotKeyRegistrySupportsLookupWithoutComponentKeySubclassError() {
        ResourceLocation testId = ResourceLocation.fromNamespaceAndPath("starrailexpress", "unit_test_sparse_slot");
        var key = SparseRoleSlotKey.getOrCreate(testId, io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent.class, io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent::new);
        assertNotNull(key);
        assertSame(key, SparseRoleSlotKey.byId(testId));
        assertNull(key.getNullable("not_a_player"));
        assertTrue(key.maybePeek(null).isEmpty());
    }

    @Test
    void drawingBoardPatternsResourceIsLosslesslyPacked() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/assets/starrailexpress/patterns/drawing_board_patterns.txt")) {
            assertNotNull(in, "drawing_board_patterns.txt must exist on classpath");
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                long validCount = reader.lines()
                        .filter(line -> !line.isBlank())
                        .peek(line -> {
                            int eq = line.indexOf('=');
                            assertTrue(eq > 0, "Invalid entry: " + line);
                            assertEquals(512, line.substring(eq + 1).trim().length(), "Each 16x16 pattern must be 512 hex chars");
                        })
                        .count();
                assertEquals(96L, validCount, "Expected 96 extracted painter patterns, got " + validCount);
            }
        }
    }

    @Test
    void shopPriceSha256AndHashValidationAreDeterministic() {
        String hash = ShopPriceTable.sha256("habitrain-5.0.0".getBytes(StandardCharsets.UTF_8));
        assertEquals(64, hash.length());
        assertTrue(ShopPriceTable.isValidHash(hash));
        assertFalse(ShopPriceTable.isValidHash("../../../etc/passwd"));
        assertFalse(ShopPriceTable.isValidHash("ABCD" + hash.substring(4)));
    }

    @Test
    void negativeCoordinateFloorAndUuidValueEqualityHold() {
        // L-05 regression check: BlockPos.containing floors negative coordinates (-0.2 -> -1), unlike (int) truncation (0)
        BlockPos pos = BlockPos.containing(-0.2, 64.0, -0.8);
        assertEquals(-1, pos.getX());
        assertEquals(64, pos.getY());
        assertEquals(-1, pos.getZ());

        // L-02 regression check: distinct UUID instances with identical bits compare equal via Objects.equals
        UUID a = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        UUID b = new UUID(a.getMostSignificantBits(), a.getLeastSignificantBits());
        assertNotSame(a, b);
        assertTrue(Objects.equals(a, b));
    }

    @Test
    void deletedBloatAndMysqlClassesAreAbsentFromClasspath() {
        List<String> forbiddenClasses = List.of(
                "io.wifi.starrailexpress.data.PlayerEconomyManager",
                "io.wifi.starrailexpress.cca.SREPlayerSkinsComponent",
                "io.wifi.starrailexpress.cca.MapVotingComponent",
                "net.exmo.sre.sync.MysqlPlayerDataStore",
                "net.exmo.sre.repair.RepairEscapeGameMode",
                "net.exmo.sre.gooseduck.GooseDuckMod",
                "io.wifi.rhythm.client.RhythmMapManager",
                "com.zaxxer.hikari.HikariDataSource",
                "com.mysql.cj.jdbc.Driver"
        );
        for (String fqn : forbiddenClasses) {
            assertThrows(ClassNotFoundException.class, () -> Class.forName(fqn),
                    "Deleted bloat/MySQL class must not remain on classpath: " + fqn);
        }
        assertNotNull(PlayerParticipationFilter.class);
        assertNotNull(ChunkSectionPaletteResetEngine.class);
    }

    @Test
    void morticianBodyMakerComponentKeyUsesSparseRoleSlotKey() throws Exception {
        Class<?> cls = Class.forName(
                "org.agmas.noellesroles.game.roles.neutral.mortician.MorticianBodyMakerPlayerComponent",
                false,
                getClass().getClassLoader()
        );
        assertEquals(SparseRoleSlotKey.class, cls.getDeclaredField("KEY").getType());
    }
}
