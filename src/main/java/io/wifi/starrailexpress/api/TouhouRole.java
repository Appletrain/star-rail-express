// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.init.InitModRolesMax;
public class TouhouRole extends NormalRole {
    public TouhouRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        this.addFlag("touhou");
    }
    @Override public boolean canBeRandomed() {
        if (InitModRolesMax.isTouhouEnabled)
            return super.canBeRandomed();
        return false;
    }
}
