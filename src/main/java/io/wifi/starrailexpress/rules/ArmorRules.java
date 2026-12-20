// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.rules;
import io.wifi.starrailexpress.DeathInfo;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameConstants.DeathReasons;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
public class ArmorRules {
    public static List<Predicate<DeathInfo>> canStickArmor = new ArrayList<>();

    /** These causes bypass psycho armor, independently of the separate ordinary armor rules. */
    public static boolean bypassesPsychoArmor(ResourceLocation reason) {
        return DeathReasons.VOODOO.equals(reason) || DeathReasons.BROKEN_HEART.equals(reason)
                || DeathReasons.IGNITED.equals(reason);
    }

    /** Bypasses shield layers only. Other death vetoes still run. */
    public static boolean isShieldPiercingShot(Player victim, @Nullable Player killer, ResourceLocation reason) {
        if (!(killer instanceof ServerPlayer shooter) || shooter == victim) return false;
        var game = SREGameWorldComponent.KEY.get(shooter.level());
        if (DeathReasons.EXECUTE.equals(reason)) {
            if (!game.isRole(shooter, ModRoles.THE_FOOL)
                    || !(shooter.getMainHandItem().is(ModItems.EXECUTIONER_GUN)
                    || shooter.getOffhandItem().is(ModItems.EXECUTIONER_GUN))) return false;
            var fool = FoolPlayerComponent.KEY.getNullable(shooter);
            return fool != null && fool.isCurrentHeretic(victim);
        }
        if (!game.isRole(shooter, ModRoles.EXECUTIONER)) return false;
        // Target confirmation can temporarily set inFrenzy even on a normal bounty shot.
        return (DeathReasons.REVOLVER.equals(reason) || DeathReasons.GUN_SHOT.equals(reason)
                || DeathReasons.DERRINGER.equals(reason) || DeathReasons.SNIPER_RIFLE.equals(reason)
                || DeathReasons.SHORT_SHOTGUN.equals(reason) || DeathReasons.ZERO_ONE_FIVE.equals(reason)
                || DeathReasons.PUPPETEER_GUN.equals(reason))
                && SREPlayerPsychoComponent.KEY.get(shooter).getPsychoTicks() > 0;
    }

    public static boolean matchesCanStickArmor(DeathInfo info) {
        List<Predicate<DeathInfo>> rules = canStickArmor;
        if (rules.isEmpty()) {
            return false;
        }
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<DeathInfo> p = rules.get(i);
            if (p != null && p.test(info)) {
                return true;
            }
        }
        return false;
    }
}
