// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.OnTeammateKilledTeammate;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.TeamKillViolationHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.innocence.avenger.AvengerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.blood_feudist.BloodFeudistPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;
public class XiaoNaoHandler {
    public static void registerEvent() {
        TeamKillViolationHandler.registerEvent();
        OnTeammateKilledTeammate.EVENT.register((victim, killer, isInnocent, deathReason) -> {
            if (killer == null)
                return;
            if (GameUtils.isPlayerAliveAndSurvival(killer)) {
                if (isInnocent) {
                    SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
                    if (gameWorldComponent.isRole(victim, TMMRoles.DISCOVERY_CIVILIAN)) { return; }
                    if (gameWorldComponent.getRole(victim) != null && gameWorldComponent.getRole(victim).isMafiaTeam()) {
                        return;
                    }
                    if (gameWorldComponent.isRole(victim, ModRoles.MAGICIAN)) {
                        var psychoComponent = SREPlayerPsychoComponent.KEY.get(victim);
                        if (psychoComponent != null && psychoComponent.getPsychoTicks() > 0) { return; }
                    }
                    if (gameWorldComponent.isRole(killer, ModRoles.AVENGER)) {
                        AvengerPlayerComponent avengerComp = ModComponents.AVENGER.get(killer);
                        if (avengerComp != null && avengerComp.killerUuid != null
                                && avengerComp.killerUuid.equals(victim.getUUID())) { return; }
                    }
                    if (gameWorldComponent.isRole(victim, ModRoles.VOODOO)) { return; }
                    var victimRole = gameWorldComponent.getRole(victim);
                    var killerRole = gameWorldComponent.getRole(killer);
                    if (victimRole == null || killerRole == null)
                        return;
                    if (victimRole.canBeXiaonao(victim, killer, deathReason))
                        return;
                    if (killerRole.canXiaonao(victim, killer, deathReason))
                        return;
                    TeamKillViolationHandler.handle(victim, killer, isInnocent, deathReason);
                    if (NoellesRolesConfig.HANDLER.instance().accidentalKillPunishment) {
                        boolean isXiaonao = isXiaoNaoReason(deathReason);
                        if (!isXiaonao && deathReason != null) {
                            if (GameConstants.DeathReasons.DERRINGER.equals(deathReason)) {
                                if (RoleUtils.isPlayerTheJob(killer, THMiscRoles.SHIKIEIKI)) { isXiaonao = true; }
                            }
                        }
                        if (isXiaonao) {
                            GameUtils.killPlayer(killer, true, null, Noellesroles.id("shot_innocent"));
                            for (ServerPlayer player : victim.serverLevel().players()) {
                                if (gameWorldComponent.isRole(player, ModRoles.BLOOD_FEUDIST)) {
                                    BloodFeudistPlayerComponent bfComp = ModComponents.BLOOD_FEUDIST.get(player);
                                    if (bfComp != null) { bfComp.onAccidentalKill(); }
                                }
                            }
                        }
                    }
                }
            }
        });
    }
    private static final java.util.Set<String> XIAONAO_REASONS = java.util.Set.of(
            "revolver_shot", "fall_damage", "cant_swim_drowned", "swim_in_lava",
            "general_attack", "sniper_rifle", "nunchuck_hit", "bat_hit",
            "touch_incorrect", "death_in_darkness", "scarlet_perception_sword", "gun_shot",
            "hoan_meirin_attack", "arrow", "trident", "knife_stab",
            "stalker_knife", "knife", "fell_out_of_train", "poison",
            "throwing_knife_hit", "throwing_knife", "bowen", "baton_kill",
            "fire_axe", "ninja_knife_kill", "ninja_shuriken", "ninja_shuriken_kill",
            "short_shotgun", "grenade", "danmuku", "zero_one_five_shot",
            "incinerator_pushed", "manhole_suffocation", "stalactite_impale", "flamethrower_burned",
            "boulder_crush", "wizard_fire_arrow", "wizard_fireball", "undead_infection",
            "throwing_axe", "throwing_axe_hit", "dream_axe", "dream_mace",
            "dream_diamond_sword");
    public static boolean isXiaoNaoReason(ResourceLocation deathReason) {
        return deathReason != null && (extraReasons.contains(deathReason) || XIAONAO_REASONS.contains(deathReason.getPath()));
    }

    private static final java.util.Set<ResourceLocation> extraReasons = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public static void registerReason(ResourceLocation reason) { extraReasons.add(reason); }
}
