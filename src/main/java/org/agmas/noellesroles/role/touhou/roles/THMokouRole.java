// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role.touhou.roles;
import java.util.List;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
public class THMokouRole extends TouhouRole {
    public static final int XIAONAO_THRESHOLD = 12;
    public static final int NORMAL_DEATH_THRESHOLD = 8;
    static { THKaguyaRole.ensureResurrectionEndGuard(); }
    public THMokouRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        THKaguyaRole.ensureResurrectionEndGuard();
    }
    @Override public boolean winWithKiller() { return false; }
    @Override public boolean canIncreaseSurvivingInnocents() { return true; }
    @Override public boolean winWithInnocent() { return false; }
    @Override public List<ShopEntry> getShopEntries() {
        return List.of(
                new ShopEntry(ModItems.FAKE_REVOLVER.getDefaultInstance(), 50, ShopEntry.Type.WEAPON),
                new ShopEntry(ModItems.ONCE_REVOLVER.getDefaultInstance(), 150, ShopEntry.Type.WEAPON)
        );
    }
    @Override public boolean canBeXiaonao(Player victim, Player killer, ResourceLocation deathReason) {
        if (!(victim instanceof ServerPlayer serverVictim))
            return false;
        int remaningPlayerCount = RoleUtils.getAlivePlayers(serverVictim.serverLevel()).size();
        return remaningPlayerCount <= XIAONAO_THRESHOLD;
    }
    @Override public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        if (!(victim instanceof ServerPlayer serverVictim))
            return;
        boolean validSideKill = killer != null && !killer.equals(victim)
                && SREGameWorldComponent.isKillerTeamStatic(killer) && !forceDeath;
        THKaguyaRole.tryPairedLoverResurrect(serverVictim, deathReason, validSideKill);
    }
}
