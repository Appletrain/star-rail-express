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
import java.util.List;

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
    void hudAndInventorySuppressLiveEffectsBeforeDrawing() throws IOException {
        Path ui = Path.of("src/main/java/io/wifi/starrailexpress/mixin/client/ui");
        String hud = Files.readString(ui.resolve("RenderEffectMixin.java"));
        int guard = hud.indexOf("StatusEffectRenderer.suppressEffects(minecraft.player)");
        assertTrue(guard > hud.indexOf("StatusEffectRenderer.resetLayout()") && guard >= 0);
        assertTrue(hud.indexOf("ci.cancel()", guard) < hud.indexOf("StatusEffectRenderer.render("));
        String inventory = Files.readString(ui.resolve("InventoryEffectsMixin.java"));
        assertTrue(inventory.contains("StatusEffectRenderer.suppressEffects(Minecraft.getInstance().player)"));
        assertTrue(Files.readString(Path.of("src/main/resources/starrailexpress.mixins.json"))
                .contains("client.ui.InventoryEffectsMixin"));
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
                "Alive killer holding a special weapon (e.g. knife) should auto-enable instinct");
        assertFalse(InstinctPolicy.isEnabled(false, true, true, false, false),
                "Non-survival/dead player holding a special weapon must not auto-enable killer instinct");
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
    void nextToggleStateBlocksIneligibleAndPreventsWeaponLatchedToggle() {
        assertFalse(InstinctPolicy.nextToggleState(true, false, false, true, false, false),
                "Ineligible alive civilian must immediately clear any leftover toggle");
        assertFalse(InstinctPolicy.nextToggleState(false, true, false, true, false, false),
                "Ineligible alive civilian must not latch toggle on key press");
        assertTrue(InstinctPolicy.nextToggleState(false, true, true, true, false, false),
                "Alive killer not holding special weapon toggles on");
        assertFalse(InstinctPolicy.nextToggleState(true, true, true, true, false, false),
                "Alive killer not holding special weapon toggles off");
        assertFalse(InstinctPolicy.nextToggleState(false, true, true, true, false, true),
                "Tapping instinct while holding a special weapon must not secretly latch toggle on");
        assertFalse(InstinctPolicy.nextToggleState(true, true, true, true, false, true),
                "Tapping instinct while holding a special weapon disarms an existing toggle");
        assertTrue(InstinctPolicy.nextToggleState(false, true, false, false, true, false),
                "Spectator toggles instinct on");
        assertFalse(InstinctPolicy.nextToggleState(true, true, false, false, true, false),
                "Spectator toggles instinct off");
    }

    @Test
    void lightLevelTransitionsSmoothlyForSpectatorKillerAndCreative() {
        assertEquals(0.04f, InstinctPolicy.baseLightLevel(true), 1.0e-5f,
                "Spectator baseline should preserve vanilla low ambient light");
        assertEquals(-0.04f, InstinctPolicy.baseLightLevel(false), 1.0e-5f,
                "Alive/non-spectator baseline should preserve true darkness");

        float spectatorLight = InstinctPolicy.baseLightLevel(true);
        assertFalse(InstinctPolicy.isLightAboveBaseline(spectatorLight, spectatorLight, true));
        assertEquals(0.0f, InstinctPolicy.irisNightVisionScale(spectatorLight, true, false), 1.0e-5f);

        float spectatorStep1 = InstinctPolicy.stepLightLevel(spectatorLight, true, true, false);
        assertEquals(0.24f, spectatorStep1, 1.0e-5f,
                "Spectator light should ramp smoothly instead of jumping straight to 0.75f");
        assertTrue(InstinctPolicy.isLightAboveBaseline(spectatorLight, spectatorStep1, true));
        float midScale = InstinctPolicy.irisNightVisionScale(spectatorStep1, true, false);
        assertTrue(midScale > 0.0f && midScale < 0.75f,
                "Iris night vision scale should ramp smoothly between 0.0f and 0.75f");

        float spectatorFull = spectatorStep1;
        for (int i = 0; i < 6; i++) {
            spectatorFull = InstinctPolicy.stepLightLevel(spectatorFull, true, true, false);
        }
        assertEquals(0.75f, spectatorFull, 1.0e-5f);
        assertEquals(0.75f, InstinctPolicy.irisNightVisionScale(spectatorFull, true, false), 1.0e-5f);

        float spectatorFaded = spectatorFull;
        for (int i = 0; i < 6; i++) {
            spectatorFaded = InstinctPolicy.stepLightLevel(spectatorFaded, false, true, false);
        }
        assertEquals(0.04f, spectatorFaded, 1.0e-5f);
        assertFalse(InstinctPolicy.isLightAboveBaseline(spectatorFaded, spectatorFaded, true));

        float killerLight = InstinctPolicy.baseLightLevel(false);
        float killerStep1 = InstinctPolicy.stepLightLevel(killerLight, true, false, false);
        assertEquals(0.16f, killerStep1, 1.0e-5f);
        float killerFull = killerStep1;
        for (int i = 0; i < 6; i++) {
            killerFull = InstinctPolicy.stepLightLevel(killerFull, true, false, false);
        }
        assertEquals(0.75f, killerFull, 1.0e-5f);
        assertEquals(0.75f, InstinctPolicy.irisNightVisionScale(killerFull, false, false), 1.0e-5f);

        float creativeFull = InstinctPolicy.baseLightLevel(false);
        for (int i = 0; i < 8; i++) {
            creativeFull = InstinctPolicy.stepLightLevel(creativeFull, true, false, true);
        }
        assertEquals(1.0f, creativeFull, 1.0e-5f);
        assertEquals(1.0f, InstinctPolicy.irisNightVisionScale(creativeFull, false, true), 1.0e-5f);
    }

    @Test
    void renderingMixinsAndClientLifecycleEnforceSmoothLightmapAndIrisIsolation() throws IOException {
        Path lightmapPath = Path.of(
                "src/main/java/io/wifi/starrailexpress/mixin/client/TrueDarknessLightmapTextureManagerMixin.java");
        String lightmapSource = Files.readString(lightmapPath);
        assertFalse(lightmapSource.contains("client.player.isSpectator()"),
                "Lightmap mixin must not hardcode spectator light to 0.75f");
        assertTrue(lightmapSource.contains("SREClient.getInterpolatedInstinctLightLevel("),
                "Lightmap mixin must drive both killer and spectator lighting from interpolated instinctLightLevel");

        Path nightVisionMixinPath = Path.of("src/main/java/net/exmo/mixin/client/IsNightVisionMixin.java");
        String nightVisionMixinSource = Files.readString(nightVisionMixinPath);
        assertFalse(nightVisionMixinSource.contains("method = \"hasEffect\""),
                "IsNightVisionMixin must not inject hasEffect(NIGHT_VISION), which would trigger vanilla LightTexture fullbright");
        assertTrue(nightVisionMixinSource.contains("method = \"getEffect\""),
                "IsNightVisionMixin must supply the synthetic effect via getEffect for Iris CommonUniforms");
        assertTrue(nightVisionMixinSource.contains("!IrisHelper.isIrisShaderPackInUse()"),
                "IsNightVisionMixin must only activate when an Iris shader pack is in use");
        assertTrue(nightVisionMixinSource.contains("@At(\"RETURN\")"),
                "IsNightVisionMixin should inject at RETURN to avoid overriding real NIGHT_VISION effects");
        assertTrue(nightVisionMixinSource.contains("entity.level().isClientSide()"),
                "IsNightVisionMixin must guard against integrated server LivingEntity calls");
        assertTrue(nightVisionMixinSource.contains("minecraft.getCameraEntity()"),
                "IsNightVisionMixin must support spectating another entity's camera under Iris");
        assertTrue(nightVisionMixinSource.contains("SREClient.hasActiveInstinctLight()"),
                "IsNightVisionMixin must track smooth instinct light activity");

        Path gameRendererMixinPath = Path.of("src/main/java/io/wifi/starrailexpress/mixin/client/GameRendererMixin.java");
        String gameRendererMixinSource = Files.readString(gameRendererMixinPath);
        assertTrue(gameRendererMixinSource.contains("method = \"getNightVisionScale\""),
                "GameRendererMixin must scale Iris night vision smoothly via getNightVisionScale");
        assertTrue(gameRendererMixinSource.contains("!IrisHelper.isIrisShaderPackInUse()"),
                "GameRendererMixin night-vision scaling must only run when Iris shaders are active");
        assertTrue(gameRendererMixinSource.contains("== EXSREClient.night_vision_cache_"),
                "GameRendererMixin must only scale SRE's synthetic cache instance so real server NIGHT_VISION is untouched");
        assertTrue(gameRendererMixinSource.contains("SREClient.getInstinctIrisNightVisionScale(partialTick)"));

        Path clientPath = Path.of("src/main/java/io/wifi/starrailexpress/client/SREClient.java");
        String clientSource = Files.readString(clientPath);
        assertTrue(clientSource.contains("InstinctPolicy.nextToggleState("),
                "Instinct key must update toggle state through InstinctPolicy.nextToggleState");
        assertTrue(clientSource.contains("InstinctPolicy.stepLightLevel("),
                "Instinct light level must step smoothly through InstinctPolicy.stepLightLevel");
        assertTrue(clientSource.contains("!client.isWindowActive()"),
                "Unfocused window (e.g. Alt+Tab) must not toggle instinct");
        assertTrue(clientSource.contains("isHoldSpecialItem"),
                "Holding killer weapons (KnifeItem/GrenadeItem/YinYangSwordItem) must auto-activate instinct");
        assertTrue(clientSource.contains("instanceof KnifeItem"));
        assertTrue(clientSource.contains("context.client().execute(SREClient::resetInstinctState)"),
                "Game start/finish payloads must reset instinct state on the client render thread");
        assertTrue(clientSource.contains("InstinctPolicy.stepSpectatorHintDelay("),
                "Spectator instinct ActionBar hint must be driven by InstinctPolicy.stepSpectatorHintDelay");
    }

    @Test
    void spectatorInstinctHintDelaysOnceAndCancelsWhenEnabledOrRestricted() throws IOException {
        assertEquals(-1, InstinctPolicy.stepSpectatorHintDelay(-1, false, false),
                "Ineligible viewer must not arm spectator instinct hint");
        int delay = InstinctPolicy.stepSpectatorHintDelay(-1, true, false);
        assertEquals(InstinctPolicy.SPECTATOR_HINT_DELAY_TICKS, delay,
                "First eligible tick should arm the deferred spectator hint countdown");
        for (int i = InstinctPolicy.SPECTATOR_HINT_DELAY_TICKS - 1; i >= 0; i--) {
            delay = InstinctPolicy.stepSpectatorHintDelay(delay, true, false);
            assertEquals(i, delay);
        }
        assertEquals(-1, InstinctPolicy.stepSpectatorHintDelay(delay, true, true),
                "Once shown in a match, the hint must not re-arm");
        assertEquals(-1, InstinctPolicy.stepSpectatorHintDelay(10, false, false),
                "Turning on instinct or receiving a death penalty must immediately cancel a pending hint");

        for (String locale : List.of("zh_cn.json", "zh_tw.json", "en_us.json")) {
            String lang = Files.readString(Path.of("src/main/resources/assets/starrailexpress/lang").resolve(locale));
            assertTrue(lang.contains("\"message.starrailexpress.spectator.instinct_hint\""),
                    "Missing spectator instinct hint key in " + locale);
        }
    }
}
