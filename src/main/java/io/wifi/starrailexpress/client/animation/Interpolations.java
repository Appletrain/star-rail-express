// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.animation;
import it.unimi.dsi.fastutil.doubles.Double2DoubleFunction;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
public class Interpolations {
    public static final AnimationChannel.Interpolation LINEAR = AnimationChannel.Interpolations.LINEAR;
    public static final AnimationChannel.Interpolation SPLINE = AnimationChannel.Interpolations.CATMULLROM;
    public static final InterpolationCreator STEP = steps -> easing(Interpolations.step((double) steps));
    public static final AnimationChannel.Interpolation EASE_IN_QUADRATIC = easing(easeIn(Interpolations::quadratic));
    public static final AnimationChannel.Interpolation EASE_OUT_QUADRATIC = easing(easeOut(Interpolations::quadratic));
    public static final AnimationChannel.Interpolation EASE_IN_OUT_QUADRATIC = easing(easeInOut(Interpolations::quadratic));
    public static final AnimationChannel.Interpolation EASE_IN_CUBIC = easing(easeIn(Interpolations::cubic));
    public static final AnimationChannel.Interpolation EASE_OUT_CUBIC = easing(easeOut(Interpolations::cubic));
    public static final AnimationChannel.Interpolation EASE_IN_OUT_CUBIC = easing(easeInOut(Interpolations::cubic));
    public static final AnimationChannel.Interpolation EASE_IN_QUARTIC = easing(easeIn(pow(4)));
    public static final AnimationChannel.Interpolation EASE_OUT_QUARTIC = easing(easeOut(pow(4)));
    public static final AnimationChannel.Interpolation EASE_IN_OUT_QUARTIC = easing(easeInOut(pow(4)));
    public static final AnimationChannel.Interpolation EASE_IN_QUINTIC = easing(easeIn(pow(5)));
    public static final AnimationChannel.Interpolation EASE_OUT_QUINTIC = easing(easeOut(pow(5)));
    public static final AnimationChannel.Interpolation EASE_IN_OUT_QUINTIC = easing(easeInOut(pow(5)));
    public static final AnimationChannel.Interpolation EASE_IN_EXPO = easing(easeIn(Interpolations::exp));
    public static final AnimationChannel.Interpolation EASE_OUT_EXPO = easing(easeOut(Interpolations::exp));
    public static final AnimationChannel.Interpolation EASE_IN_OUT_EXPO = easing(easeInOut(Interpolations::exp));
    public static final AnimationChannel.Interpolation EASE_IN_CIRCLE = easing(easeIn(Interpolations::circle));
    public static final AnimationChannel.Interpolation EASE_OUT_CIRCLE = easing(easeOut(Interpolations::circle));
    public static final AnimationChannel.Interpolation EASE_IN_OUT_CIRCLE = easing(easeInOut(Interpolations::circle));
    public static final InterpolationCreator EASE_IN_BACK = overshoot -> easing(easeIn(Interpolations.back((double) overshoot)));
    public static final InterpolationCreator EASE_OUT_BACK = overshoot -> easing(easeOut(Interpolations.back((double) overshoot)));
    public static final InterpolationCreator EASE_IN_OUT_BACK = overshoot -> easing(easeInOut(Interpolations.back((double) overshoot)));
    public static final InterpolationCreator EASE_IN_BOUNCE = bounciness -> easing(easeIn(Interpolations.bounce((double) bounciness)));
    public static final InterpolationCreator EASE_OUT_BOUNCE = bounciness -> easing(easeOut(Interpolations.bounce((double) bounciness)));
    public static final InterpolationCreator EASE_IN_OUT_BOUNCE = bounciness -> easing(easeInOut(Interpolations.bounce((double) bounciness)));
    public static final AnimationChannel.Interpolation EASE_IN_SINE = easing(easeIn(Interpolations::sine));
    public static final AnimationChannel.Interpolation EASE_OUT_SINE = easing(easeOut(Interpolations::sine));
    public static final AnimationChannel.Interpolation EASE_IN_OUT_SINE = easing(easeInOut(Interpolations::sine));
    public static final InterpolationCreator EASE_IN_ELASTIC = bounciness -> easing(easeIn(Interpolations.elastic((double) bounciness)));
    public static final InterpolationCreator EASE_OUT_ELASTIC = bounciness -> easing(easeOut(Interpolations.elastic((double) bounciness)));
    public static final InterpolationCreator EASE_IN_OUT_ELASTIC = bounciness -> easing(easeInOut(Interpolations.elastic((double) bounciness)));
    private static AnimationChannel.Interpolation easing(Double2DoubleFunction easing) {
        return (output, delta, keyframes, currentFrame, targetFrame, strength) -> {
            Vector3f vector3f = keyframes[currentFrame].target();
            Vector3f vector3f2 = keyframes[targetFrame].target();
            double eased = delta <= 0 ? 0 : delta >= 1 ? 1 : easing.apply((double) delta);
            output.set(Mth.lerp(eased, vector3f.x(), vector3f2.x()), Mth.lerp(eased, vector3f.y(), vector3f2.y()), Mth.lerp(eased, vector3f.z(), vector3f2.z()));
            return output;
        };
    }
    static Double2DoubleFunction easeIn(Double2DoubleFunction function) { return function; }
    static Double2DoubleFunction easeOut(Double2DoubleFunction function) { return time -> 1 - function.apply(1 - time); }
    static Double2DoubleFunction easeInOut(Double2DoubleFunction function) {
        return time -> {
            if (time < 0.5d)
                return function.apply(time * 2d) / 2d;
            return 1 - function.apply((1 - time) * 2d) / 2d;
        };
    }
    static double quadratic(double n) { return n * n; }
    static double cubic(double n) { return n * n * n; }
    static double sine(double n) { return 1 - Math.cos(n * Math.PI / 2f); }
    static double circle(double n) { return 1 - Math.sqrt(1 - n * n); }
    static double exp(double n) { return Math.pow(2, 10 * (n - 1)); }
    static Double2DoubleFunction elastic(Double n) {
        double n2 = n == null ? 1 : n;
        return t -> 1 - Math.pow(Math.cos(t * Math.PI / 2f), 3) * Math.cos(t * n2 * Math.PI);
    }
    static Double2DoubleFunction bounce(Double n) {
        final double n2 = n == null ? 0.5d : n;
        Double2DoubleFunction one = x -> 121f / 16f * x * x;
        Double2DoubleFunction two = x -> 121f / 4f * n2 * Math.pow(x - 6f / 11f, 2) + 1 - n2;
        Double2DoubleFunction three = x -> 121 * n2 * n2 * Math.pow(x - 9f / 11f, 2) + 1 - n2 * n2;
        Double2DoubleFunction four = x -> 484 * n2 * n2 * n2 * Math.pow(x - 10.5f / 11f, 2) + 1 - n2 * n2 * n2;
        return t -> Math.min(Math.min(one.apply(t), two.apply(t)), Math.min(three.apply(t), four.apply(t)));
    }
    static Double2DoubleFunction back(Double n) {
        final double n2 = n == null ? 1.70158d : n * 1.70158d;
        return t -> t * t * ((n2 + 1) * t - n2);
    }
    static Double2DoubleFunction pow(double n) { return t -> Math.pow(t, n); }
    static Double2DoubleFunction step(Double n) {
        double n2 = n == null ? 2 : n;
        if (n2 < 2)
            throw new IllegalArgumentException("Steps must be >= 2, got: " + n2);
        final int steps = (int) n2;
        return t -> {
            double result = 0;
            if (t < 0)
                return result;
            double stepLength = (1 / (double) steps);
            if (t > (result = (steps - 1) * stepLength))
                return result;
            int testIndex;
            int leftBorderIndex = 0;
            int rightBorderIndex = steps - 1;
            while (rightBorderIndex - leftBorderIndex != 1) {
                testIndex = leftBorderIndex + (rightBorderIndex - leftBorderIndex) / 2;
                if (t >= testIndex * stepLength) {
                    leftBorderIndex = testIndex;
                } else { rightBorderIndex = testIndex; }
            }
            return leftBorderIndex * stepLength;
        };
    }
    public interface InterpolationCreator {
        AnimationChannel.Interpolation configure(float value);
    }
}
