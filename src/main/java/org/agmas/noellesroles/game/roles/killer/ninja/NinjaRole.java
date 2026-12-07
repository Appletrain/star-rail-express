// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.ninja;
import io.wifi.starrailexpress.api.NormalRole;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import java.util.List;
public class NinjaRole extends NormalRole {
    public NinjaRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
                     MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    @Override public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        NinjaPlayerComponent comp = NinjaPlayerComponent.KEY.getNullable(victim);
        if (comp != null) { comp.clearShieldAndState(); }
        super.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
    }
    @Override public List<ItemStack> getDefaultItems() { return super.getDefaultItems(); }
}
