// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import net.minecraft.util.RandomSource;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Replay the pan controls against the same drops, integer pixel rounding and catch window as the HUD. */
public final class CookingRound {
    private CookingRound() {}
    public record Drop(int x, int size, int effect, float seconds, int delay) {}
    public static Drop next(RandomSource rng, int left, int width, int pixel) {
        int id;
        do { id = rng.nextInt(-3, 8); } while (id == 0);
        rng.nextGaussian(); // Keep the original spawn sequence.
        int delay = rng.nextInt(15);
        float fraction = rng.nextFloat();
        int size = 16 * pixel + (int) (10 * pixel * fraction - 5 * pixel);
        return new Drop(rng.nextInt(left, width - 16 * pixel), size, id, 14.5f * fraction + 0.5f, delay);
    }

    private static final class Falling {
        final Drop drop;
        int y;
        float velocity;
        boolean removed;
        Falling(Drop drop) { this.drop = drop; }
    }

    public static Map<Integer, Float> score(long seed, int[] steps, long elapsed) {
        if (steps.length < 3 || steps.length > 202 || steps.length - 2 > elapsed + 10) return Map.of();
        int width = steps[0], height = steps[1];
        if (width < 160 || width > 16384 || height < 120 || height > 16384) return Map.of();
        int left = (int) (width * (1f - 0.8f)), pixel = 1;
        while (240 * (pixel + 1) < width - left) pixel++;
        int pan = left, panWidth = 23 * pixel, bottom = height - pixel;
        int speed = (int) (width * (1f - 0.8f) / 10), delay = 0;
        var drops = new ArrayDeque<Falling>();
        var result = new HashMap<Integer, Float>();
        var rng = RandomSource.create(seed);
        for (int i = 2; i < steps.length; i++) {
            if (steps[i] < -2 || steps[i] > 2) return Map.of();
            if (drops.size() < 15 && delay <= 0) {
                Drop drop = next(rng, left, width, pixel);
                drops.add(new Falling(drop));
                delay = drop.delay;
            }
            pan = Math.clamp(pan + speed * steps[i], left, width - panWidth);
            for (Falling f : drops) {
                if (f.removed) continue;
                f.velocity += (float) (2 * height) / 1600;
                f.y = (int) (f.y + f.velocity);
                Drop d = f.drop;
                if (f.y < bottom && f.y + d.size >= bottom && d.x < pan + panWidth && d.x + d.size > pan) {
                    result.merge(d.effect, d.seconds, (a, b) -> Math.min(60f, a + b));
                    f.removed = true;
                } else if (f.y > height) f.removed = true;
            }
            while (!drops.isEmpty() && drops.peek().removed) drops.remove();
            delay--;
        }
        return result;
    }
}
