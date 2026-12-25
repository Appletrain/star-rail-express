// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SREWorldBlackoutAlignmentTest {

    @Test
    void effectRemainingTicksAlignsWithOriginalDebuffCountdownAndCapsToBlackout() {
        // 10s (200 ticks) debuff during a 25s (500 ticks) blackout counts down tick by tick.
        int remaining = 200;
        for (int t = 1; t <= 60; t++) {
            remaining = BlackoutEffectCountdown.stepRemaining(remaining, 500 - t, true);
        }
        assertEquals(140, remaining);

        // 20s (400 ticks) enhanced debuff reaches 0 before blackout lights return.
        int enhanced = 400;
        for (int t = 1; t <= 400; t++) {
            enhanced = BlackoutEffectCountdown.stepRemaining(enhanced, 500 - t, true);
        }
        assertEquals(0, enhanced);

        // Extending an active blackout extends the remaining debuff window but caps at remaining blackout ticks.
        assertEquals(240, BlackoutEffectCountdown.extendRemaining(140, 500, 100, 3));
        assertEquals(300, BlackoutEffectCountdown.extendRemaining(250, 300, 100, 3));
        assertEquals(0, BlackoutEffectCountdown.extendRemaining(0, 500, 100, 3));

        // Short blackout caps remaining debuff so returnees never receive blindness past blackout end.
        assertEquals(15, BlackoutEffectCountdown.stepRemaining(180, 15, true));
        assertEquals(0, BlackoutEffectCountdown.stepRemaining(180, 100, false));
        assertEquals(0, BlackoutEffectCountdown.stepRemaining(180, 0, true));
    }

    @Test
    void playBlackoutSoundDefersPlayersInsideTarotMeetingAndExposesSinglePlayerApply() throws IOException {
        var node = new ClassNode();
        try (var in = getClass().getResourceAsStream("/io/wifi/starrailexpress/cca/SREWorldBlackoutComponent.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        Set<String> playCalls = new HashSet<>();
        boolean hasApplyMethod = false;
        for (var method : node.methods) {
            if (method.name.equals("applyActiveBlackoutToPlayer")) {
                hasApplyMethod = true;
            }
            if (!method.name.equals("playBlackoutSound")) continue;
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call) {
                    playCalls.add(call.owner + "#" + call.name);
                }
            }
        }
        assertTrue(hasApplyMethod, "SREWorldBlackoutComponent must expose applyActiveBlackoutToPlayer");
        assertTrue(playCalls.contains("org/agmas/noellesroles/game/roles/innocence/fool/TarotAssemblyManager#isInTarotMeeting"),
                "playBlackoutSound must skip players currently inside Tarot Assembly so they receive aligned debuff upon returning");
    }
}
