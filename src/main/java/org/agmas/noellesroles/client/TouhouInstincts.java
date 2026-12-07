// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import org.agmas.noellesroles.client.utils.InstinctManager;
import org.agmas.noellesroles.handler.TouhouHandlers;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THMagicForestRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.event.client.RoleInstinctEvents;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.Color;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.player.Player;
@Environment(EnvType.CLIENT)
public class TouhouInstincts {
    public static void registerEvents() {
        CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT.register((self, target, hasInstinct) -> {
            if (self == null || SREClient.gameComponent == null || !SREClient.gameComponent.isRole(self, THMiscRoles.REIUJI_UTSUHO)) {
                return TrueFalseAndCustomResult.pass();
            }
            if (!hasInstinct || !(target instanceof Player targetPlayer) || targetPlayer.equals(self)) {
                return TrueFalseAndCustomResult.disallow();
            }
            SRERole targetRole = SREClient.gameComponent.getRole(targetPlayer);
            if (targetRole == null || !ModRoles.isVisibleKillerTeammate(targetRole)) {
                return TrueFalseAndCustomResult.disallow();
            }
            return TrueFalseAndCustomResult.pass();
        });
        CommonInstinctEvents.ALIVE_COMMON_MIDDLE_EVENT.register((self, target, hasInstinct) -> {
            if (self == null || SREClient.gameComponent == null || !SREClient.gameComponent.isRole(self, THMiscRoles.REIUJI_UTSUHO)) {
                return TrueFalseAndCustomResult.pass();
            }
            if (!hasInstinct || !(target instanceof Player targetPlayer) || targetPlayer.equals(self)) {
                return TrueFalseAndCustomResult.disallow();
            }
            SRERole targetRole = SREClient.gameComponent.getRole(targetPlayer);
            if (targetRole == null || !ModRoles.isVisibleKillerTeammate(targetRole)) {
                return TrueFalseAndCustomResult.disallow();
            }
            return InstinctManager.getDefaultKillerAliveInstinct(self, targetPlayer,
                    SREClient.gameComponent.getRole(self), targetRole);
        });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(THMiscRoles.REIUJI_UTSUHO_ID,
                (client, self, target, hasInstinct) -> {
                    if (!hasInstinct || self == null || !(target instanceof Player targetPlayer) || targetPlayer.equals(self)
                            || SREClient.gameComponent == null) {
                        return TrueFalseAndCustomResult.disallow();
                    }
                    SRERole targetRole = SREClient.gameComponent.getRole(targetPlayer);
                    if (targetRole != null && ModRoles.isVisibleKillerTeammate(targetRole)) {
                        return TrueFalseAndCustomResult.pass();
                    }
                    return TrueFalseAndCustomResult.disallow();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(THMagicForestRoles.KIRISAME_MARISA_ID,
                (client, self, target, hasInstinct) ->
                {
                    if (SREClient.gameComponent != null && target instanceof Player targetPlayer
                            && SREClient.gameComponent.isRole(targetPlayer, THMiscRoles.HAKUREI_REIMU)) {
                        if (TouhouHandlers.isReimuFlying(targetPlayer))
                            return TrueFalseAndCustomResult.custom(Color.CYAN.getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(THMiscRoles.SHIKIEIKI_ID, (client, self, target, hasInstinct) -> {
                    if (self != null && target instanceof Player targetPlayer) {
                        var mainhandItem = targetPlayer.getMainHandItem();
                        var offhandItem = targetPlayer.getOffhandItem();
                        if (targetPlayer.distanceToSqr(self) <= 5 * 5) {
                            if (mainhandItem.getItem() instanceof TrainWeapon
                                    || mainhandItem.is(TMMItemTags.GUNS) || mainhandItem.is(TMMItemTags.BOWS)
                                    || offhandItem.getItem() instanceof TrainWeapon || offhandItem.is(TMMItemTags.BOWS)
                                    || offhandItem.is(TMMItemTags.GUNS)) {
                                return TrueFalseAndCustomResult.custom(Color.ORANGE.getRGB());
                            }
                        }
                        var cca = SREAbilityPlayerComponent.KEY.getNullable(self);
                        if (cca == null || cca.duration <= 0 || cca.targetUUID == null) { return TrueFalseAndCustomResult.pass(); }
                        if (targetPlayer.getUUID().equals(cca.targetUUID)) {
                            return TrueFalseAndCustomResult.custom(Color.CYAN.getRGB());
                        }
                    }
                    return TrueFalseAndCustomResult.pass();
                });
    }
    public static boolean isKillerTeam(SRERole role) {
        if (SREClient.gameComponent == null) { return false; }
        return SREClient.gameComponent.isKillerTeamRole(role);
    }
}
