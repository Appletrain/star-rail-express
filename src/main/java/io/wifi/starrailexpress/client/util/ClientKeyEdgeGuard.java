// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.util;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Shared client key-repeat and rising-edge guard for toggle and single-shot hotkeys.
 *
 * <p>In Minecraft 1.21.1, {@code KeyboardHandler#keyPress} delivers {@link GLFW#GLFW_REPEAT}
 * both to {@code Screen#keyPressed} and to {@link KeyMapping#click}, causing bare
 * {@code consumeClick()} toggles and same-key open/close screens to oscillate while held.
 */
@Environment(EnvType.CLIENT)
public final class ClientKeyEdgeGuard {
    private static final int NO_ACTIVE_EVENT = -1;
    private static int currentKeyAction = NO_ACTIVE_EVENT;

    private ClientKeyEdgeGuard() {
    }

    /** Records the active GLFW action during a synchronous {@code KeyboardHandler#keyPress} call. */
    public static int pushKeyEventAction(int action) {
        int previous = currentKeyAction;
        currentKeyAction = action;
        return previous;
    }

    /** Restores the previous GLFW action when exiting {@code KeyboardHandler#keyPress}. */
    public static void popKeyEventAction(int previous) {
        currentKeyAction = previous;
    }

    /**
     * Returns {@code true} only while synchronously inside a {@link GLFW#GLFW_REPEAT}
     * {@code KeyboardHandler#keyPress} dispatch. Direct/synthetic calls to {@code Screen#keyPressed}
     * outside GLFW dispatch return {@code false}.
     */
    public static boolean isRepeatEvent() {
        return currentKeyAction == GLFW.GLFW_REPEAT;
    }

    /** Drains all queued clicks on {@code key} and returns {@code true} if at least one was present. */
    public static boolean drainClicks(@Nullable KeyMapping key) {
        if (key == null) {
            return false;
        }
        boolean hadClick = false;
        while (key.consumeClick()) {
            hadClick = true;
        }
        return hadClick;
    }

    /**
     * Queries the underlying GLFW physical down state for {@code key}. Used strictly to hold back
     * re-triggers across {@code Screen} transitions (where vanilla {@code KeyMapping.releaseAll()}
     * clears {@code isDown}), never to fire an action bypassing {@code KeyMapping} restriction mixins.
     */
    public static boolean isPhysicallyDown(@Nullable Minecraft client, @Nullable KeyMapping key) {
        if (client == null || key == null || key.isUnbound()) {
            return false;
        }
        try {
            if (client.getWindow() == null) {
                return false;
            }
            long window = client.getWindow().getWindow();
            if (window == 0L) {
                return false;
            }
            InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(key);
            if (bound == null || bound.equals(InputConstants.UNKNOWN)) {
                return false;
            }
            int code = bound.getValue();
            if (bound.getType() == InputConstants.Type.KEYSYM) {
                return code >= GLFW.GLFW_KEY_SPACE
                        && code <= GLFW.GLFW_KEY_LAST
                        && InputConstants.isKeyDown(window, code);
            }
            if (bound.getType() == InputConstants.Type.MOUSE) {
                return code >= 0
                        && code <= GLFW.GLFW_MOUSE_BUTTON_LAST
                        && GLFW.glfwGetMouseButton(window, code) == GLFW.GLFW_PRESS;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Per-keybind rising-edge latch that drains {@code clickCount} on every poll, ignores
     * {@link GLFW#GLFW_REPEAT} while held, still catches sub-tick taps, and optionally suppresses
     * re-opening until physical release across {@code Screen} close transitions.
     */
    public static final class KeyLatch {
        private boolean wasDown;
        private boolean waitPhysicalRelease;

        /** Pure state transition suitable for JVM unit tests without Minecraft bootstrap. */
        public boolean step(boolean isDown, boolean hadClick, boolean physicallyDown) {
            if (waitPhysicalRelease) {
                if (physicallyDown || isDown) {
                    wasDown = isDown;
                    return false;
                }
                waitPhysicalRelease = false;
                wasDown = false;
            }
            boolean triggered = hadClick && !wasDown;
            wasDown = isDown;
            return triggered;
        }

        /** Pure state transition when physical-release suppression is not active. */
        public boolean step(boolean isDown, boolean hadClick) {
            return step(isDown, hadClick, false);
        }

        /**
         * Drains queued clicks on {@code key} and returns {@code true} only on a fresh press edge.
         */
        public boolean consumeRisingEdge(@Nullable Minecraft client, @Nullable KeyMapping key) {
            if (key == null) {
                reset();
                return false;
            }
            boolean hadClick = drainClicks(key);
            boolean down = key.isDown();
            boolean physDown = waitPhysicalRelease && isPhysicallyDown(client, key);
            return step(down, hadClick, physDown);
        }

        /** Convenience overload when cross-screen physical-release suppression is not used. */
        public boolean consumeRisingEdge(@Nullable KeyMapping key) {
            return consumeRisingEdge(null, key);
        }

        /**
         * Arms physical-release suppression (e.g. when a hotkey opens or closes a {@code Screen})
         * so holding the key across {@code KeyMapping.releaseAll()} will not re-trigger on repeat.
         */
        public void suppressUntilRelease(@Nullable KeyMapping key) {
            drainClicks(key);
            wasDown = true;
            waitPhysicalRelease = true;
        }

        public void reset() {
            wasDown = false;
            waitPhysicalRelease = false;
        }
    }
}
