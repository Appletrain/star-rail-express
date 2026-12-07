// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.manipulator;
import io.wifi.starrailexpress.api.NormalRole;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
public class ManipulatorRole extends NormalRole {
    public ManipulatorRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    @Override public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        final var manipulatorPlayerComponent = ManipulatorPlayerComponent.KEY.getNullable(victim);
        if (manipulatorPlayerComponent != null) {
            manipulatorPlayerComponent.clearControlAndWander();
        }
        super.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
    }
}
