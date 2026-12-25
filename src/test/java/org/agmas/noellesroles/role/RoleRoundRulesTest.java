// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RoleRoundRulesTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void voteWeightIsCalculatedFromTheMeetingPopulation() {
        assertEquals(3, ModMeetingRoleEvents.politicianWeight(25));
        assertEquals(2, ModMeetingRoleEvents.politicianWeight(24));
        assertEquals(2, ModMeetingRoleEvents.politicianWeight(1));
    }

    @Test
    void dousingThresholdRoundsDownWithAMinimumOfOne() {
        assertEquals(1, DousedPlayerComponent.Counts.threshold(1));
        assertEquals(1, DousedPlayerComponent.Counts.threshold(6));
        assertEquals(2, DousedPlayerComponent.Counts.threshold(7));
        assertEquals(2, DousedPlayerComponent.Counts.threshold(9));
        assertEquals(3, DousedPlayerComponent.Counts.threshold(10));
    }

    @Test
    void wrongGuessesRemainRetryableAndOnlyCorrectGuessesLockTarget() {
        var wrong = UUID.randomUUID();
        var correct = UUID.randomUUID();
        var legacyAttempts = new CompoundTag();
        legacyAttempts.putUUID(wrong.toString(), wrong);
        var guesses = new CompoundTag();
        guesses.putString(correct.toString(), "starrailexpress:killer");
        var tag = new CompoundTag();
        tag.put("attempted", legacyAttempts);
        tag.put("guesses", guesses);
        tag.putInt("wrongGuessCount", 1);

        var first = new RecorderPlayerComponent.GuessHistory();
        first.read(tag);
        assertFalse(first.hasGuessed(wrong));
        assertTrue(first.hasGuessed(correct));
        assertEquals(1, first.getCorrectGuesses());

        var synced = new CompoundTag();
        first.write(synced);
        var restored = new RecorderPlayerComponent.GuessHistory();
        restored.read(synced);
        assertFalse(restored.hasGuessed(wrong));
        assertTrue(restored.hasGuessed(correct));
        assertEquals(1, restored.getCorrectGuesses());
        assertEquals(1, synced.getInt("wrongGuessCount"));

        var killerId = net.minecraft.resources.ResourceLocation.parse("starrailexpress:killer");
        assertTrue(restored.record(wrong, killerId, false));
        assertFalse(restored.hasGuessed(wrong));
        assertEquals(1, restored.getCorrectGuesses());

        assertTrue(restored.record(wrong, killerId, true));
        assertTrue(restored.hasGuessed(wrong));
        assertEquals(2, restored.getCorrectGuesses());
        assertFalse(restored.record(wrong, killerId, true));
        assertFalse(restored.record(correct, killerId, true));

        var afterRetry = new CompoundTag();
        restored.write(afterRetry);
        assertEquals(2, afterRetry.getInt("wrongGuessCount"));
        assertEquals(20, RecorderPlayerComponent.GUESS_COOLDOWN_TICKS);

        restored.clear();
        assertFalse(restored.hasGuessed(wrong));
        assertFalse(restored.hasGuessed(correct));
        assertEquals(0, restored.getCorrectGuesses());
    }
}
