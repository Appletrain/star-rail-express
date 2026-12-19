package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerLevel;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.noellesroles.role.BounsRoles;
import org.slf4j.LoggerFactory;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;

/** Native rules for mid-round conversions. Opening draws have their own eligibility and weights. */
public final class RoleConversions {
    private RoleConversions() {}

    public static boolean randomTarget(SRERole role) {
        if (role == null || role.identifier() == null) return false;
        try {
            return !role.isOtherModeRole() && !role.isFlag("inner.repair_gamemode")
                    && !Harpymodloader.VANNILA_ROLES.contains(role)
                    && !SREDisableManager.isRoleDisabled(role) && role.canBeRandomedDefination();
        } catch (RuntimeException | LinkageError failure) {
            LoggerFactory.getLogger("sre/roles").warn("Excluding conversion target {}", role.identifier(), failure);
            return false;
        }
    }

    /** An explicit, post-success credit. A conversion with multiple living necromancers still grants one. */
    public static boolean creditRevive(ServerLevel level, SRERole previous, SRERole next) {
        if (level == null || previous == null || next == null || !previous.canUseKiller() || next.canUseKiller())
            return false;
        var game = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
        if (game == null) return false;
        for (var player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) continue;
            var role = game.getRole(player);
            if (role == null || role.identifier() == null) continue;
            var id = role.identifier();
            // Older packs use the same paths under different namespaces.
            if (!"necromancer".equals(id.getPath()) && !"cat_necromancer".equals(id.getPath())
                    && !id.equals(SERoles.NECROMANCER.identifier()) && !id.equals(BounsRoles.CAT_NECROMANCER.identifier()))
                continue;
            var component = NecromancerComponent.KEY.maybeGet(level).orElse(null);
            if (component == null) return false;
            component.increaseAvailableRevives();
            component.sync();
            return true;
        }
        return false;
    }
}
