package org.agmas.noellesroles.packet;

import org.agmas.noellesroles.utils.MathProblemsManager;
import org.junit.jupiter.api.Test;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class MinigameRulesTest {
    @Test void examRequiresCompleteCorrectAnswersForTheIssuedTrial() {
        for (boolean forced : new boolean[]{true, false}) {
            var questions = new MathProblemsManager(42);
            var answers = new int[forced ? 5 : 10];
            for (int i = 0; i < answers.length; i++) answers[i] = questions.generateProblem(forced ? 1 : 2).getCorrectIndex();
            assertTrue(MinigameRules.solved(42, forced, answers, 200));
            assertFalse(MinigameRules.solved(42, forced, answers, 2000));
            answers[0]++;
            assertFalse(MinigameRules.solved(42, forced, answers, 200));
            assertFalse(MinigameRules.solved(42, forced, new int[0], 200));
        }
    }

    @Test void repairsRequireTheCorrespondingActions() {
        var rng = new Random(73);
        int target = 110 + rng.nextInt(11);
        int[] clicks = new int[140 + rng.nextInt(11) - target];
        java.util.Arrays.fill(clicks, -1);
        assertTrue(MinigameRules.repaired(MinigameChallenge.Kind.REACTOR, 73, clicks));
        clicks[0] = 1;
        assertFalse(MinigameRules.repaired(MinigameChallenge.Kind.REACTOR, 73, clicks));
        int delta = Float.floatToIntBits(new Random(73).nextBoolean() ? -2.5f : 2.5f);
        assertTrue(MinigameRules.repaired(MinigameChallenge.Kind.VALVE, 73, new int[]{delta, delta, delta, delta}));
        assertFalse(MinigameRules.repaired(MinigameChallenge.Kind.VALVE, 73, new int[]{Float.floatToIntBits(Float.NaN)}));
        int[] spray = new int[57];
        java.util.Arrays.fill(spray, 2);
        assertFalse(MinigameRules.repaired(MinigameChallenge.Kind.DEBRIS, 73, spray));
        spray[0] = 1;
        assertTrue(MinigameRules.repaired(MinigameChallenge.Kind.DEBRIS, 73, spray));
    }

    @Test void lockAndForgeValidateSequenceAndDifficulty() {
        int[] pins = MinigameRules.pins(7, 6);
        assertTrue(MinigameRules.unlocked(7, 6, 1, pins));
        pins[0] = pins[1];
        assertFalse(MinigameRules.unlocked(7, 6, 1, pins));
        assertFalse(MinigameRules.forged(7, 6, new int[]{1}, 40));
        assertFalse(MinigameRules.forged(7, 0, new int[]{1}, 40));
        for (int d = 1; d <= 6; d++) {
            Random rng = new Random(7);
            int[] times = new int[MinigameRules.cost(d)];
            float v = MinigameRules.speed(d), pos = 0;
            int tick = 0;
            for (int i = 0; i < times.length; i++) {
                float target = MinigameRules.target(rng);
                while (Math.abs(target - pos) > MinigameRules.width(d)) {
                    pos = Math.clamp(pos + v, 0f, 1f);
                    if (pos == 0 || pos == 1) v = -v;
                    tick++;
                    assertTrue(tick < 1000);
                }
                times[i] = tick;
            }
            assertTrue(MinigameRules.forged(7, d, times, tick));
        }
    }

    @Test void cookRejectsBadDimensionsAndImpossibleMovement() {
        assertTrue(CookingRound.score(2, new int[]{0, 0, 0}, 100).isEmpty());
        assertTrue(CookingRound.score(2, new int[]{640, 360, -3}, 100).isEmpty());
        int[] inputs = new int[201];
        inputs[0] = 640;
        inputs[1] = 360;
        assertTrue(CookingRound.score(2, inputs, 1).isEmpty());
        boolean caught = false;
        for (int seed = 0; seed < 20; seed++) {
            var effects = CookingRound.score(seed, inputs, 200);
            caught |= !effects.isEmpty();
            effects.forEach((id, time) -> {
                assertTrue(id != 0 && id >= -3 && id <= 7);
                assertTrue(time >= 0.5f && time <= 60);
            });
        }
        assertTrue(caught);
    }
}
