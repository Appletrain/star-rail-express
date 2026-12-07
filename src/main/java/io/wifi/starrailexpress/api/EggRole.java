// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.init.InitModRolesMax;
public class EggRole extends NormalRole {
    public EggRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        this.addFlag("bouns");
    }
    @Override public boolean canBeRandomed() {
        if (InitModRolesMax.isEggEnabled)
            return super.canBeRandomed();
        return false;
    }
}
