// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

final class InstinctPolicy {
    private InstinctPolicy() {
    }

    static boolean isEnabled(boolean toggleEnabled, boolean holdingSpecialItem, boolean canUseInstinct,
            boolean aliveInSurvival, boolean spectatingOrCreative) {
        return (toggleEnabled && ((canUseInstinct && aliveInSurvival) || spectatingOrCreative))
                || (canUseInstinct && holdingSpecialItem);
    }
}
