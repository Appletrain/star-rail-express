// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;
public class RandomColorUtil {
    public int cachedColor = 0;
    private int refreshTime;
    private long lastRefresh;
    private boolean gradient;
    private int targetColor;
    private int startColor;
    private long gradientStartTime;
    private static final int GRADIENT_DURATION = 1000;
    public RandomColorUtil(int refreshTime, boolean gradient) {
        this.refreshTime = refreshTime;
        this.gradient = gradient;
        this.lastRefresh = System.currentTimeMillis();
        this.targetColor = (int) (Math.random() * 0x1000000);
        this.startColor = this.targetColor;
        this.cachedColor = this.targetColor;
    }
    public int getOrRandomColor() {
        if (gradient) {
            return getGradientColor();
        } else {
            if (System.currentTimeMillis() - lastRefresh > refreshTime) {
                cachedColor = (int) (Math.random() * 0x1000000);
                lastRefresh = System.currentTimeMillis();
            }
            return cachedColor != 0 ? cachedColor : 0xFFFFFF;
        }
    }
    private int getGradientColor() {
        long now = System.currentTimeMillis();
        if (now - gradientStartTime >= GRADIENT_DURATION || startColor == targetColor) {
            startColor = targetColor;
            targetColor = (int) (Math.random() * 0x1000000);
            gradientStartTime = now;
        }
        float progress = (float) (now - gradientStartTime) / GRADIENT_DURATION;
        if (progress > 1.0f) { progress = 1.0f; }
        int startR = (startColor >> 16) & 0xFF;
        int startG = (startColor >> 8) & 0xFF;
        int startB = startColor & 0xFF;
        int targetR = (targetColor >> 16) & 0xFF;
        int targetG = (targetColor >> 8) & 0xFF;
        int targetB = targetColor & 0xFF;
        int currentR = (int) (startR + (targetR - startR) * progress);
        int currentG = (int) (startG + (targetG - startG) * progress);
        int currentB = (int) (startB + (targetB - startB) * progress);
        return (currentR << 16) | (currentG << 8) | currentB;
    }
}
