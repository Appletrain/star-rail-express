// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.RoleVisibilityService;
import io.wifi.starrailexpress.api.RoleVisibilityService.InstinctOverride;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.mafia.FamilyInstinct;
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
    private static final int FURANDORU_PACHURI_GREEN = 0xFF02E002;
    private static final int FURANDORU_SAME_ROLE_PINK = 0xFFFFAFAF;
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
        // Furandoru always sees Pachuri highlighted in green (persistent and when instinct is toggled on)
        if (RoleUtils.compareRole(viewerRole, RedHouseRoles.FURANDORU)
                && RoleUtils.compareRole(targetRole, RedHouseRoles.PACHURI)) {
            return InstinctOverride.color(FURANDORU_PACHURI_GREEN);
        }
        // Furandoru always sees another Furandoru highlighted in pink (persistent, even during safe time)
        if (!viewer.equals(target)
                && RoleUtils.compareRole(viewerRole, RedHouseRoles.FURANDORU)
                && RoleUtils.compareRole(targetRole, RedHouseRoles.FURANDORU)) {
            return InstinctOverride.color(FURANDORU_SAME_ROLE_PINK);
        }
        // Pachuri within 5 blocks of Furandoru (when not in safe time)
        if (RoleUtils.compareRole(viewerRole, RedHouseRoles.PACHURI)
                && !viewer.hasEffect(ModEffects.SAFE_TIME)
                && target.distanceToSqr(viewer) <= 25.0D
                && RoleUtils.compareRole(targetRole, RedHouseRoles.FURANDORU)) {
            return InstinctOverride.color(RedHouseRoles.FURANDORU.color());
        }
        // This protection also applies to neutral instinct and temporarily unlocked vision.
        if ((viewerRole.isKillerTeam() || viewerRole.isNeutrals())
                && RoleUtils.compareRole(targetRole, RedHouseRoles.FURANDORU)
                && SREGameTimeComponent.KEY.get(level).getTime() >= GameConstants.getFurandoruSafeLine()) {
            return InstinctOverride.hide();
        }
        if (RoleUtils.compareRole(targetRole, ModRoles.NOSTALGIST) && target.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)
                || RoleUtils.compareRole(targetRole, ModRoles.SALTED_FISH) && target.isInvisible()) {
            return InstinctOverride.hide();
        }
        // Anonymous targets have no client-side role, so getMood() there defaults to full SAN.
        if (RoleUtils.compareRole(viewerRole, ModRoles.WRAITH_ASSASSIN)) {
            int san = WraithAssassinPlayerComponent.getSan(target);
            if (san < 10) return InstinctOverride.color(0xFF2C8DFF);
            if (san < 30) return InstinctOverride.color(0xFFFFD84A);
        }
        if (viewerRole.isMafiaTeam() && targetRole.isMafiaTeam()) {
            return InstinctOverride.color(FamilyInstinct.color(
                    RoleUtils.compareRole(viewerRole, ModRoles.GODFATHER),
                    RoleUtils.compareRole(targetRole, ModRoles.GODFATHER)));
        }
        // Commander sees vigilante-team targets within 5 blocks in blue
        if (RoleUtils.compareRole(viewerRole, ModRoles.COMMANDER)
                && !targetRole.isKillerTeam()
                && targetRole.isVigilanteTeam()
                && target.distanceTo(viewer) <= 5.0F) {
            return InstinctOverride.color(COMMANDER_POLICE_BLUE);
        }
        // Publish only the permitted proximity highlight, without disclosing the role.
        if (RoleUtils.compareRole(viewerRole, ModRoles.JOJO)
                && RoleUtils.compareRole(targetRole, ModRoles.DIO)
                && viewer.distanceToSqr(target) <= 9.0D && !viewer.hasEffect(ModEffects.SKILL_BANED)) {
            return InstinctOverride.color(ModRoles.DIO.color());
        }
        // DIO highlights JOJO in cyan
        if (RoleUtils.compareRole(viewerRole, ModRoles.DIO)
                && RoleUtils.compareRole(targetRole, ModRoles.JOJO)) {
            return InstinctOverride.color(DIO_JOJO_CYAN);
        }
        // Initiate holding a knife highlights other Initiates without disclosing role IDs
        if (!viewer.equals(target)
                && RoleUtils.compareRole(viewerRole, SERoles.INITIATE)
                && RoleUtils.compareRole(targetRole, SERoles.INITIATE)
                && io.wifi.starrailexpress.util.SREItemUtils.countItem(viewer, io.wifi.starrailexpress.index.TMMItems.KNIFE) > 0) {
            return InstinctOverride.color(SERoles.INITIATE.color());
        }
        if (viewerRole.isKillerTeam() && viewerRole.canIdentifyKillerTeammates() && viewerRole.canUseInstinct()) {
            if (RoleUtils.compareRole(targetRole, ModRoles.MEATBALL)
                    && viewer.distanceTo(target) <= 4.0F) {
                return InstinctOverride.color(MEATBALL_BLUE);
            }
            if (RoleUtils.compareRole(targetRole, SERoles.AMNESIAC)
                    && StupidExpress.CONFIG.rolesSection.amnesiacSection.amnesiacGlowsDifferently) {
                return InstinctOverride.color(SERoles.AMNESIAC.color());
            }
        }
        // Signed paper / life-and-death paper holder highlights the matching Superstar within 16 blocks
        if (!viewer.equals(target)
                && RoleUtils.compareRole(targetRole, ModRoles.SUPERSTAR)
                && viewer.distanceToSqr(target) <= org.agmas.noellesroles.content.item.SignedPaperItem.HIGHLIGHT_RANGE_SQR
                && org.agmas.noellesroles.content.item.SignedPaperItem.hasMatchingSignedPaper(viewer, target)) {
            return InstinctOverride.color(org.agmas.noellesroles.content.item.SignedPaperItem.HIGHLIGHT_COLOR);
        }
        return InstinctOverride.pass();
    }
}
