// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.network.StaminaSyncS2CPayload;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaminaExhaustionRulesTest {

    @Test
    void lowStaminaAboveZeroDoesNotTriggerExhaustionAndAllowsResumingSprint() {
        float maxStamina = 200f;
        float stamina = 25f; // 12.5%, below 20% but not depleted
        boolean exhausted = false;

        // Sprinting down from 12.5% to 5% without hitting 0 must not enter exhaustion
        for (int i = 0; i < 15; i++) {
            var res = StaminaExhaustionRules.step(stamina, exhausted, true, maxStamina, 0.4f);
            stamina = res.stamina();
            exhausted = res.exhausted();
            assertFalse(exhausted);
            assertFalse(res.stopSprinting());
        }
        assertEquals(10f, stamina, 1.0e-4f);

        // Resting recovers smoothly and player can immediately sprint again before reaching 20%
        var rest = StaminaExhaustionRules.step(stamina, false, false, maxStamina, 0.4f);
        assertFalse(rest.exhausted());
        assertEquals(10.4f, rest.stamina(), 1.0e-4f);

        var resume = StaminaExhaustionRules.step(rest.stamina(), false, true, maxStamina, 0.4f);
        assertFalse(resume.exhausted());
        assertFalse(resume.stopSprinting());
        assertEquals(9.4f, resume.stamina(), 1.0e-4f);
    }

    @Test
    void depletingToZeroEntersExhaustionAndUnlocksAtExactTwentyPercentThreshold() {
        float maxStamina = 200f; // Civilian default: 10s sprint -> 20% threshold = 40 ticks
        float recoveryRate = 0.4f;

        // Final sprinting tick depletes stamina to 0 -> enters exhaustion and stops sprint
        var depleted = StaminaExhaustionRules.step(1.0f, false, true, maxStamina, recoveryRate);
        assertEquals(0.0f, depleted.stamina(), 1.0e-5f);
        assertTrue(depleted.exhausted());
        assertTrue(depleted.stopSprinting());

        // Attempting to sprint during exhaustion is rejected while stamina still recovers
        float stamina = depleted.stamina();
        boolean exhausted = depleted.exhausted();
        for (int tick = 1; tick <= 99; tick++) {
            var step = StaminaExhaustionRules.step(stamina, exhausted, true, maxStamina, recoveryRate);
            stamina = step.stamina();
            exhausted = step.exhausted();
            assertTrue(step.stopSprinting(), "Sprint attempt while exhausted must be stopped on tick " + tick);
            assertTrue(exhausted, "Must remain exhausted below 20% on tick " + tick + " (stamina=" + stamina + ")");
        }
        assertEquals(39.6f, stamina, 1.0e-3f);

        // 100th tick reaches 40.0f (20%) -> unlocks exhaustion
        var unlocked = StaminaExhaustionRules.step(stamina, exhausted, false, maxStamina, recoveryRate);
        assertEquals(40.0f, unlocked.stamina(), 1.0e-3f);
        assertFalse(unlocked.exhausted());
        assertFalse(unlocked.stopSprinting());
    }

    @Test
    void floatAccumulationAtThresholdUnlocksWithoutOffByOneStall() {
        // 50 * 0.20 = 10.0; 25 * 0.4f in IEEE-754 float may land at 9.999999f
        float maxStamina = 50f;
        float stamina = 0f;
        boolean exhausted = true;
        for (int i = 0; i < 24; i++) {
            var res = StaminaExhaustionRules.step(stamina, exhausted, false, maxStamina, 0.4f);
            stamina = res.stamina();
            exhausted = res.exhausted();
            assertTrue(exhausted);
        }
        var tick25 = StaminaExhaustionRules.step(stamina, exhausted, false, maxStamina, 0.4f);
        assertFalse(tick25.exhausted(), "25th recovery tick should cross 20% unlock threshold cleanly");
    }

    @Test
    void sentinelResetAndInfiniteStaminaAlwaysClearExhaustion() {
        var resetStep = StaminaExhaustionRules.step(-1f, true, false, 200f, 0.4f);
        assertEquals(200f, resetStep.stamina(), 1.0e-5f);
        assertFalse(resetStep.exhausted());
        assertFalse(resetStep.stopSprinting());

        var infiniteStep = StaminaExhaustionRules.step(0f, true, true, Integer.MAX_VALUE, 0.4f);
        assertFalse(infiniteStep.exhausted());
        assertFalse(infiniteStep.stopSprinting());
    }

    @Test
    void externalStaminaWritesMaintainHysteresisSemantics() {
        float max = 200f; // 20% = 40f

        // External drain to 0 (Silencer / Jade General / Zipline hitting 0) enters exhaustion
        assertTrue(StaminaExhaustionRules.resolveExhaustedAfterExternalSet(0f, false, max, true));

        // Partial external drain staying above 0 (e.g. Mortician bell 100 -> 20) does NOT enter exhaustion
        assertFalse(StaminaExhaustionRules.resolveExhaustedAfterExternalSet(20f, false, max, true));

        // Small external restore staying below 20% keeps exhaustion active
        assertTrue(StaminaExhaustionRules.resolveExhaustedAfterExternalSet(30f, true, max, true));

        // External restore crossing >= 20% (ShilijiaItem / CakeMaker / command) unlocks exhaustion
        assertFalse(StaminaExhaustionRules.resolveExhaustedAfterExternalSet(40f, true, max, true));
        assertFalse(StaminaExhaustionRules.resolveExhaustedAfterExternalSet(110f, true, max, true));

        // Reset sentinel (-1) and inactive/infinite rounds always clear exhaustion
        assertFalse(StaminaExhaustionRules.resolveExhaustedAfterExternalSet(-1f, true, max, true));
        assertFalse(StaminaExhaustionRules.resolveExhaustedAfterExternalSet(0f, true, max, false));
        assertFalse(StaminaExhaustionRules.resolveExhaustedAfterExternalSet(0f, true, Integer.MAX_VALUE, true));
    }

    @Test
    void staminaSyncPayloadRoundTripsCleanly() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        StaminaSyncS2CPayload original = new StaminaSyncS2CPayload(37.6f, true);
        StaminaSyncS2CPayload.CODEC.encode(buf, original);
        StaminaSyncS2CPayload decoded = StaminaSyncS2CPayload.CODEC.decode(buf);
        assertEquals(37.6f, decoded.stamina(), 1.0e-5f);
        assertTrue(decoded.exhausted());

        buf.clear();
        StaminaSyncS2CPayload reset = new StaminaSyncS2CPayload(-1f, false);
        StaminaSyncS2CPayload.CODEC.encode(buf, reset);
        StaminaSyncS2CPayload decodedReset = StaminaSyncS2CPayload.CODEC.decode(buf);
        assertEquals(-1f, decodedReset.stamina(), 1.0e-5f);
        assertFalse(decodedReset.exhausted());
    }

    @Test
    void serverCommonClassesRemainFreeOfClientDescriptorsAndKeepHudOverload() throws Exception {
        for (String internalName : List.of(
                "io/wifi/starrailexpress/util/StaminaExhaustionRules",
                "io/wifi/starrailexpress/network/StaminaSyncS2CPayload")) {
            List<String> violations = new ArrayList<>();
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(internalName + ".class")) {
                assertNotNull(in, "Missing compiled class: " + internalName);
                new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                        if (desc.contains("Lnet/minecraft/client/")
                                || desc.contains("Lcom/mojang/blaze3d/")
                                || desc.contains("Lorg/lwjgl/")) {
                            violations.add(internalName + "#" + name + desc);
                        }
                        return null;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            assertTrue(violations.isEmpty(), "Common class leaked client descriptors: " + violations);
        }

        // Verify TrainHudChrome keeps backward-compatible 8-arg overload and wires 9-arg exhausted overload
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/TrainHudChrome.class")) {
            assertNotNull(in);
            ClassNode cn = new ClassNode();
            new ClassReader(in).accept(cn, 0);
            boolean hasLegacy8Arg = false;
            boolean hasExhausted9Arg = false;
            for (MethodNode mn : cn.methods) {
                if (!"drawBrassStaminaGauge".equals(mn.name)) {
                    continue;
                }
                if (mn.desc.endsWith("Lnet/minecraft/resources/ResourceLocation;)V")) {
                    hasLegacy8Arg = true;
                } else if (mn.desc.endsWith("Lnet/minecraft/resources/ResourceLocation;Z)V")) {
                    hasExhausted9Arg = true;
                }
            }
            assertTrue(hasLegacy8Arg, "Must preserve 8-arg drawBrassStaminaGauge overload");
            assertTrue(hasExhausted9Arg, "Must expose 9-arg drawBrassStaminaGauge overload with staminaExhausted");
        }
    }
}
