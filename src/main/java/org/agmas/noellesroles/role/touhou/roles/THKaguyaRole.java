// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role.touhou.roles;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import java.util.List;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
public class THKaguyaRole extends TouhouRole {
    public static final int NORMAL_DEATH_THRESHOLD = 8;
    private static boolean resurrectionEndGuardRegistered = false;
    public static void ensureResurrectionEndGuard() {
        if (resurrectionEndGuardRegistered) { return; }
        resurrectionEndGuardRegistered = true;
        AllowGameEnd.EVENT.register((serverWorld, winStatus, isLooseEndsMode) -> {
            if (winStatus == GameUtils.WinStatus.PASSENGERS
                    || winStatus == GameUtils.WinStatus.KILLERS
                    || winStatus == GameUtils.WinStatus.NO_PLAYER) {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverWorld);
                if (gameWorld == null) { return GameUtils.WinStatus.NOT_MODIFY; }
                long now = serverWorld.getGameTime();
                for (ServerPlayer p : serverWorld.players()) {
                    if (gameWorld.isRole(p, THLostForestRoles.KAGUYA) || gameWorld.isRole(p, THLostForestRoles.MOKOU)) {
                        DefibrillatorComponent comp = DefibrillatorComponent.KEY.getNullable(p);
                        if (comp != null && comp.isDead && p.isSpectator() && comp.resurrectionTime > now) {
                            return GameUtils.WinStatus.NONE;
                        }
                    }
                }
            }
            return GameUtils.WinStatus.NOT_MODIFY;
        });
    }
    static { ensureResurrectionEndGuard(); }
    public THKaguyaRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        ensureResurrectionEndGuard();
    }
    @Override public boolean canIncreaseSurvivingKillers() { return true; }
    @Override public boolean winWithKiller() { return false; }
    @Override public boolean winWithInnocent() { return false; }
    @Override public List<ShopEntry> getShopEntries() { return ShopContent.getDefaultKnifeEntries(); }
    @Override public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        if (!(victim instanceof ServerPlayer serverVictim))
            return;
        boolean validSideKill = killer != null && !killer.equals(victim)
                && SREGameWorldComponent.isInnocentStatic(killer) && !forceDeath;
        tryPairedLoverResurrect(serverVictim, deathReason, validSideKill);
    }
    public static boolean tryPairedLoverResurrect(ServerPlayer serverVictim, @Nullable ResourceLocation deathReason,
            boolean validSideKill) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverVictim.serverLevel());
        if (gameWorld == null || !gameWorld.isRunning())
            return false;
        if (GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason))
            return false;
        if (!GameConstants.DeathReasons.BROKEN_HEART.equals(deathReason) && !validSideKill)
            return false;
        var loverComp = LoversComponent.KEY.getNullable(serverVictim);
        var lover = loverComp != null ? loverComp.getLoverAsPlayer() : null;
        var loverDefib = lover != null ? DefibrillatorComponent.KEY.getNullable(lover) : null;
        long now = serverVictim.level().getGameTime();
        boolean loverResurrecting = loverDefib != null && loverDefib.isDead && loverDefib.resurrectionTime > now;
        if (lover != null && !GameUtils.isPlayerAliveAndSurvival(lover) && !loverResurrecting) {
            return false;
        }
        int remainingAfterDeath = 0;
        for (ServerPlayer alive : RoleUtils.getAlivePlayers(serverVictim.serverLevel())) {
            if (!alive.getUUID().equals(serverVictim.getUUID())) {
                remainingAfterDeath++;
            }
        }
        if (loverResurrecting) {
            remainingAfterDeath++;
        }
        if (remainingAfterDeath <= NORMAL_DEATH_THRESHOLD)
            return false;
        DefibrillatorComponent component = ModComponents.DEFIBRILLATOR.get(serverVictim);
        component.triggerDeath(30 * 20, null, serverVictim.position());
        SREPlayerShopComponent.KEY.get(serverVictim).award(50, LedgerCategory.MODIFIER_EFFECT);
        return true;
    }
}
