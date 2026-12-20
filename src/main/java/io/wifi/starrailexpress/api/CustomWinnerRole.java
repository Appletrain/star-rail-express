// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.utils.RoleUtils;
public abstract class CustomWinnerRole extends NormalRole {
    public CustomWinnerRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    public WinStatus checkWin(ServerPlayer player, WinStatus winStatus){
        return WinStatus.NOT_MODIFY;
    };
    public void win(ServerPlayer player) {
        RoleUtils.customWinnerWin(player.serverLevel(), this.identifier().toString(), this.color());
    }
    public boolean didPlayerWin(ServerPlayer player, boolean original, WinStatus winStatus){ return original; }
}
