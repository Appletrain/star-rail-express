// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import java.util.Random;
import org.agmas.noellesroles.utils.MathProblemsManager;

/** Deterministic rules shared with the screens. No references to client classes. */
public final class MinigameRules {
    private MinigameRules() {}
    private static final float[] WIDTH = {0.28f, 0.22f, 0.18f, 0.14f, 0.11f, 0.09f};
    private static final float[] SPEED = {0.030f, 0.038f, 0.045f, 0.053f, 0.060f, 0.068f};
    private static final int[] COST = {2, 3, 4, 7, 8, 9};
    public static int cost(int d) { return COST[d - 1]; }
    public static float speed(int d) { return SPEED[d - 1]; }
    public static float width(int d) { return WIDTH[d - 1]; }
    public static float target(Random rng) { return 0.15f + rng.nextFloat() * 0.70f; }

    public static boolean forged(long seed, int difficulty, int[] presses, long elapsed) {
        if (difficulty < 1 || difficulty > 6 || presses.length > cost(difficulty) + 4) return false;
        Random rng = new Random(seed);
        float pos = 0, velocity = speed(difficulty);
        int time = 0, hits = 0;
        for (int i = 0; i < presses.length; i++) {
            int tick = presses[i];
            if (tick < time || tick > 6000 || tick > elapsed + 10) return false;
            while (time < tick) {
                time++;
                pos += velocity;
                if (pos >= 1f) { pos = 1f; velocity = -Math.abs(velocity); }
                else if (pos <= 0f) { pos = 0f; velocity = Math.abs(velocity); }
            }
            if (Math.abs(pos - target(rng)) <= width(difficulty) && ++hits == cost(difficulty)) {
                return i == presses.length - 1;
            }
        }
        return false;
    }

    public static int[] pins(long seed, int length) {
        Random rng = new Random(seed);
        int[] pins = new int[length];
        for (int i = 0; i < length; i++) {
            int j = rng.nextInt(i + 1);
            pins[i] = pins[j];
            pins[j] = i;
        }
        return pins;
    }
    public static boolean unlocked(long seed, int length, float resistance, int[] steps) {
        if (length < 2 || length > steps.length) return false;
        int[] pins = pins(seed, length);
        Random rng = new Random(~seed);
        int index = 0;
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] < 0 || steps[i] >= length) return false;
            if (steps[i] == pins[index]) {
                if (++index == length) return i == steps.length - 1;
            } else if (rng.nextFloat() < resistance) return false;
        }
        return false;
    }

    public static boolean solved(long seed, boolean forced, int[] answers, long elapsed) {
        if (answers.length != (forced ? 5 : 10)) return false;
        var problems = new MathProblemsManager(seed);
        int seconds = 0;
        for (int answer : answers) {
            var question = problems.generateProblem(forced ? 1 : 2);
            if (answer != question.getCorrectIndex()) return false;
            seconds += question.getType() == 2 ? 8 : 4;
        }
        return elapsed >= 0 && elapsed <= seconds * 20L + 10;
    }

    public static boolean repaired(MinigameChallenge.Kind kind, long seed, int[] steps) {
        Random rng = new Random(seed);
        switch (kind) {
            case REACTOR -> {
                int target = 110 + rng.nextInt(11), temp = 140 + rng.nextInt(11);
                for (int step : steps) {
                    if (temp == target || (step != -1 && step != 1)) return false;
                    temp += step;
                }
                return temp == target;
            }
            case VALVE -> {
                boolean clockwise = rng.nextBoolean();
                double rotation = 0;
                for (int step : steps) {
                    double delta = Float.intBitsToFloat(step);
                    if (!Double.isFinite(delta) || Math.abs(delta) > Math.PI + 1e-6) return false;
                    if (clockwise ? delta < 0 : delta > 0) rotation += Math.abs(delta);
                    else if (Math.abs(delta) > 0.01) rotation = Math.max(0, rotation - Math.abs(delta) * 1.5);
                }
                return rotation >= Math.PI * 3 - 1e-4;
            }
            case DEBRIS -> {
                boolean held = false;
                float fire = 1f;
                for (int step : steps) {
                    if (step == 1) held = true;
                    else if (step == 0) held = false;
                    else if (step == 2 && held && fire > 0) fire -= 0.018f;
                    else return false;
                }
                return fire <= 0;
            }
            default -> { return false; }
        }
    }
}
