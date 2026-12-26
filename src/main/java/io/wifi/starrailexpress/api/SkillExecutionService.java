package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;

import io.wifi.starrailexpress.api.RoleSkill.Definition;
import io.wifi.starrailexpress.api.RoleSkill.Phase;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public final class SkillExecutionService {
    private SkillExecutionService() {}

    public enum Result {
        SUCCESS, COOLDOWN, INVALID_TARGET, BLOCKED, INSUFFICIENT_RESOURCES, REJECTED, UNCONFIRMED, RELEASED, UNHANDLED;

        public boolean succeeded() { return this == SUCCESS; }
        public static Result handled(boolean success) { return success ? SUCCESS : REJECTED; }
    }

    static Result execute(ServerPlayer player, @Nullable UUID target, int slot, Phase phase, boolean shifted,
            boolean possessed) {
        if (player == null || phase == null) return Result.BLOCKED;
        if (phase == Phase.RELEASE) {
            var ability = SREAbilityPlayerComponent.KEY.get(player);
            var casting = ability.getCastingSkill();
            if (casting != null) ability.stopCasting(casting);
            return Result.RELEASED;
        }
        if (phase == Phase.PRESS && !possessed && PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) {
            if (!PlayerEliminationEvents.RETURN_FROM_REST_FOR_SKILL.invoker().matches(player)) {
                return Result.BLOCKED;
            }
        }
        if (RoleSkill.blockForSpectator(player, possessed)) return Result.BLOCKED;
        var game = SREGameWorldComponent.KEY.get(player.level());
        var role = game.getRole(player);
        if (role == null) return Result.BLOCKED;
        var definitions = RoleSkill.getDefinitions(role);
        Result result = definitions.isEmpty()
                ? roleAction(player, role, game, target, phase, possessed)
                : unified(player, role, game, definitions, target, slot, phase, shifted, possessed);
        if (result.succeeded()) {
            RoleSkill.afterUse(player, role);
            if (phase == Phase.PRESS && !possessed) {
                io.wifi.starrailexpress.api.registry.RoleSkillCue.send(player, role.identifier());
            }
        }
        return result;
    }

    private static Result roleAction(ServerPlayer player, SRERole role, SREGameWorldComponent game, @Nullable UUID target,
            Phase phase, boolean possessed) {
        if (phase != Phase.PRESS || !available(player, game, possessed)
                || SkillExtensions.consumeFailure(player) || !approved(player, role, game, possessed)
                || !available(player, game, possessed)) {
            return Result.BLOCKED;
        }
        if (RoleCatalogBridgeSpi.isBlocked(player, target, role.identifier())) {
            if (SkillExtensions.hasTargetHandler(role.identifier())) {
                return Result.INVALID_TARGET;
            }
            target = null;
        }
        if (target != null) {
            Result targeted = SkillExtensions.targeted(role.identifier(), player, target);
            if (targeted != Result.UNHANDLED) return targeted;
        }
        Result hook = RoleMethodDispatcher.callOnAbilityUseResult(player);
        return hook == Result.UNHANDLED ? SkillExtensions.fallback(player) : hook;
    }

    private static boolean available(ServerPlayer player, SREGameWorldComponent game, boolean possessed) {
        return game.isSkillAvailable && !SkillExtensions.blocksCast(player, possessed);
    }

    private static boolean approved(ServerPlayer player, SRERole role, SREGameWorldComponent game, boolean possessed) {
        return RoleSkill.beforeUse(player, role) && SREGameWorldComponent.KEY.get(player.level()) == game
                && !RoleSkill.blockForSpectator(player, possessed) && game.getRole(player) == role;
    }

    private static boolean missingTarget(ServerPlayer player, Definition definition, @Nullable UUID target) {
        return definition.withTarget() && target != null && player.serverLevel().getPlayerByUUID(target) == null;
    }

    private static Result unified(ServerPlayer player, SRERole role, SREGameWorldComponent game,
            List<Definition> definitions, @Nullable UUID target, int requestedSlot, Phase phase,
            boolean shifted, boolean possessed) {
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        var applicable = definitions.stream().filter(definition -> definition.shifted() == shifted).toList();
        if (applicable.isEmpty() && shifted) {
            applicable = definitions.stream().filter(definition -> !definition.shifted() && !definition.modeSwitch()).toList();
        }
        if (applicable.isEmpty()) return Result.UNHANDLED;
        int slot = requestedSlot < 0 ? ability.getSelectedSkill() : requestedSlot;
        var definition = applicable.get(Math.floorMod(slot, applicable.size()));
        if (RoleCatalogBridgeSpi.isBlocked(player, target, definition.id())) {
            if (definition.withTarget()) return Result.INVALID_TARGET;
            target = null;
        }
        ability.ensureSkills(definitions);
        if (phase == Phase.HOLD && (!definition.continuous()
                || !ability.shouldRunHold(definition.id(), definition.holdIntervalTicks()))) return Result.BLOCKED;
        if (!definition.modeSwitch() && !available(player, game, possessed)) {
            return Result.BLOCKED;
        }
        var state = ability.getSkillState(definition.id());
        boolean ready = state.cooldown <= 0 && (state.charges == -1 || state.charges > 0);
        if (!ready && (phase == Phase.HOLD || !definition.toggleable())) {
            if (phase == Phase.PRESS) ability.showUnavailableMessage(definition.id());
            return state.cooldown > 0 ? Result.COOLDOWN : Result.INSUFFICIENT_RESOURCES;
        }
        if (missingTarget(player, definition, target)) return Result.INVALID_TARGET;
        if (phase == Phase.PRESS && !definition.modeSwitch() && ready
                && SkillExtensions.consumeFailure(player)) return Result.BLOCKED;
        if (!approved(player, role, game, possessed) || ability.getSkillState(definition.id()) != state
                || (!definition.modeSwitch() && !available(player, game, possessed))) return Result.BLOCKED;
        if (missingTarget(player, definition, target)) return Result.INVALID_TARGET;
        if (ready != (state.cooldown <= 0 && (state.charges == -1 || state.charges > 0))) {
            if (!ready) return Result.BLOCKED;
            return state.cooldown > 0 ? Result.COOLDOWN : Result.INSUFFICIENT_RESOURCES;
        }
        var context = new RoleSkillContext(player, target, definition.id(), phase, ready, definition, ability);
        if (!RoleSkill.useUnified(context)) return Result.REJECTED;
        if (ready) ability.markSkillUsed(definition);
        else ability.stopCasting(definition.id());
        definition.announceInfo().doAnnounce(player, definition, ability.getSkillState(definition.id()), ready, target);
        return Result.SUCCESS;
    }
}
