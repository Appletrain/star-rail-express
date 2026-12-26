package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.stats.*;
import io.wifi.starrailexpress.event.RoleChangeGuard;
import io.wifi.starrailexpress.api.registry.RoleActionContext.RoleChangeOutcome;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.events.*;
import org.agmas.noellesroles.init.RoleInitialItems;
import java.util.*;

/** Single preflight for transactional Core operations and native transitions with custom inventory/event semantics. */
public final class RoleChanges {
    private RoleChanges() {}
    public static String denial(RoleChangeGuard.Request request) {
        var policy = RolePacks.components(request.previous()).get(RoleComponents.POLICY);
        if (policy != null && !Objects.equals(request.previous(), request.target())) {
            if (policy.immuneReasons().contains(request.reason())) return "Immune to " + request.reason();
            if (policy.vetoPredicate() != null) {
                var veto = RoleChangeGuard.veto(policy.vetoPredicate());
                if (veto == null) return "Unknown veto " + policy.vetoPredicate();
                String message = veto.denial(request);
                if (message != null) return message;
            } else if (policy.lockedWhileAlive() && io.wifi.starrailexpress.contract.match.PlayerParticipation.isActive(request.player())) {
                return "Role is locked while alive";
            }
        }
        return RoleChangeGuard.BEFORE_CHANGE.invoker().denial(request);
    }

    static RoleChangeOutcome request(ServerPlayer player, ResourceLocation target, String reason) {
        var role = TMMRoles.getRole(target);
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (role == null || !game.isRunning()) return RoleChangeOutcome.INVALID_TARGET_OR_ROUND_STATE;
        return changeRole(player, role, true, true, true, false, reason, null)
                ? RoleChangeOutcome.APPLIED : RoleChangeOutcome.VETOED_BY_TARGET_POLICY;
    }

    public static void changeRole(Player player, SRERole role, boolean record, boolean addStats,
                                  boolean clearOldItems, boolean noEventCall) {
        changeRole(player, role, record, addStats, clearOldItems, noEventCall, "changeRole", null);
    }

    /** Check the match role before leaving the rest area, then assign in the match world. */
    public static boolean changeRoleForRevival(ServerPlayer player, SRERole role, ServerLevel match) {
        return changeRole(player, role, true, true, false, false, "changeRole", match);
    }

    private static boolean changeRole(Player player, SRERole role, boolean record, boolean addStats,
                                   boolean clearOldItems, boolean noEventCall, String reason, ServerLevel revivalMatch) {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(
                revivalMatch == null ? player.level() : revivalMatch);
        if (role == null || !RolePacks.available(role.identifier())) return false;
        var oldRole = gameWorldComponent.getRole(player);
        if (player instanceof ServerPlayer serverPlayer && denial(
                new RoleChangeGuard.Request(serverPlayer, oldRole == null ? null : oldRole.identifier(),
                        role.identifier(), RoleChangeGuard.Operation.NATIVE, reason)) != null) {
            return false;
        }
        if (revivalMatch != null) {
            // Rest-area integration restores the inventory and teleports the player in BEFORE_REVIVE.
            if (!(player instanceof ServerPlayer revived)) return false;
            PlayerEliminationEvents.BEFORE_REVIVE.invoker().revive(revived);
            if (player.level() != revivalMatch || PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) {
                return false;
            }
            player.getInventory().clearContent();
        }
        if (oldRole != null) {
            if (record) { SRE.REPLAY_MANAGER.recordPlayerRoleChange(player.getUUID(), oldRole, role); }
            if (clearOldItems) {
                var initialItems = RoleInitialItems.getInitialItemsForRole(oldRole);
                var cacheItems = new ArrayList<ItemStack>();
                player.getInventory().items.forEach(itemStack -> {
                            if (!itemStack.isEmpty() && initialItems.stream()
                                    .anyMatch(itemStack1 -> itemStack1.getItem().equals(itemStack.getItem()))) {
                                cacheItems.add(itemStack);
                            }
                        });
                cacheItems.forEach(itemStack -> {
                            player.getInventory().removeItem(itemStack);
                        });
            }
            if (!noEventCall)
                ((ModdedRoleRemoved) ModdedRoleRemoved.EVENT.invoker()).removeModdedRole(player, oldRole);
        }
        if (addStats) addStats(player, role);
        gameWorldComponent.addRole(player, role);
        if (player instanceof ServerPlayer sp) {
            if (!noEventCall)
                (ModdedRoleAssigned.EVENT.invoker()).assignModdedRole(sp, role);
        }
        return gameWorldComponent.getRole(player) == role;
    }

    private static void addStats(Player player, SRERole role) {
        PlayerStats stats = PlayerStatsManager.get(player);
        stats.getOrCreateRoleStats(role.identifier()).incrementTimesPlayed();
        if (role.isVigilanteTeam()) stats.incrementTotalSheriffGames();
        else if (role.canUseKiller()) stats.incrementTotalKillerGames();
        else if (role.isNeutrals()) stats.incrementTotalNeutralGames();
        else if (role.isInnocent()) stats.incrementTotalCivilianGames();
    }

    /** Called once by a committed server-side assignment. Native changes keep their own inventory order. */
    public static void publish(ServerPlayer player, SRERole oldRole, SRERole next, boolean record,
                               boolean addStats, java.util.function.Consumer<Runnable> removalScope) {
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (oldRole != null) {
            observe(player, "removed", () -> removalScope.accept(() ->
                    ModdedRoleRemoved.EVENT.invoker().removeModdedRole(player, oldRole)));
            if (record && next != null) observe(player, "replay", () ->
                    SRE.REPLAY_MANAGER.recordPlayerRoleChange(player.getUUID(), oldRole, next));
        }
        if (next != null && addStats) observe(player, "stats", () -> addStats(player, next));
        observe(player, "sync", () -> game.syncRoles());
        if (next != null) {
            observe(player, "replay roles", () -> SRE.REPLAY_MANAGER.updateRolesFromComponent(game));
            observe(player, "assigned", () -> ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, next));
        }
    }

    private static void observe(ServerPlayer player, String stage, Runnable observer) {
        try {
            observer.run();
        } catch (RuntimeException | AssertionError failure) {
            SRE.LOGGER.error("Role change committed for {}, {} observer failed", player.getUUID(), stage, failure);
        }
    }
}
