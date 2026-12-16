// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.RoleVisibilityService;
import io.wifi.starrailexpress.api.RoleVisibilityService.InstinctOverride;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SERoles;

/**
 * Server-authoritative anonymous instinct visibility & color rules under Role View v2.
 * Computes instinct hiding and special highlight colors on the server without revealing
 * non-teammate role IDs to surviving clients.
 */
public final class NRInstinctVisibility {
    private static final int COMMANDER_POLICE_BLUE = 0xFF3F48CC;
    private static final int DIO_JOJO_CYAN = 0xFF00FFFF;
    private static final int MEATBALL_BLUE = 0xFF0000B4;
    private static boolean registered = false;

    private NRInstinctVisibility() {}

    public static void register() {
        if (registered) return;
        registered = true;
        RoleVisibilityService.registerInstinctProvider(0, NRInstinctVisibility::evaluate);
    }

    private static InstinctOverride evaluate(ServerLevel level, ServerPlayer viewer, SRERole viewerRole,
                                             ServerPlayer target, SRERole targetRole) {
        if (viewerRole == null || targetRole == null) {
            return InstinctOverride.pass();
        }
        // Native instinct-invisible roles (Ghost, Candle Bearer, Prankster, Gambler)
        if (RoleUtils.compareRole(targetRole, ModRoles.GHOST)
                || RoleUtils.compareRole(targetRole, ModRoles.CANDLE_BEARER)
                || RoleUtils.compareRole(targetRole, ModRoles.PRANKSTER)
                || RoleUtils.compareRole(targetRole, ModRoles.GAMBLER)) {
            return InstinctOverride.hide();
        }
        // Remilia within 5 blocks of Pachuri / Furandoru (when not in safe time)
        if (RoleUtils.compareRole(viewerRole, RedHouseRoles.REMILIA) && !viewer.hasEffect(ModEffects.SAFE_TIME)) {
            if (target.distanceToSqr(viewer) <= 25.0D) {
                if (RoleUtils.compareRole(targetRole, RedHouseRoles.PACHURI)) {
                    return InstinctOverride.color(RedHouseRoles.PACHURI.color());
                }
                if (RoleUtils.compareRole(targetRole, RedHouseRoles.FURANDORU)) {
                    return InstinctOverride.color(RedHouseRoles.FURANDORU.color());
                }
            }
        }
        // Furandoru hidden from killer instinct while gameTime >= safe line
        if (viewerRole.isKillerTeam() && viewerRole.canUseInstinct()
                && RoleUtils.compareRole(targetRole, RedHouseRoles.FURANDORU)
                && SREGameTimeComponent.KEY.get(level).getTime() >= GameConstants.getFurandoruSafeLine()) {
            return InstinctOverride.hide();
        }
        // Commander sees vigilante-team targets within 5 blocks in blue
        if (RoleUtils.compareRole(viewerRole, ModRoles.COMMANDER)
                && !targetRole.isKillerTeam()
                && targetRole.isVigilanteTeam()
                && target.distanceTo(viewer) <= 5.0F) {
            return InstinctOverride.color(COMMANDER_POLICE_BLUE);
        }
        // DIO highlights JOJO in cyan
        if (RoleUtils.compareRole(viewerRole, ModRoles.DIO)
                && RoleUtils.compareRole(targetRole, ModRoles.JOJO)) {
            return InstinctOverride.color(DIO_JOJO_CYAN);
        }
        if (viewerRole.isKillerTeam() && viewerRole.canUseInstinct()) {
            if (RoleUtils.compareRole(targetRole, ModRoles.MEATBALL)
                    && viewer.distanceTo(target) <= 4.0F) {
                return InstinctOverride.color(MEATBALL_BLUE);
            }
            if (RoleUtils.compareRole(targetRole, SERoles.AMNESIAC)
                    && StupidExpress.CONFIG.rolesSection.amnesiacSection.amnesiacGlowsDifferently) {
                return InstinctOverride.color(SERoles.AMNESIAC.color());
            }
        }
        return InstinctOverride.pass();
    }
}
