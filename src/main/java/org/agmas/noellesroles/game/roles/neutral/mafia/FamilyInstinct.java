// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.mafia;

import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import org.jetbrains.annotations.Nullable;

public final class FamilyInstinct {
    private static final int LIGHT_BLUE = 0xFF87CEEB;
    private static final int BROWN = 0xFF8B4513;

    private FamilyInstinct() {}

    public static int color(boolean viewerIsGodfather, boolean targetIsGodfather) {
        return viewerIsGodfather || targetIsGodfather ? LIGHT_BLUE : BROWN;
    }

    public static TrueFalseAndCustomResult<Integer> highlight(@Nullable Integer serverColor, double distanceSquared) {
        // Only family marks bypass the ordinary range limit. Other abilities can also supply colors.
        if (serverColor != null && (serverColor == LIGHT_BLUE || serverColor == BROWN)) {
            return TrueFalseAndCustomResult.custom(serverColor);
        }
        return distanceSquared > 20 * 20 ? TrueFalseAndCustomResult.disallow() : TrueFalseAndCustomResult.pass();
    }
}
