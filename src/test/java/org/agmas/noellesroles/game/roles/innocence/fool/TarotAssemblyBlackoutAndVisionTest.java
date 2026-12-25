// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TarotAssemblyBlackoutAndVisionTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void meetingVisionRefreshStaysAboveVanillaFlickerThreshold() {
        assertTrue(TarotAssemblyManager.MEETING_VISION_REFRESH_TICKS > 200,
                "Fool meeting night vision must stay above 200 ticks to prevent vanilla night-vision flicker");
        assertTrue(TarotAssemblyManager.MEETING_VISION_REFRESH_TICKS <= 300,
                "Fool meeting night vision should remain short-lived if ever orphaned");
    }

    @Test
    void shouldClearMeetingVisionClearsMeetingEffectEvenAfterTimeFreezeButPreservesExternalVision() {
        MobEffectInstance normalMeetingVision = new MobEffectInstance(
                MobEffects.NIGHT_VISION, TarotAssemblyManager.MEETING_VISION_REFRESH_TICKS - 10, 0, false, false, false);
        assertTrue(TarotAssemblyManager.shouldClearMeetingVision(normalMeetingVision, 1260L, 1010L));

        // Even if time freeze pushed gameTime ahead relative to effect duration, meeting vision must still clear.
        assertTrue(TarotAssemblyManager.shouldClearMeetingVision(normalMeetingVision, 1260L, 1360L));
        assertTrue(TarotAssemblyManager.shouldClearMeetingVision(normalMeetingVision, null, 1360L));

        // Longer, higher-amplifier, or infinite night vision from another source must not be cleared.
        MobEffectInstance longerExternal = new MobEffectInstance(
                MobEffects.NIGHT_VISION, TarotAssemblyManager.MEETING_VISION_REFRESH_TICKS + 100, 0, false, false, false);
        assertFalse(TarotAssemblyManager.shouldClearMeetingVision(longerExternal, 1260L, 1010L));

        MobEffectInstance ampExternal = new MobEffectInstance(
                MobEffects.NIGHT_VISION, 220, 1, false, false, false);
        assertFalse(TarotAssemblyManager.shouldClearMeetingVision(ampExternal, 1260L, 1010L));

        MobEffectInstance infiniteExternal = new MobEffectInstance(
                MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false, false);
        assertFalse(TarotAssemblyManager.shouldClearMeetingVision(infiniteExternal, 1260L, 1010L));

        assertFalse(TarotAssemblyManager.shouldClearMeetingVision(null, 1260L, 1010L));
    }

    @Test
    void teleportBackAndJoinReapplyActiveBlackoutAfterClearingMeetingEffects() throws IOException {
        var node = new ClassNode();
        try (var in = getClass().getResourceAsStream(
                "/org/agmas/noellesroles/game/roles/innocence/fool/TarotAssemblyManager.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        boolean teleportBackOrderOk = false;
        boolean joinCallsReapply = false;
        boolean joinCallsClear = false;
        for (var method : node.methods) {
            if (method.name.equals("teleportBack")) {
                int idx = 0;
                int clearIdx = -1;
                int reapplyIdx = -1;
                for (var insn : method.instructions) {
                    if (insn instanceof MethodInsnNode call) {
                        if (call.name.equals("clearMeetingEffects")) clearIdx = idx;
                        if (call.name.equals("reapplyActiveBlackoutOnReturn")) reapplyIdx = idx;
                    }
                    idx++;
                }
                teleportBackOrderOk = clearIdx >= 0 && reapplyIdx > clearIdx;
            } else if (method.name.startsWith("lambda$registerEvents$")) {
                Set<String> calls = new HashSet<>();
                for (var insn : method.instructions) {
                    if (insn instanceof MethodInsnNode call) calls.add(call.name);
                }
                if (calls.contains("resolvePendingOrFallbackPos")) {
                    joinCallsClear = calls.contains("clearMeetingEffects");
                    joinCallsReapply = calls.contains("reapplyActiveBlackoutOnReturn");
                }
            }
        }
        assertTrue(teleportBackOrderOk,
                "teleportBack must call clearMeetingEffects before reapplyActiveBlackoutOnReturn");
        assertTrue(joinCallsClear && joinCallsReapply,
                "JOIN return handler must clear meeting effects and reapply active blackout");
    }
}
