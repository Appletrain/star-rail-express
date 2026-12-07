// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.special.dirt;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
public class DirtRole extends SRERole {
    public DirtRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller, MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
}
