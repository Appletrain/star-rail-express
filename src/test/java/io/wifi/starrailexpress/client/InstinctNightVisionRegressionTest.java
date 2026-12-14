// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import net.exmo.sre.EXSREClient;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstinctNightVisionRegressionTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void instinctNightVisionCacheStaysSteadyWithoutFlickerOrHudIcon() {
        MobEffectInstance cached = new MobEffectInstance(
                MobEffects.NIGHT_VISION, EXSREClient.INSTINCT_NIGHT_VISION_DURATION_TICKS, 0, false, false, false);
        assertEquals(MobEffects.NIGHT_VISION, cached.getEffect());
        assertFalse(cached.endsWithin(200),
                "Instinct night vision cache must stay above 200 ticks so GameRenderer.getNightVisionScale returns 1.0f");
        assertFalse(cached.isVisible());
        assertFalse(cached.showIcon());
    }

    @Test
    void killerRoleDefaultsToInstinctAndNightVisionWhileInnocentDoesNot() {
        SRERole killer = new NormalRole(ResourceLocation.fromNamespaceAndPath("starrailexpress", "test_killer"), 0xC13838, false, true, SRERole.MoodType.FAKE, -1, true);
        SRERole civilian = new NormalRole(ResourceLocation.fromNamespaceAndPath("starrailexpress", "test_civilian"), 0x36E51B, true, false, SRERole.MoodType.REAL, 200, false);

        assertTrue(killer.canUseInstinct());
        assertTrue(killer.haveInstinctNightVision());
        assertFalse(civilian.canUseInstinct());
        assertFalse(civilian.haveInstinctNightVision());
    }

    @Test
    void instinctRequiresHoldingKeyRatherThanBeingAlwaysOn() {
        assertFalse(InstinctPolicy.isEnabled(false, true, true, false),
                "Killer must not have instinct or night vision when the instinct key is not held");
        assertTrue(InstinctPolicy.isEnabled(true, true, true, false),
                "Killer must have instinct and night vision while holding the instinct key");
        assertFalse(InstinctPolicy.isEnabled(true, false, true, false),
                "Civilian must not gain instinct when holding the instinct key");
        assertFalse(InstinctPolicy.isEnabled(false, false, false, true),
                "Spectator/Creative must not have instinct enabled unless holding the instinct key");
        assertTrue(InstinctPolicy.isEnabled(true, false, false, true),
                "Spectator/Creative may use instinct while holding the instinct key");
    }

    @Test
    void isNightVisionMixinAndClientUseHoldToActivateInstinct() throws IOException {
        Path mixinPath = Path.of("src/main/java/net/exmo/mixin/client/IsNightVisionMixin.java");
        String mixinSource = Files.readString(mixinPath);
        assertFalse(mixinSource.contains("isIrisShaderPackInUse"),
                "IsNightVisionMixin must grant night vision both with and without Iris shader packs");
        assertTrue(mixinSource.contains("@At(\"RETURN\")"),
                "IsNightVisionMixin should inject at RETURN to avoid overriding real NIGHT_VISION effects");
        assertTrue(mixinSource.contains("SREClient.isInstinctEnabled() && SREClient.hasInstinctNightVision()"));

        Path clientPath = Path.of("src/main/java/io/wifi/starrailexpress/client/SREClient.java");
        String clientSource = Files.readString(clientPath);
        assertFalse(clientSource.contains("isInstinctToggleEnabled = !isInstinctToggleEnabled"),
                "Instinct key must be hold-to-use rather than persistent toggle");
        assertFalse(clientSource.contains("isHoldSpecialItem"),
                "Holding killer weapons must not grant permanent instinct/night vision without holding the instinct key");
    }
}
