// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init.events;
import io.wifi.starrailexpress.api.SwallowEvents;
import io.wifi.starrailexpress.contract.economy.QuestEvents;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.game.ProductionBalance;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ShootingFrenzyPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents.Kill;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.network.RemoveStatusBarPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.packet.PlayerResetS2CPacket;

/** Built-in role rules previously attached to GameUtils. */
public final class RoleEliminationHooks {
    private RoleEliminationHooks() {}

    public static void register() {
        SwallowEvents.registerSwallowed(PelicanManager::isStashed);
        PlayerRuleEvents.ALLOW_TARGET.register((actor, target, interaction) ->
                interaction != PlayerRuleEvents.Interaction.DEVOUR || !SwallowEvents.isSwallowed(target));
        RoleBehaviorEvents.LOCK_INVENTORY.register(SwallowEvents::isSwallowed);
        QuestEvents.ALLOW_SKILL_USE.register(player -> !SwallowEvents.isSwallowed(player));
        PlayerEliminationEvents.IS_STASHED.register(PelicanManager::isStashed);
        PlayerEliminationEvents.BEFORE_STANDARD_REQUEST.register(RoleEliminationHooks::jester);
        PlayerEliminationEvents.BEFORE_KILL.register(RoleEliminationHooks::allowKill);
        GameLifecycleEvents.PLAYER_RESET.register(RoleResetHandler::reset);
        GameLifecycleEvents.BEFORE_INITIALIZE.register(world ->
                world.players().forEach(player -> ServerPlayNetworking.send(player, new PlayerResetS2CPacket())));
        GameLifecycleEvents.BEFORE_STOP.register(world ->
                world.players().forEach(player -> ServerPlayNetworking.send(player, new RemoveStatusBarPayload("loose_end"))));
    }

    private static Kill jester(Kill attempt) {
        Player victim = attempt.victim(), killer = attempt.killer();
        if (victim == null || killer == null || victim.level() == null || victim.level().isClientSide()
                || !GameUtils.isPlayerAliveAndSurvival(victim)
                || victim.hasEffect(ModEffects.SAFE_TIME) || victim.hasEffect(ModEffects.INVINCIBLE)) return attempt;
        var game = SREGameWorldComponent.KEY.getNullable(victim.level());
        if (game != null && game.isRunning() && game.isRole(victim, ModRoles.JESTER)
                && !game.isRole(killer, ModRoles.JESTER) && game.isInnocent(killer)) {
            var component = SREPlayerPsychoComponent.KEY.getNullable(victim);
            if (component != null && component.getPsychoTicks() <= 0) {
                component.startPsycho();
                component.psychoTicks = GameConstants.getInTicks(0, 45);
                component.armour = 0;
                component.sync();
                return null;
            }
        }
        return attempt;
    }

    private static Kill allowKill(Kill attempt) {
        Player victim = attempt.victim(), killer = attempt.killer();
        var reason = attempt.reason();
        if (!victim.level().isClientSide() && PelicanManager.isStashed(victim)
                && !PelicanManager.canDieWhileStashed(reason)) return null;
        if (attempt.forced()) return attempt;

        var game = SREGameWorldComponent.KEY.get(victim.level());
        if (killer != null && game.isRunning()) {
            var role = game.getRole(killer);
            if (!victim.level().isClientSide() && role != null && role.getIdentifier().equals(ModRoles.EXECUTIONER_ID)
                    && !ShootingFrenzyPlayerComponent.isInFrenzy(killer) && !ProductionBalance.frenzy(killer)) {
                var executioner = ExecutionerPlayerComponent.KEY.getNullable(killer);
                if (executioner == null || !victim.getUUID().equals(executioner.target)) return null;
            }
            if (victim != killer && game.isRole(killer, ModRoles.MERCENARY)) {
                var mercenary = MercenaryPlayerComponent.KEY.getNullable(killer);
                if (mercenary != null && !mercenary.isContractTarget(victim) && !mercenary.isForcedTarget(victim)) {
                    killer.displayClientMessage(Component.translatable("message.noellesroles.mercenary.invalid_target"), true);
                    return null;
                }
            }
        }

        if (InControlCCA.blockHazardDeathIfControlled(victim, reason)) return null;
        if (victim instanceof ServerPlayer player && AdventurerPlayerComponent.isEnvironmentalDeath(reason)) {
            SRERole role = game.getRole(player);
            if (role != null && role.hasEnvironmentalImmunity()
                    && AdventurerPlayerComponent.KEY.get(player).blockEnvironmentalDeath(reason)) return null;
        }
        if (reason != null && DomainImmunity.REASONS.contains(reason)
                && WarlockDomainManager.isInDomain(victim.getUUID())) return null;
        return attempt;
    }

    private static final class DomainImmunity {
        static final Set<ResourceLocation> REASONS = Set.of(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
                GameConstants.DeathReasons.CANNOT_SWIM, GameConstants.DeathReasons.LAVA,
                GameConstants.DeathReasons.DEATH_IN_DARKNESS);
    }
}
