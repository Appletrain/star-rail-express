package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import io.wifi.starrailexpress.contract.client.NocturnalDesignTokens;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ClientPresentationContractTest {
    @Test
    void layerSuppressionReadsLiveStateAndCombinesIndependentRules() {
        var first = new AtomicBoolean();
        var second = new AtomicBoolean();
        var timer = HudVisibilityGate.Layer.TIMER;
        HudVisibilityGate.register(layer -> layer == timer && first.get());
        HudVisibilityGate.register(layer -> layer == timer && second.get());
        try {
            assertFalse(HudVisibilityGate.suppressed(timer));
            second.set(true);
            assertTrue(HudVisibilityGate.suppressed(timer));
            first.set(true);
            second.set(false);
            assertTrue(HudVisibilityGate.suppressed(timer));
            assertFalse(HudVisibilityGate.suppressed(HudVisibilityGate.Layer.LOBBY));
            first.set(false);
            assertFalse(HudVisibilityGate.suppressed(timer));
        } finally {
            first.set(false);
            second.set(false);
        }
    }

    @Test
    void lowMotionSwitchSnapsAnInFlightSpringWithoutRetainingVelocity() {
        var lowMotion = new AtomicBoolean();
        NocturnalDesignTokens.bindLowMotionProvider(lowMotion::get);
        try {
            var spring = new NocturnalDesignTokens.Spring1D();
            spring.setTarget(20f);
            assertTrue(spring.update(0.016f) > 0);
            assertNotEquals(0f, spring.vel());
            lowMotion.set(true);
            assertEquals(20f, spring.update(0f));
            assertEquals(0f, spring.vel());
            spring.setTarget(12f);
            assertTrue(spring.isAtRest(12f));
        } finally {
            NocturnalDesignTokens.bindLowMotionProvider(() -> false);
        }
    }

    @Test
    void chatHudMixinChecksVisibilityGateBeforeVanillaHudBypass() throws Exception {
        var source = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/io/wifi/starrailexpress/mixin/client/restrictions/ChatHudMixin.java"));
        int gateIdx = source.indexOf("HudVisibilityGate.suppressed(HudVisibilityGate.Layer.CHAT)");
        int vanillaHudIdx = source.indexOf("SREClient.shouldRenderVanillaHud()");
        assertTrue(gateIdx > 0, "ChatHudMixin must check HudVisibilityGate.Layer.CHAT directly");
        assertTrue(vanillaHudIdx > gateIdx,
                "ChatHudMixin must enforce HudVisibilityGate.Layer.CHAT before shouldRenderVanillaHud() short-circuit");
    }
}
