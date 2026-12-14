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
    void instinctSupportsToggleAndSpecialItemAutoActivation() {
        assertFalse(InstinctPolicy.isEnabled(false, false, true, true, false),
                "Killer without toggle or special weapon should not have instinct enabled");
        assertTrue(InstinctPolicy.isEnabled(true, false, true, true, false),
                "Killer with toggle enabled should have instinct enabled");
        assertTrue(InstinctPolicy.isEnabled(false, true, true, true, false),
                "Killer holding a special weapon (e.g. knife) should auto-enable instinct");
        assertFalse(InstinctPolicy.isEnabled(true, false, false, true, false),
                "Civilian must not gain instinct when toggling the instinct key");
        assertFalse(InstinctPolicy.isEnabled(false, true, false, true, false),
                "Civilian holding a special weapon must not gain instinct");
        assertFalse(InstinctPolicy.isEnabled(false, false, false, false, true),
                "Spectator/Creative must not have instinct enabled while toggled off");
        assertTrue(InstinctPolicy.isEnabled(true, false, false, false, true),
                "Spectator/Creative may toggle instinct on");
    }

    @Test
    void isNightVisionMixinPreservesSmoothFadeInWithoutIrisAndClientRestoresToggleAndWeaponTrigger() throws IOException {
        Path mixinPath = Path.of("src/main/java/net/exmo/mixin/client/IsNightVisionMixin.java");
        String mixinSource = Files.readString(mixinPath);
        assertTrue(mixinSource.contains("!IrisHelper.isIrisShaderPackInUse()"),
                "IsNightVisionMixin must only inject NIGHT_VISION under Iris shader packs so vanilla/Sodium keeps smooth instinctLightLevel fade-in");
        assertTrue(mixinSource.contains("@At(\"RETURN\")"),
                "IsNightVisionMixin should inject at RETURN to avoid overriding real NIGHT_VISION effects");
        assertTrue(mixinSource.contains("SREClient.isInstinctEnabled() && SREClient.hasInstinctNightVision()"));

        Path clientPath = Path.of("src/main/java/io/wifi/starrailexpress/client/SREClient.java");
        String clientSource = Files.readString(clientPath);
        assertTrue(clientSource.contains("isInstinctToggleEnabled = !isInstinctToggleEnabled"),
                "Instinct key must toggle instinct on tap");
        assertTrue(clientSource.contains("isHoldSpecialItem"),
                "Holding killer weapons (KnifeItem/GrenadeItem/YinYangSwordItem) must auto-activate instinct");
        assertTrue(clientSource.contains("instanceof KnifeItem"));
        assertTrue(clientSource.contains("instinctLightLevel += .2f"));
    }
}
