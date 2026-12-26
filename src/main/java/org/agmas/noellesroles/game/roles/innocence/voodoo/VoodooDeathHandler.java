// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.voodoo;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
public class VoodooDeathHandler {
    private static final ThreadLocal<Set<UUID>> ACTIVE_VOODOO_DEATHS = ThreadLocal.withInitial(HashSet::new);
    private static boolean eventsRegistered = false;
    public static void registerEvents() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            // The natural-death setting applies only to actual deaths. Concussion cancels death.
            if (killer == null && !NoellesRolesConfig.HANDLER.instance().voodooNonKillerDeaths) { return; }
            triggerBoundKill(victim, killer);
        });
    }

    /** Explicitly consume a binding, including a confirmed Concussion with no attacker, before role removal. */
    public static void triggerBoundKill(Player victim, @Nullable Player killer) {
        if (victim == null || victim.level().isClientSide()) { return; }
        Set<UUID> activeDeaths = ACTIVE_VOODOO_DEATHS.get();
        if (!activeDeaths.add(victim.getUUID())) { return; }
        try {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorldComponent == null || !gameWorldComponent.isRunning()) { return; }
            boolean isLengxiao = gameWorldComponent.isRole(victim, BounsRoles.LENGXIAO);
            boolean isVoodoo = gameWorldComponent.isRole(victim, ModRoles.VOODOO);
            if (!isLengxiao && !isVoodoo) { return; }
            VoodooPlayerComponent voodooPlayerComponent = VoodooPlayerComponent.KEY.getNullable(victim);
            if (voodooPlayerComponent == null || voodooPlayerComponent.target == null) { return; }
            UUID targetUuid = voodooPlayerComponent.target;
            if (targetUuid.equals(victim.getUUID())) { return; }
            voodooPlayerComponent.setTarget(victim.getUUID());
            Player voodooed = victim.level().getPlayerByUUID(targetUuid);
            if (voodooed != null && GameUtils.isPlayerAliveAndSurvival(voodooed) && voodooed != victim) {
                if (victim instanceof ServerPlayer serverVictim) {
                    ConfigWorldComponent.onPlayerUsedSkill(serverVictim);
                }
                if (isVoodoo) {
                    GameUtils.forceKillPlayer(voodooed, true, null, Noellesroles.id("voodoo"));
                } else {
                    GameUtils.killPlayer(voodooed, false, victim, GameConstants.DeathReasons.GOD_COMMAND);
                }
            }
        } finally {
            activeDeaths.remove(victim.getUUID());
            if (activeDeaths.isEmpty()) {
                ACTIVE_VOODOO_DEATHS.remove();
            }
        }
    }
}
