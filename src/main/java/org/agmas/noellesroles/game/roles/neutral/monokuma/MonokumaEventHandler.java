// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.monokuma;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;
public class MonokumaEventHandler {
    public static void register() {
        registerHitTrigger();
        registerMonokumaProtection();
        registerWinCondition();
        registerPickupRestriction();
    }
    private static boolean isGunDeathReason(ResourceLocation deathReason) {
        if (deathReason == null) { return false; }
        return deathReason.equals(GameConstants.DeathReasons.REVOLVER)
                || deathReason.equals(GameConstants.DeathReasons.GUN_SHOT)
                || deathReason.equals(GameConstants.DeathReasons.DERRINGER)
                || deathReason.equals(GameConstants.DeathReasons.SNIPER_RIFLE)
                || deathReason.equals(GameConstants.DeathReasons.ZERO_ONE_FIVE);
    }
    private static void registerHitTrigger() {
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (!(killer instanceof ServerPlayer sp))
                return true;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
            if (!gameWorld.isRunning()
                    || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp)
                    || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
                return true;
            }
            if (!isGunDeathReason(deathReason))
                return true;
            if (killer.getMainHandItem().is(TMMItems.REVOLVER)
                    || killer.getMainHandItem().is(TMMItemTags.GUNS)
                    || killer.getMainHandItem().is(ModItems.SHERIFF_REVOLVER)) {
                WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(sp.level());
                if (worldModifierComponent.isModifier(sp, SEModifiers.BLACK_WHITE)) {
                    return sp.getRandom().nextBoolean();
                }
            }
            return true;
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null)
                return;
            MonokumaPlayerComponent comp = MonokumaPlayerComponent.KEY.getNullable(sp);
            if (comp != null && comp.phase >= 2) { comp.clear(); }
        });
        ModdedRoleRemoved.EVENT.register((player, oldRole) -> {
            if (ModRoles.MONOKUMA.equals(oldRole)) {
                MonokumaPlayerComponent comp = MonokumaPlayerComponent.KEY.getNullable(player);
                if (comp != null && comp.phase >= 2) { comp.clear(); }
            }
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer sp))
                return;
            MonokumaPlayerComponent comp = MonokumaPlayerComponent.KEY.getNullable(sp);
            if (comp != null && comp.phase >= 2) { comp.clear(); }
        });
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (deathReason != null && (deathReason.equals(GameConstants.DeathReasons.DEATH_AFK)
                    || deathReason.equals(GameConstants.DeathReasons.DISCONNECT)
                    || deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)
                    || deathReason.equals(GameConstants.DeathReasons.IGNITED))) {
                return true;
            }
            if (!(player instanceof ServerPlayer sp))
                return true;
            var gameCCA = SREGameWorldComponent.KEY.get(sp.level());
            if (!gameCCA.isRunning() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp))
                return true;
            WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(sp.level());
            MonokumaPlayerComponent comp = MonokumaPlayerComponent.KEY.getNullable(sp);
            if (comp == null)
                return true;
            if (worldModifierComponent.isModifier(sp, SEModifiers.BLACK_WHITE)
                    && !RefugeeComponent.KEY.get(sp.level()).isAnyRevivals && comp.phase == 1) {
                if (sp.getServer() != null) {
                    sp.getServer().execute(() -> {
                        try {
                            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
                            if (sp.isRemoved() || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp))
                                return;
                            MonokumaPlayerComponent c = MonokumaPlayerComponent.KEY.get(sp);
                            if (c.phase != 1)
                                return;
                            RoleUtils.dropAndClearAllSatisfiedItems(sp, TMMItemTags.GUNS);
                            StupidRoleUtils.changeRole(sp, ModRoles.MONOKUMA);
                            StupidRoleUtils.sendWelcomeAnnouncement(sp);
                            c = MonokumaPlayerComponent.KEY.get(sp);
                            if (c.phase == 0) { c.init(); }
                            c.onHitTriggered();
                        } catch (Exception e) { org.agmas.noellesroles.Noellesroles.LOGGER.error("黑白狂暴触发失败", e); }
                    });
                }
                return false;
            } else if (comp.phase == 3) {
                if (!gameCCA.isRole(sp, ModRoles.MONOKUMA))
                    return true;
                if (killer != null && gameCCA.isRole(killer, TMMRoles.LOOSE_END)) {
                    sp.removeEffect(ModEffects.INVINCIBLE);
                    return true;
                }
                boolean hasGood = false, hasBad = false;
                final var players = sp.serverLevel().players();
                for (var p : players) {
                    if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p))
                        continue;
                    if (p.getUUID().equals(sp.getUUID()))
                        continue;
                    SRERole role = gameCCA.getRole(p);
                    if (role != null) {
                        if (role.isCanUseKiller() && !role.isInnocent() && !role.isNeutrals()) { hasBad = true; }
                        if (role.isInnocent()) { hasGood = true; }
                        if (hasBad && hasGood)
                            break;
                    }
                }
                if (!hasBad || !hasGood) {
                    sp.removeEffect(ModEffects.INVINCIBLE);
                    return true;
                }
                return false;
            }
            return true;
        });
    }
    private static void registerMonokumaProtection() {
    }
    private static void registerWinCondition() {
        AllowGameEnd.EVENT.register((serverLevel, winStatus, isLooseEnd) -> {
            if (isLooseEnd)
                return GameUtils.WinStatus.NOT_MODIFY;
            return GameUtils.WinStatus.NOT_MODIFY;
        });
    }
    private static void registerPickupRestriction() {
    }
    public static boolean isMonokumaBearForm(Player player) {
        var comp = MonokumaPlayerComponent.KEY.getNullable(player);
        return comp != null && comp.phase == 3;
    }
    public static boolean isInFrenzy(Player player) {
        var comp = MonokumaPlayerComponent.KEY.getNullable(player);
        return comp != null && comp.phase == 2;
    }
}
