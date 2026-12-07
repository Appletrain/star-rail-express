// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import net.minecraft.resources.ResourceLocation;
public class NormalRole extends SRERole {
    public NormalRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        this.setPassiveIncome(canUseKiller);
        this.setNeutrals(isInnocent == false && canUseKiller == false);
    }
}
